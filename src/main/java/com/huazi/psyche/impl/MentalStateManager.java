package com.huazi.psyche.impl;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentStateManager;

/** 统一的存档数据入口 */
public final class MentalStateManager {
	private MentalStateManager() {
	}

	public static PsycheWorldData data(ServerWorld world) {
		if (world == null) {
			return null;
		}
		ServerWorld overworld = world.getServer().getOverworld();
		PersistentStateManager manager = overworld.getPersistentStateManager();
		return manager.getOrCreate(PsycheWorldData::fromNbt, PsycheWorldData::new, PsycheWorldData.ID);
	}
}
