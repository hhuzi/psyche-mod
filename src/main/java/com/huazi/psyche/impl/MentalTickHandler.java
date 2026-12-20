package com.huazi.psyche.impl;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.huazi.psyche.Psyche;
import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.MentalState;
import com.huazi.psyche.net.PsycheNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * 每秒一次的世界模拟：情绪 → 精神健康 → 疾病推进 → HUD 同步。
 *
 * 性能取舍：非玩家生物只有在"配置允许 + 附近有玩家"时才建立状态，
 * 避免为几百格外的牛羊浪费算力与存档。
 */
public class MentalTickHandler implements ServerTickEvents.EndTick {
	private int ticks;
	private int sincePrune;

	@Override
	public void onEndTick(MinecraftServer server) {
		PsycheConfig config = PsycheConfig.get();
		if (!config.enabled) {
			return;
		}
		int interval = Math.max(20, config.tickIntervalTicks);
		if (++ticks % interval != 0) {
			return;
		}

		// 难度跟随世界：取主世界当前难度，供 DifficultyScale 使用
		ServerWorld overworld = server.getOverworld();
		if (overworld != null) {
			DifficultyScale.update(overworld.getDifficulty());
		}

		for (ServerWorld world : server.getWorlds()) {
			for (Entity entity : world.iterateEntities()) {
				if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
					continue;
				}
				if (!AffectFilter.affects(living)) {
					continue;
				}
				boolean player = living instanceof ServerPlayerEntity;

				MentalState state = StateAccess.get(living);
				if (state == null && !player && !nearPlayer(world, living, config.simulationRadius)) {
					continue;
				}
				state = StateAccess.getOrCreate(living);
				if (state == null) {
					continue;
				}

				state.tickAge();
				try {
					EmotionEngine.tick(living, state, world);
					DiseaseEngine.tick(living, state, world);
				} catch (RuntimeException e) {
					Psyche.LOGGER.error("[Psyche] 精神状态模拟异常：{}", living.getName().getString(), e);
				}

				if (player) {
					ServerPlayerEntity serverPlayer = (ServerPlayerEntity) living;
					// 玩家侧的各种演出、药效、同步全在这里。任何一处抛异常都会顺着
					// 服务端 tick 线程往上冒，把整个存档的 tick 打死——这里必须兜住。
					try {
						PsychosisEngine.tick(serverPlayer, state);
						DrugEffects.tick(serverPlayer, state, interval);
						ComfortRecovery.tick(serverPlayer, state, world);
						PsycheNetworking.sendState(serverPlayer, state);
					} catch (RuntimeException e) {
						Psyche.LOGGER.error("[Psyche] 玩家状态更新异常：{}", serverPlayer.getName().getString(), e);
					}
				}
			}
		}

		// 每 ~5 分钟清理一次无意义状态
		if (++sincePrune >= 300) {
			sincePrune = 0;
			prune(server);
		}
	}

	private void prune(MinecraftServer server) {
		Set<UUID> keep = new HashSet<>();
		server.getPlayerManager().getPlayerList().forEach(p -> keep.add(p.getUuid()));
		PsycheWorldData data = MentalStateManager.data(server.getOverworld());
		if (data != null) {
			int removed = data.prune(keep);
			if (removed > 0) {
				Psyche.LOGGER.info("[Psyche] 清理 {} 条无意义精神状态数据", removed);
			}
		}
	}

	private static boolean nearPlayer(ServerWorld world, LivingEntity entity, double radius) {
		double r2 = radius * radius;
		for (ServerPlayerEntity player : world.getPlayers()) {
			if (player.squaredDistanceTo(entity) <= r2) {
				return true;
			}
		}
		return false;
	}
}
