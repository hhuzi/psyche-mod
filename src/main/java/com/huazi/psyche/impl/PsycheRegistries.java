package com.huazi.psyche.impl;

import java.util.HashMap;
import java.util.Map;

import com.huazi.psyche.api.SymptomType;
import com.huazi.psyche.api.TreatmentType;
import com.huazi.psyche.api.TriggerType;
import net.minecraft.util.Identifier;

/**
 * 症状 / 触发器 / 治疗手段的类型注册表。
 * 第三方 Mod 通过 PsycheApi.registerXxxType 往这里塞自己的实现。
 */
public final class PsycheRegistries {
	public static final Map<Identifier, SymptomType> SYMPTOMS = new HashMap<>();
	public static final Map<Identifier, TriggerType> TRIGGERS = new HashMap<>();
	public static final Map<Identifier, TreatmentType> TREATMENTS = new HashMap<>();

	private PsycheRegistries() {
	}
}
