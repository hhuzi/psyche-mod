package com.huazi.psyche.impl;

import java.util.List;

import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.MentalState;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.WaterCreatureEntity;
import net.minecraft.entity.passive.BatEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;

/**
 * 被动恢复（v0.6.1）：身边"安心"的时候，心境会慢慢往回走。
 *
 * 三个恢复源，可叠加，总速度有上限：
 * <ol>
 *   <li><b>任何已驯服的生物</b>（狼/猫/马/鹦鹉……不管是谁驯服的）—— 最有效</li>
 *   <li><b>和平生物</b>（动物、村民、鱼、蝙蝠这类非敌对生物，≥1 只）—— 温和</li>
 *   <li><b>其他玩家</b>（16 格内）—— 但<b>如果人本身是刺激源就不算</b>：
 *       被某玩家打过会写入 {@code stress:player:<uuid>} 标记，标记还在时所有玩家都不提供安慰</li>
 * </ol>
 *
 * 恢复只补到基线（默认 70），不会一路补到 100——100 留给"心情好到爆"的短暂状态。
 * 刚被打过（{@code damage_taken} 标记还在）时暂停恢复，避免"一边挨打一边回血"。
 */
public final class ComfortRecovery {
	private static final String PLAYER_STRESS_PREFIX = "stress:player:";

	private ComfortRecovery() {
	}

	public static void tick(ServerPlayerEntity player, MentalState state, ServerWorld world) {
		PsycheConfig config = PsycheConfig.get();
		if (!config.passiveRecoveryEnabled) {
			return;
		}
		float health = state.getMentalHealth();
		float cap = Math.max(0.0f, config.passiveRecoveryCap);
		if (health >= cap) {
			return;
		}
		// 刚被打过就暂停恢复。一次受击写 1.0，标记每秒衰减 0.4%，
		// 掉到 0.9 大约 26 秒——所以阈值取 0.9 才是"受伤后约 30 秒不回血"；
		// 取 1.5 的话，得挨两下才会触发，和设计意图对不上。
		if (state.getFlag("damage_taken") > 0.9) {
			return;
		}

		Box area = player.getBoundingBox().expand(Math.max(1.0, config.passiveRecoveryRadius));

		boolean anyTamed = !world.getEntitiesByClass(TameableEntity.class, area,
				t -> t.isTamed() && t.isAlive()).isEmpty();

		int peaceful = world.getEntitiesByClass(MobEntity.class, area, ComfortRecovery::isPeaceful).size();

		boolean playerComfort = false;
		if (playerStress(state) <= 0.3) {
			List<ServerPlayerEntity> others = world.getEntitiesByClass(ServerPlayerEntity.class, area,
					p -> p != player && p.isAlive());
			playerComfort = !others.isEmpty();
		}

		float rate = 0.0f;
		if (anyTamed) {
			rate += config.passiveRecoveryPetsRate;
		}
		if (peaceful >= 1) {
			rate += config.passiveRecoveryAnimalsRate;
		}
		if (playerComfort) {
			rate += config.passiveRecoveryPlayersRate;
		}
		if (rate <= 0.0f) {
			return;
		}
		rate = Math.min(rate, config.passiveRecoveryMaxRate);

		float delta = Math.min(rate, cap - health);
		StateAccess.addMentalHealth(player, delta);
		StateAccess.markDirty(player);

		// 安慰环境也补情绪：每 5 秒给一点平静/喜悦，
		// 这样"情绪净值"会从负数转正，心境漂移才会真的往上走
		if (state.getAgeTicks() % 5 == 0) {
			state.addEmotion(com.huazi.psyche.api.Emotion.CALM, config.passiveRecoveryCalm);
			state.addEmotion(com.huazi.psyche.api.Emotion.JOY, config.passiveRecoveryJoy);
			StateAccess.markDirty(player);
		}

		// 偶尔提示一下"在恢复"，不然玩家感觉不到：每 20 秒一次
		if (config.passiveRecoveryFeedback && state.getAgeTicks() % 20 == 0) {
			String who = anyTamed ? "身边的它" : playerComfort ? "身边的人" : "这些动物";
			player.sendMessage(Text.literal("待在" + who + "旁边，心境慢慢缓过来了一点。")
					.formatted(Formatting.GREEN), true);
		}
	}

	/**
	 * 和平生物：不是怪物、也不是敌对生物，属于温和阵营。
	 * 覆盖动物（含已驯服的狼/猫）、村民与流浪商人（都是 {@link PassiveEntity}）、
	 * 鱼类（{@link WaterCreatureEntity}）与蝙蝠（{@link BatEntity}）。
	 */
	public static boolean isPeaceful(MobEntity mob) {
		if (!mob.isAlive() || mob instanceof Monster) {
			return false;
		}
		return mob instanceof PassiveEntity || mob instanceof WaterCreatureEntity || mob instanceof BatEntity;
	}

	/** 玩家造成的压力标记总和（被玩家攻击后写入，随时间衰减） */
	private static double playerStress(MentalState state) {
		double total = 0.0;
		for (var entry : state.getFlags().entrySet()) {
			if (entry.getKey().startsWith(PLAYER_STRESS_PREFIX)) {
				total += entry.getValue();
			}
		}
		return total;
	}
}
