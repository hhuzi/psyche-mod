package com.huazi.psyche.impl;

import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.ActiveDisease;
import com.huazi.psyche.api.Def;
import com.huazi.psyche.api.DefContext;
import com.huazi.psyche.api.DiseaseDefinition;
import com.huazi.psyche.api.MentalState;
import com.huazi.psyche.api.PsycheApi;
import com.huazi.psyche.api.StageDefinition;
import com.huazi.psyche.api.SymptomType;
import com.huazi.psyche.api.TreatmentType;
import com.huazi.psyche.api.TriggerType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 疾病引擎：推进病情、应用症状、结算治疗、判断新发。
 */
public final class DiseaseEngine {
	/** 触发器持续计时（临时数据，不落盘；读档后重新计时是可接受的） */
	private static final Map<UUID, Map<String, Long>> TRIGGER_COUNTERS = new HashMap<>();
	private static final long TICK_STEP = 20L;
	private static final float SEVERITY_FLOOR = 0.01f;

	private DiseaseEngine() {
	}

	public static void tick(LivingEntity entity, MentalState state, ServerWorld world) {
		PsycheWorldData data = MentalStateManager.data(world);
		if (data == null) {
			return;
		}

		// ---------------- 1. 已有疾病推进 ----------------
		for (ActiveDisease active : new ArrayList<>(state.getDiseases().values())) {
			DiseaseDefinition def = RegistryHolder.registry().get(active.getId());
			if (def == null) {
				state.removeDisease(active.getId());
				continue;
			}
			active.addAgeTicks(TICK_STEP);
			active.addTicksInStage(TICK_STEP);

			StageDefinition stage = def.stage(active.getStage());

			// 阶段推进
			if (active.getStage() < def.getMaxStage() && active.getTicksInStage() >= stage.getMinTicks()) {
				active.setStage(active.getStage() + 1);
				PsycheApi.STAGE_CHANGED.invoker().onDisease(entity, state, def, active);
				stage = def.stage(active.getStage());
			}

			// 病情自然恶化
			active.addSeverity(stage.severityDriftPerSecond());

			// 对精神健康的影响
			float mentalDrift = stage.mentalDriftPerSecond();
			if (mentalDrift != 0.0f) {
				StateAccess.addMentalHealth(entity, mentalDrift);
			}

			// 症状
			if (active.getSeverity() > SEVERITY_FLOOR) {
				SymptomEngine.apply(entity, state, world, def, active, stage);
			}

			// 治疗结算
			float healed = 0.0f;
			for (Def treatment : def.getTreatments()) {
				TreatmentType type = PsycheRegistries.TREATMENTS.get(treatment.getType());
				if (type == null) {
					continue;
				}
				DefContext ctx = new DefContext(entity, world, state, def, active, treatment.getParams(), active.intensity());
				try {
					healed += type.tick(ctx);
				} catch (RuntimeException ex) {
					com.huazi.psyche.Psyche.LOGGER.error("[Psyche] 治疗手段执行失败：{}", treatment.getType(), ex);
				}
			}
			if (healed != 0.0f) {
				active.addSeverity(-healed);
			}

			// 痊愈判定
			if (active.getSeverity() <= SEVERITY_FLOOR && !active.isChronic()) {
				state.removeDisease(active.getId());
				PsycheApi.DISEASE_CURED.invoker().onDisease(entity, state, def, active);
				resetCounters(entity, def.getId());
				data.markDirty();
			}
		}

		// ---------------- 2. 新发判定 ----------------
		if (!PsycheConfig.get().allowNewDiseases) {
			return;
		}
		// 和平难度下不再自然发病（已有的病照常推进、照常可治）
		if (DifficultyScale.blocksNewDiseases()) {
			return;
		}
		Map<String, Long> counters = TRIGGER_COUNTERS.computeIfAbsent(entity.getUuid(), k -> new HashMap<>());
		for (DiseaseDefinition def : new ArrayList<>(RegistryHolder.registry().all())) {
			if (state.hasDisease(def.getId())) {
				continue;
			}
			if (!def.getApplicability().matches(entity)) {
				continue;
			}
			if (def.getTriggers().isEmpty()) {
				continue;
			}
			if (evaluateTriggers(entity, state, world, def, counters)) {
				StateAccess.afflict(entity, def.getId(), 0.3f);
				applyComorbidities(entity, def);
				// 清掉这条疾病的计时器，避免刚痊愈又立刻复发；
				// 只清自己，别把别的病正在攒的进度一起抹掉（早先 clear() 就会误伤）
				resetCounters(entity, def.getId());
			}
		}
	}

	private static boolean evaluateTriggers(LivingEntity entity, MentalState state, ServerWorld world,
										   DiseaseDefinition def, Map<String, Long> counters) {
		int satisfied = 0;
		int total = 0;
		// 难度缩放在这里生效：简单难度攒得慢，困难攒得快，和平直接不攒
		long step = Math.max(1L, Math.round(TICK_STEP * DifficultyScale.triggerRate()));
		for (int i = 0; i < def.getTriggers().size(); i++) {
			Def triggerDef = def.getTriggers().get(i);
			TriggerType type = PsycheRegistries.TRIGGERS.get(triggerDef.getType());
			if (type == null) {
				total++;
				continue;
			}
			total++;
			String key = def.getId() + "#" + i;
			try {
				DefContext ctx = new DefContext(entity, world, state, def, null, triggerDef.getParams(), 1.0f);
				if (type.test(ctx)) {
					long value = counters.getOrDefault(key, 0L) + step;
					counters.put(key, value);
					if (value >= Math.max(0L, type.requiredTicks(ctx))) {
						satisfied++;
						counters.put(key, 0L);
					}
				} else {
					counters.put(key, 0L);
				}
			} catch (RuntimeException ex) {
				com.huazi.psyche.Psyche.LOGGER.error("[Psyche] 触发器执行失败：{}", triggerDef.getType(), ex);
			}
		}
		if (total == 0) {
			return false;
		}
		return def.isRequireAllTriggers() ? satisfied >= total : satisfied > 0;
	}

	private static void applyComorbidities(LivingEntity entity, DiseaseDefinition def) {
		if (def.getComorbidities().isEmpty()) {
			return;
		}
		ServerWorld world = (ServerWorld) entity.getWorld();
		for (Map.Entry<Identifier, Float> e : def.getComorbidities().entrySet()) {
			if (world.getRandom().nextFloat() < e.getValue()) {
				StateAccess.afflict(entity, e.getKey(), 0.25f);
			}
		}
	}

	/** 只清"某一条疾病"的触发器计时，不影响该生物其它疾病的积累进度 */
	private static void resetCounters(LivingEntity entity, Identifier diseaseId) {
		Map<String, Long> counters = TRIGGER_COUNTERS.get(entity.getUuid());
		if (counters == null) {
			return;
		}
		String prefix = diseaseId + "#";
		counters.keySet().removeIf(key -> key.startsWith(prefix));
	}

	public static void clearCounters(UUID uuid) {
		TRIGGER_COUNTERS.remove(uuid);
	}
}
