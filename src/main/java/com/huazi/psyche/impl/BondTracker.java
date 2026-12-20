package com.huazi.psyche.impl;

import com.huazi.psyche.api.MentalState;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;

import java.util.List;

/**
 * 关系记账：交易次数与共处时长。
 *
 * 交易次数由 {@code TradeOutputSlotMixin} 在真正完成一次交易的瞬间累加，
 * 不是"打开界面就算"，所以刷界面不会虚增。
 */
public final class BondTracker {
	private BondTracker() {
	}

	/** 完成一次村民交易 */
	public static void recordTrade(ServerPlayerEntity player, VillagerEntity villager) {
		MentalState state = StateAccess.getOrCreate(player);
		if (state == null) {
			return;
		}
		state.addBond("trade:" + villager.getUuid(), 1.0);
		StateAccess.markDirty(player);
	}

	/** 每秒扫描一次：和附近的玩家累计共处秒数 */
	public static void recordCoPresence(ServerPlayerEntity player, List<ServerPlayerEntity> nearby, double seconds) {
		if (nearby.isEmpty()) {
			return;
		}
		MentalState state = StateAccess.getOrCreate(player);
		if (state == null) {
			return;
		}
		for (ServerPlayerEntity other : nearby) {
			state.addBond("player:" + other.getUuid(), seconds);
		}
		StateAccess.markDirty(player);
	}

	public static double tradesWith(MentalState state, VillagerEntity villager) {
		return state == null ? 0.0 : state.getBond("trade:" + villager.getUuid());
	}

	public static Box scanBox(ServerPlayerEntity player, double radius) {
		return player.getBoundingBox().expand(radius);
	}
}
