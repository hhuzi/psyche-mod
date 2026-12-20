package com.huazi.psyche.api;

import java.util.List;

/**
 * 疾病的阶段定义。一个疾病可以有 1~5 个阶段，随患病时长推进。
 *
 * @param index              阶段下标，从 0 开始
 * @param minTicks           进入下一阶段所需的滞留时间（tick）
 * @param mentalDriftPerDay  该阶段每天对精神健康值的影响（负数=恶化）
 * @param severityDriftPerDay 该阶段每天对病情严重度的影响
 * @param symptoms           该阶段生效的症状列表
 */
public class StageDefinition {
	private final int index;
	private final long minTicks;
	private final float mentalDriftPerDay;
	private final float severityDriftPerDay;
	private final List<Def> symptoms;

	public StageDefinition(int index, long minTicks, float mentalDriftPerDay, float severityDriftPerDay, List<Def> symptoms) {
		this.index = index;
		this.minTicks = minTicks;
		this.mentalDriftPerDay = mentalDriftPerDay;
		this.severityDriftPerDay = severityDriftPerDay;
		this.symptoms = symptoms;
	}

	public int getIndex() {
		return index;
	}

	public long getMinTicks() {
		return minTicks;
	}

	public float getMentalDriftPerDay() {
		return mentalDriftPerDay;
	}

	public float getSeverityDriftPerDay() {
		return severityDriftPerDay;
	}

	public List<Def> getSymptoms() {
		return symptoms;
	}

	/** 每秒的精神健康漂移 */
	public float mentalDriftPerSecond() {
		return mentalDriftPerDay / 24000.0f * 20.0f;
	}

	/** 每秒的严重度漂移 */
	public float severityDriftPerSecond() {
		return severityDriftPerDay / 24000.0f * 20.0f;
	}
}
