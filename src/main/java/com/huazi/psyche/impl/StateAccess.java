package com.huazi.psyche.impl;

import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.ActiveDisease;
import com.huazi.psyche.api.DiseaseDefinition;
import com.huazi.psyche.api.Emotion;
import com.huazi.psyche.api.MentalState;
import com.huazi.psyche.api.PsycheApi;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * 所有"取状态 / 改状态"操作都从这里走，保证事件与脏标记只在一个地方触发。
 */
public final class StateAccess {
	private StateAccess() {
	}

	public static MentalState get(LivingEntity entity) {
		if (entity == null || !(entity.getWorld() instanceof ServerWorld world)) {
			return null;
		}
		PsycheWorldData data = MentalStateManager.data(world);
		return data == null ? null : data.getExisting(entity.getUuid());
	}

	/** 需要时建档。会对"是否值得跟踪"做一次检查，避免为满世界的鸡鸭建档 */
	public static MentalState getOrCreate(LivingEntity entity) {
		if (entity == null || !(entity.getWorld() instanceof ServerWorld world)) {
			return null;
		}
		PsycheWorldData data = MentalStateManager.data(world);
		if (data == null) {
			return null;
		}
		MentalState existing = data.getExisting(entity.getUuid());
		if (existing != null) {
			return existing;
		}
		boolean player = entity instanceof net.minecraft.server.network.ServerPlayerEntity;
		if (!player && !PsycheConfig.get().affectAllLivingEntities) {
			return null;
		}
		data.markDirty();
		return data.getOrCreate(entity.getUuid());
	}

	/** 强制建档，忽略配置（命令、外挂 API 用） */
	public static MentalState forceGetOrCreate(LivingEntity entity) {
		if (entity == null || !(entity.getWorld() instanceof ServerWorld world)) {
			return null;
		}
		PsycheWorldData data = MentalStateManager.data(world);
		if (data == null) {
			return null;
		}
		data.markDirty();
		return data.getOrCreate(entity.getUuid());
	}

	public static void addMentalHealth(LivingEntity entity, float delta) {
		MentalState state = get(entity);
		if (state == null || delta == 0) {
			return;
		}
		float old = state.getMentalHealth();
		state.setMentalHealth(old + delta);
		float now = state.getMentalHealth();
		if (now != old) {
			markDirty(entity);
			PsycheApi.MENTAL_HEALTH_CHANGED.invoker().onChanged(entity, state, old, now);
		}
	}

	public static void addEmotion(LivingEntity entity, Emotion emotion, float amount) {
		MentalState state = get(entity);
		if (state == null) {
			return;
		}
		state.addEmotion(emotion, amount);
		markDirty(entity);
	}

	public static boolean afflict(LivingEntity entity, Identifier diseaseId, float severity) {
		MentalState state = getOrCreate(entity);
		if (state == null) {
			return false;
		}
		DiseaseDefinition def = RegistryHolder.registry().get(diseaseId);
		if (def == null || state.hasDisease(diseaseId)) {
			return false;
		}
		ActiveDisease active = new ActiveDisease(diseaseId, severity);
		active.setChronic(def.isChronic());
		state.putDisease(active);
		markDirty(entity);
		PsycheApi.DISEASE_ONSET.invoker().onDisease(entity, state, def, active);
		return true;
	}

	public static boolean cure(LivingEntity entity, Identifier diseaseId) {
		MentalState state = get(entity);
		if (state == null) {
			return false;
		}
		ActiveDisease removed = state.removeDisease(diseaseId);
		if (removed == null) {
			return false;
		}
		markDirty(entity);
		DiseaseDefinition def = RegistryHolder.registry().get(diseaseId);
		if (def != null) {
			PsycheApi.DISEASE_CURED.invoker().onDisease(entity, state, def, removed);
		}
		return true;
	}

	public static void markDirty(LivingEntity entity) {
		if (entity != null && entity.getWorld() instanceof ServerWorld world) {
			PsycheWorldData data = MentalStateManager.data(world);
			if (data != null) {
				data.markDirty();
			}
		}
	}
}
