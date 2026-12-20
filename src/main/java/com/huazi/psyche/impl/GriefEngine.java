package com.huazi.psyche.impl;

import java.util.Map;
import java.util.UUID;

import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.Emotion;
import com.huazi.psyche.api.MentalState;
import com.huazi.psyche.api.PsycheApi;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * 悲伤引擎：只有"和你有关系"的生物死亡才会影响你的心情。
 *
 * 判定规则（可通过 config/psyche.json 逐项开关）：
 * <ul>
 *   <li>已驯服的宠物死亡 → 只影响它的主人</li>
 *   <li>村民死亡 → 只影响和它交易次数最多的那名玩家（且次数需达到门槛）</li>
 *   <li>玩家死亡 → 只影响与他共处时间最久的那名玩家（且时长需达到门槛）</li>
 *   <li><b>其它一切生物</b>（牛羊猪鸡、僵尸苦力怕……）→ 不影响任何人的心情</li>
 * </ul>
 *
 * 这样杀牛吃牛排不会再掉心境了：那是觅食，不是丧亲。
 */
public final class GriefEngine {
	private GriefEngine() {
	}

	public static void onDeath(LivingEntity dead, net.minecraft.entity.damage.DamageSource source) {
		if (!(dead.getWorld() instanceof ServerWorld world)) {
			return;
		}
		PsycheConfig config = PsycheConfig.get();
		MinecraftServer server = world.getServer();
		if (server == null) {
			return;
		}

		if (dead instanceof ServerPlayerEntity deadPlayer) {
			if (!config.griefForPlayers) {
				return;
			}
			witnessPlayerDeath(server, deadPlayer, config);
			return;
		}
		if (dead instanceof TameableEntity pet && pet.isTamed()) {
			if (!config.griefForTamedPets) {
				return;
			}
			witnessPetDeath(server, pet, config);
			return;
		}
		if (dead instanceof VillagerEntity villager) {
			if (!config.griefForVillagers) {
				return;
			}
			witnessVillagerDeath(world, villager, config);
			return;
		}
		// 其它生物：不产生任何情绪反应
	}

	/** 玩家死亡：找他相处最久的那个人 */
	private static void witnessPlayerDeath(MinecraftServer server, ServerPlayerEntity dead, PsycheConfig config) {
		MentalState bestState = null;
		ServerPlayerEntity bestPlayer = null;
		double bestBond = 0.0;
		String key = "player:" + dead.getUuid();

		for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
			if (other == dead) {
				continue;
			}
			MentalState state = StateAccess.get(other);
			if (state == null) {
				continue;
			}
			double bond = state.getBond(key);
			if (bond > bestBond) {
				bestBond = bond;
				bestState = state;
				bestPlayer = other;
			}
		}
		if (bestState == null || bestBond < config.minBondSecondsForGrief) {
			return;
		}
		apply(bestState, bestPlayer, 1.2f, "friend_death");
	}

	/** 宠物死亡：只影响主人（主人在线用实体，离线用存档数据） */
	private static void witnessPetDeath(MinecraftServer server, TameableEntity pet, PsycheConfig config) {
		UUID ownerId = pet.getOwnerUuid();
		if (ownerId == null) {
			return;
		}
		ServerPlayerEntity owner = server.getPlayerManager().getPlayer(ownerId);
		MentalState state = owner != null ? StateAccess.getOrCreate(owner) : storedState(server, ownerId);
		if (state == null) {
			return;
		}
		apply(state, owner, 1.2f, "pet_death");
	}

	/** 村民死亡：只影响和它交易次数最多的玩家 */
	private static void witnessVillagerDeath(ServerWorld world, VillagerEntity villager, PsycheConfig config) {
		PsycheWorldData data = MentalStateManager.data(world);
		if (data == null) {
			return;
		}
		String key = "trade:" + villager.getUuid();
		MentalState bestState = null;
		double bestTrades = 0.0;
		for (MentalState state : data.all()) {
			double trades = state.getBond(key);
			if (trades > bestTrades) {
				bestTrades = trades;
				bestState = state;
			}
		}
		if (bestState == null || bestTrades < config.minTradesForGrief) {
			return;
		}
		ServerPlayerEntity player = world.getServer() == null ? null
				: world.getServer().getPlayerManager().getPlayer(bestState.getOwner());
		apply(bestState, player, 0.9f, "villager_death");
	}

	private static MentalState storedState(MinecraftServer server, UUID playerId) {
		PsycheWorldData data = MentalStateManager.data(server.getOverworld());
		return data == null ? null : data.getExisting(playerId);
	}

	/** 统一施加悲伤；weight 决定强度 */
	private static void apply(MentalState state, ServerPlayerEntity player, float weight, String flag) {
		float oldMental = state.getMentalHealth();
		state.addEmotion(Emotion.SADNESS, 28.0f * weight);
		state.addEmotion(Emotion.FEAR, 8.0f * weight);
		state.setMentalHealth(oldMental - 5.0f * weight);
		state.addFlag("nearby_death", 1.0);
		state.addFlag(flag, 1.0);
		if (player != null) {
			StateAccess.markDirty(player);
			PsycheApi.MENTAL_HEALTH_CHANGED.invoker()
					.onChanged(player, state, oldMental, state.getMentalHealth());
		}
	}

	/** 调试/命令用：列出这名玩家目前关系最深的几条羁绊 */
	public static String describeBonds(MentalState state, int limit) {
		StringBuilder sb = new StringBuilder();
		int count = 0;
		for (Map.Entry<String, Double> entry : state.getBonds().entrySet()) {
			if (count++ >= limit) {
				break;
			}
			sb.append(entry.getKey()).append('=').append(String.format("%.0f", entry.getValue())).append(' ');
		}
		return sb.toString().trim();
	}
}
