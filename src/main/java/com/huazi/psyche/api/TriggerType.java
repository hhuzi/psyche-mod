package com.huazi.psyche.api;

import net.minecraft.util.Identifier;

/**
 * 触发类型。每秒对"尚未患病"的生物评估一次。
 * 返回 true 表示本秒满足条件，引擎会累计持续时间，
 * 具体需要持续多少秒由参数里的 ticks 字段决定。
 */
public interface TriggerType {
	Identifier getId();

	/** 本秒是否满足触发条件 */
	boolean test(DefContext ctx);

	/** 需要连续满足多少 tick 才真正发病（默认 0 = 立即） */
	default long requiredTicks(DefContext ctx) {
		return ctx.f("ticks", 0.0f) > 0 ? (long) ctx.f("ticks", 0.0f) : 0L;
	}
}
