package com.huazi.psyche.api;

import net.minecraft.util.Identifier;

/** 症状类型。每秒钟对每个患病生物调用一次。 */
public interface SymptomType {
	Identifier getId();

	void apply(DefContext ctx);
}
