package com.huazi.psyche.api;

import com.huazi.psyche.impl.PsycheRegistries;
import com.huazi.psyche.impl.RegistryHolder;
import com.huazi.psyche.impl.StateAccess;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;

/**
 * 给其他 Mod / 附属数据包用的公开入口。这里的 API 尽量保持稳定，
 * 破坏性改动会升 minor 版本并在 CHANGELOG 里写明。
 */
public final class PsycheApi {
	private PsycheApi() {
	}

	private static Identifier id(String path) {
		return new Identifier("psyche", path);
	}

	// ---------------------------------------------------------------- 注册表

	public static DiseaseRegistry registry() {
		return RegistryHolder.registry();
	}

	public static void registerSymptomType(Identifier id, SymptomType type) {
		PsycheRegistries.SYMPTOMS.put(id, type);
	}

	public static void registerTriggerType(Identifier id, TriggerType type) {
		PsycheRegistries.TRIGGERS.put(id, type);
	}

	public static void registerTreatmentType(Identifier id, TreatmentType type) {
		PsycheRegistries.TREATMENTS.put(id, type);
	}

	// ---------------------------------------------------------------- 状态读写

	/** 取得实体精神状态；实体不在服务端或尚未初始化时返回 null */
	public static MentalState state(LivingEntity entity) {
		return StateAccess.get(entity);
	}

	/** 增减精神健康值，会触发 {@link #MENTAL_HEALTH_CHANGED} 事件 */
	public static void addMentalHealth(LivingEntity entity, float delta) {
		StateAccess.addMentalHealth(entity, delta);
	}

	public static void addEmotion(LivingEntity entity, Emotion emotion, float amount) {
		StateAccess.addEmotion(entity, emotion, amount);
	}

	/** 让实体患某种病（只在数据包里有这个病时生效） */
	public static boolean afflict(LivingEntity entity, Identifier diseaseId) {
		return StateAccess.afflict(entity, diseaseId, 0.35f);
	}

	public static boolean cure(LivingEntity entity, Identifier diseaseId) {
		return StateAccess.cure(entity, diseaseId);
	}

	public static Identifier id(String namespace, String path) {
		return new Identifier(namespace, path);
	}

	// ---------------------------------------------------------------- 事件

	public interface MentalHealthChange {
		void onChanged(LivingEntity entity, MentalState state, float oldValue, float newValue);
	}

	public interface DiseaseLifecycle {
		void onDisease(LivingEntity entity, MentalState state, DiseaseDefinition disease, ActiveDisease active);
	}

	public static final Event<MentalHealthChange> MENTAL_HEALTH_CHANGED = EventFactory.createArrayBacked(
			MentalHealthChange.class,
			listeners -> (entity, state, oldValue, newValue) -> {
				for (MentalHealthChange l : listeners) {
					l.onChanged(entity, state, oldValue, newValue);
				}
			});

	public static final Event<DiseaseLifecycle> DISEASE_ONSET = EventFactory.createArrayBacked(
			DiseaseLifecycle.class,
			listeners -> (entity, state, disease, active) -> {
				for (DiseaseLifecycle l : listeners) {
					l.onDisease(entity, state, disease, active);
				}
			});

	public static final Event<DiseaseLifecycle> DISEASE_CURED = EventFactory.createArrayBacked(
			DiseaseLifecycle.class,
			listeners -> (entity, state, disease, active) -> {
				for (DiseaseLifecycle l : listeners) {
					l.onDisease(entity, state, disease, active);
				}
			});

	public static final Event<DiseaseLifecycle> STAGE_CHANGED = EventFactory.createArrayBacked(
			DiseaseLifecycle.class,
			listeners -> (entity, state, disease, active) -> {
				for (DiseaseLifecycle l : listeners) {
					l.onDisease(entity, state, disease, active);
				}
			});
}
