package com.huazi.psyche.api;

import com.google.gson.JsonObject;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * 症状 / 触发器 / 治疗手段在执行时拿到的上下文。
 * 里面同时给出实体、状态、疾病定义、疾病实例与该条目的原始参数。
 */
public class DefContext {
	private final LivingEntity entity;
	private final ServerWorld world;
	private final MentalState state;
	private final DiseaseDefinition disease;
	private final ActiveDisease active;
	private final JsonObject params;
	private final float intensity;

	public DefContext(LivingEntity entity, ServerWorld world, MentalState state,
					  DiseaseDefinition disease, ActiveDisease active, JsonObject params, float intensity) {
		this.entity = entity;
		this.world = world;
		this.state = state;
		this.disease = disease;
		this.active = active;
		this.params = params == null ? new JsonObject() : params;
		this.intensity = intensity;
	}

	public LivingEntity getEntity() {
		return entity;
	}

	public ServerWorld getWorld() {
		return world;
	}

	public MentalState getState() {
		return state;
	}

	public DiseaseDefinition getDisease() {
		return disease;
	}

	public ActiveDisease getActive() {
		return active;
	}

	public JsonObject getParams() {
		return params;
	}

	/** 症状 / 触发器强度倍率，由病情严重度与阶段决定 */
	public float getIntensity() {
		return intensity;
	}

	public float f(String key, float fallback) {
		return params.has(key) && !params.get(key).isJsonNull() ? params.get(key).getAsFloat() : fallback;
	}

	public int i(String key, int fallback) {
		return params.has(key) && !params.get(key).isJsonNull() ? params.get(key).getAsInt() : fallback;
	}

	public String s(String key, String fallback) {
		return params.has(key) && !params.get(key).isJsonNull() ? params.get(key).getAsString() : fallback;
	}

	public boolean b(String key, boolean fallback) {
		return params.has(key) && !params.get(key).isJsonNull() ? params.get(key).getAsBoolean() : fallback;
	}
}
