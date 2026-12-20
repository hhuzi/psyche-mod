package com.huazi.psyche.impl;

import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.MentalState;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.random.Random;

/**
 * 低心境的"精神症状演出"（服务端部分）：只有当事人听得见的幻听，以及抽气式的变暗。
 *
 * 为什么不用反胃：反胃会让画面持续摇晃，反复施加极易晕 3D；
 * 1.19 之后原版自带的 DARKNESS 效果是"四周变暗 + 呼吸式抽气"，视觉上同样阴间但不晃镜头。
 *
 * 幻觉实体（虚影）放在客户端 {@code client/HallucinationEngine}，只对当事人渲染，
 * 服务端不会生成真实实体，因此不影响战斗、掉落与其它玩家。
 */
public final class PsychosisEngine {
	private PsychosisEngine() {
	}

	private static final SoundEvent[] VOICES = {
			SoundEvents.ENTITY_ZOMBIE_AMBIENT,
			SoundEvents.ENTITY_SKELETON_AMBIENT,
			SoundEvents.ENTITY_CREEPER_PRIMED,
			SoundEvents.ENTITY_ENDERMAN_STARE,
			SoundEvents.ENTITY_WARDEN_HEARTBEAT,
			SoundEvents.ENTITY_WARDEN_LISTENING,
			SoundEvents.ENTITY_GHAST_SCREAM,
			SoundEvents.ENTITY_VEX_AMBIENT,
			SoundEvents.ENTITY_WITHER_AMBIENT
	};

	/** 每秒调用一次（与精神模拟同频） */
	public static void tick(ServerPlayerEntity player, MentalState state) {
		PsycheConfig config = PsycheConfig.get();
		if (!config.psychosisEffects) {
			return;
		}
		float threshold = Math.max(1.0f, config.psychosisThreshold);
		float mental = state.getMentalHealth();
		if (mental > threshold) {
			return;
		}
		// 0（刚到阈值）→ 1（心境归零）
		float severity = 1.0f - Math.max(0.0f, mental) / threshold;
		// 难度缩放：和平为 0（完全不演出），困难频率更高
		float scale = DifficultyScale.psychosisRate();
		if (scale <= 0.0f) {
			return;
		}
		Random random = player.getRandom();

		// v0.7.1 降频：原来 0.1/s 意味着每 10 秒一次幻听，玩起来吵得没法用。
		// 现在把配置值当"上限"，再乘一个随严重度变化的系数：
		// 刚到阈值 ≈ 每 3 分钟一次，心境见底 ≈ 每 40 秒一次。
		if (config.psychosisSounds
				&& random.nextFloat() < config.psychosisSoundChance * 0.15f * (0.4f + 1.2f * severity) * scale) {
			SoundEvent sound = VOICES[random.nextInt(VOICES.length)];
			// playSound(SoundEvent, SoundCategory, volume, pitch) 只发给这名玩家
			player.playSound(sound, SoundCategory.AMBIENT,
					0.55f + 0.45f * severity, 0.65f + random.nextFloat() * 0.5f);
		}

		// 变暗同理：每秒 0.06 基本等于常驻，压到心境见底也才 ~80 秒一次
		if (config.psychosisDarkness && random.nextFloat() < 0.012f * (0.3f + 0.7f * severity) * scale) {
			if (!player.hasStatusEffect(StatusEffects.DARKNESS)) {
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS,
						100 + random.nextInt(120), 0, true, false, false));
			}
		}
	}
}
