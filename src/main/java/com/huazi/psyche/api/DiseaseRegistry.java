package com.huazi.psyche.api;

import java.util.Collection;

import net.minecraft.util.Identifier;

/**
 * 疾病注册表。数据包里的疾病与代码注册的疾病都汇入这里。
 */
public interface DiseaseRegistry {
	DiseaseDefinition get(Identifier id);

	Collection<DiseaseDefinition> all();

	/** 代码注册。同 id 会被覆盖，方便调试时热改 */
	void register(DiseaseDefinition definition);

	boolean remove(Identifier id);
}
