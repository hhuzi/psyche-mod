package com.huazi.psyche.impl;

import java.util.ArrayList;
import java.util.List;

import com.huazi.psyche.Psyche;
import com.huazi.psyche.api.MentalState;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * 药物执行器：每秒推进药效倒计时、扣情绪钝化、掷副作用。
 *
 * 副作用是"概率触发"的：药一直在吃，就会每隔一阵子冒一次头晕/嗜睡，
 * 而不是一吃就固定扣血——这样玩家能感到"药在起效，但身体有代价"。
 */
public final class DrugEffects {
	private DrugEffects() {
	}

	/**
	 * @param elapsedTicks 距上次结算过了多少 tick（正常就是配置的 tickIntervalTicks）。
	 *                     早先这里写死 20，配置把模拟间隔调成 40 时药效会莫名缩短一半。
	 */
	public static void tick(ServerPlayerEntity player, MentalState state, int elapsedTicks) {
		if (state.getDrugTicks().isEmpty()) {
			return;
		}
		// 先扣时间，再结算还剩下的药
		state.tickDrugs(elapsedTicks);
		List<String> active = new ArrayList<>(state.getDrugTicks().keySet());
		float seconds = elapsedTicks / 20.0f;
		// 副作用每 10 秒才判定一次：chance 的含义是"这 10 秒内触发的概率"，
		// 否则按秒掷骰子、配上十几秒的持续时间，药吃一整天副作用就会一直挂着。
		// 用 ageTicks 而不是 player.age，间隔改了也还是"每 10 次结算一次"。
		boolean rollSideEffects = state.getAgeTicks() % 10 == 0;

		for (String itemId : active) {
			Identifier drugId = Identifier.tryParse(itemId);
			DrugManager.DrugInfo info = DrugManager.info(drugId);
			if (info == null) {
				continue;
			}
			if (info.mentalDriftPerDay() != 0.0f) {
				// 数据包文档的约定是"负值 = 让心境往上走"（药是来帮忙的），
				// 所以这里要取反；直接加会让所有药反过来往下压心境。
				StateAccess.addMentalHealth(player, -info.mentalDriftPerDay() / 1200.0f * seconds);
			}

			// 剂量：药效期内再吃一片就叠一层。常规剂量只是低概率的"体质反应"，
			// 过量才真会把人放倒——这是 v0.8.1 对"副作用"的重新理解。
			int dose = state.getDrugDoses(itemId);
			if (dose >= 2) {
				// 过量本身就伤身：每多一剂，每秒多掉一点心境
				StateAccess.addMentalHealth(player, -0.02f * (dose - 1) * seconds);
			}

			if (!rollSideEffects) {
				continue;
			}
			double overdose = dose <= 1 ? 1.0 : dose == 2 ? 6.0 : 15.0;
			for (DrugManager.SideEffect effect : info.sideEffects()) {
				if (player.getRandom().nextDouble() > effect.chance() * overdose) {
					continue;
				}
				apply(player, effect);
			}
			if (dose >= 2 && player.getRandom().nextDouble() < 0.05 * dose) {
				player.sendMessage(Text.translatable("psyche.side_effect.overdose"), true);
			}
		}
		StateAccess.markDirty(player);
	}

	private static void apply(ServerPlayerEntity player, DrugManager.SideEffect effect) {
		if ("message".equals(effect.kind())) {
			if (!effect.text().isEmpty()) {
				player.sendMessage(Text.translatable(effect.text()), true);
			}
			return;
		}
		Identifier id = Identifier.tryParse(effect.effect());
		if (id == null) {
			return;
		}
		StatusEffect statusEffect = Registries.STATUS_EFFECT.get(id);
		if (statusEffect == null) {
			Psyche.LOGGER.warn("[Psyche] 未找到状态效果 {}", id);
			return;
		}
		// 已经有同样的效果就不叠，避免副作用刷屏
		if (player.hasStatusEffect(statusEffect)) {
			return;
		}
		player.addStatusEffect(new StatusEffectInstance(statusEffect, effect.duration(), effect.amplifier()));
	}
}
