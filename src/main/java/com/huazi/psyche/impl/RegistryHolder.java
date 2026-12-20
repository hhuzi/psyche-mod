package com.huazi.psyche.impl;

import com.huazi.psyche.api.DiseaseRegistry;

/** 持有当前生效的疾病注册表实例，避免 API 层直接依赖 impl 的构造时机 */
public final class RegistryHolder {
	private static DiseaseRegistry registry;

	private RegistryHolder() {
	}

	public static DiseaseRegistry registry() {
		if (registry == null) {
			throw new IllegalStateException("Psyche 尚未初始化，无法访问疾病注册表");
		}
		return registry;
	}

	public static void set(DiseaseRegistry value) {
		registry = value;
	}
}
