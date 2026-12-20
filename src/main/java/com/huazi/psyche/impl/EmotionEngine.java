package com.huazi.psyche.impl;

import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.Emotion;
import com.huazi.psyche.api.MentalState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.world.LightType;

/**
 * 情绪引擎：每秒钟根据实体所处的环境给情绪打刺激，再由情绪换算精神健康漂移。
 *
 * 这一层是所有"心理疾病"的源头——情绪长期失衡会把人推向患病阈值。
 */
public final class EmotionEngine {
	private EmotionEngine() {
	}

	public static void tick(LivingEntity entity, MentalState state, ServerWorld world) {
		PsycheConfig config = PsycheConfig.get();
		boolean sleep = entity.isSleeping();
		int blockLight = world.getLightLevel(LightType.BLOCK, entity.getBlockPos());
		int skyLight = world.getLightLevel(LightType.SKY, entity.getBlockPos());
		float hpRatio = entity.getMaxHealth() <= 0 ? 1.0f : entity.getHealth() / entity.getMaxHealth();
		boolean night = !world.isDay();
		boolean sheltered = skyLight < 8;

		// —— 环境刺激 ——
		if (blockLight < 4 && night) {
			state.addEmotion(Emotion.FEAR, 0.35f);
			state.addEmotion(Emotion.ANXIETY, 0.25f);
		}
		if (world.isThundering()) {
			state.addEmotion(Emotion.ANXIETY, config.thunderAnxiety);
		}
		if (world.isDay() && !sheltered) {
			state.addEmotion(Emotion.JOY, 0.12f);
		}
		if (sleep) {
			state.addEmotion(Emotion.CALM, 1.2f);
		}
		if (hpRatio < 0.35f) {
			state.addEmotion(Emotion.FEAR, 0.8f);
		}
		if (entity.isOnFire() || entity.isInLava()) {
			state.addEmotion(Emotion.FEAR, 2.0f);
		}

		// —— 玩家专属刺激：饥饿、孤独、宠物 ——
		if (entity instanceof ServerPlayerEntity player) {
			if (player.getHungerManager().getFoodLevel() <= 6) {
				state.addEmotion(Emotion.ANXIETY, 0.4f);
			}
			// 每 5 秒做一次"社交扫描"，省性能
			if (state.getAgeTicks() % 5 == 0) {
				Box pet = player.getBoundingBox().expand(12.0);
				boolean hasPet = !world.getEntitiesByClass(TameableEntity.class, pet,
						t -> t.isTamed() && t.isAlive()).isEmpty();
				int peacefulNear = world.getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class, pet,
						ComfortRecovery::isPeaceful).size();
				Box social = player.getBoundingBox().expand(48.0);
				java.util.List<ServerPlayerEntity> others = world.getEntitiesByClass(ServerPlayerEntity.class, social,
						p -> p != player && p.isAlive());
				if (others.isEmpty()) {
					// 身边有驯服生物就不算"完全孤独"；村庄这类和平生物聚集地也只算轻微寂寞
					if (hasPet) {
						state.addEmotion(Emotion.SADNESS, 0.3f);
					} else if (peacefulNear >= 3) {
						state.addEmotion(Emotion.SADNESS, 0.6f);
						state.addEmotion(Emotion.ANXIETY, 0.2f);
					} else {
						state.addEmotion(Emotion.SADNESS, 1.2f);
						state.addEmotion(Emotion.ANXIETY, 0.6f);
					}
					state.addFlag("lonely_ticks", 5.0);
				} else {
					// 共处时长记账：32 格内算"在一起"
					java.util.List<ServerPlayerEntity> closeOnes = others.stream()
							.filter(p -> p.squaredDistanceTo(player) <= 32.0 * 32.0)
							.toList();
					StateAccess.markDirty(player);
					com.huazi.psyche.impl.BondTracker.recordCoPresence(player, closeOnes, 5.0);
				}
				if (hasPet) {
					state.addEmotion(Emotion.CALM, 1.5f);
					state.addEmotion(Emotion.JOY, 0.8f);
				}
			}
		}

		// —— 情绪 → 精神健康 ——
		float balance = state.emotionBalance();
		// 难度缩放：简单难度掉得慢，困难掉得快
		float drift = balance * config.emotionInfluencePerSecond * DifficultyScale.driftRate();
		// 长期无情绪波动时缓慢回归基线（模拟心理弹性）
		if (Math.abs(balance) < 0.15f && state.getDiseases().isEmpty()) {
			drift += (MentalState.BASELINE - state.getMentalHealth()) * 0.0008f;
		}
		StateAccess.addMentalHealth(entity, drift);

		// —— 衰减 ——
		state.decayEmotions(config.emotionDecayPerSecond);
		state.decayFlags(0.004);
	}
}
