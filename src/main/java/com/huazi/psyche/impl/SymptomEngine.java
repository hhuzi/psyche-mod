package com.huazi.psyche.impl;

import com.huazi.psyche.Psyche;
import com.huazi.psyche.api.ActiveDisease;
import com.huazi.psyche.api.Def;
import com.huazi.psyche.api.DefContext;
import com.huazi.psyche.api.DiseaseDefinition;
import com.huazi.psyche.api.MentalState;
import com.huazi.psyche.api.StageDefinition;
import com.huazi.psyche.api.SymptomType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;

/** 症状执行器：把当前阶段的症状按强度跑一遍 */
public final class SymptomEngine {
	private SymptomEngine() {
	}

	public static void apply(LivingEntity entity, MentalState state, ServerWorld world,
							 DiseaseDefinition def, ActiveDisease active, StageDefinition stage) {
		float intensity = active.intensity();
		for (Def symptom : stage.getSymptoms()) {
			SymptomType type = PsycheRegistries.SYMPTOMS.get(symptom.getType());
			if (type == null) {
				continue;
			}
			try {
				type.apply(new DefContext(entity, world, state, def, active, symptom.getParams(), intensity));
			} catch (RuntimeException ex) {
				Psyche.LOGGER.error("[Psyche] 症状执行失败：{}", symptom.getType(), ex);
			}
		}
	}
}
