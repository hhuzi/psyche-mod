package com.huazi.psyche.api;

import net.minecraft.util.Identifier;

/**
 * 治疗手段。每秒调用一次，返回本秒削掉的严重度（0~1 每秒的增量，
 * 通常是很小的值，例如 0.0002 表示一天能降 0.48）。
 */
public interface TreatmentType {
	Identifier getId();

	float tick(DefContext ctx);
}
