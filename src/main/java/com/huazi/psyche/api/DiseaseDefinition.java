package com.huazi.psyche.api;

import java.util.List;
import java.util.Map;

import net.minecraft.util.Identifier;

/**
 * 一份疾病定义。可以由数据包 JSON 载入，也可以由其他 Mod 通过
 * {@link PsycheApi#registry()} 在代码里注册。
 */
public class DiseaseDefinition {
	private final Identifier id;
	private final DiseaseCategory category;
	private final String displayName;
	private final String description;
	private final Applicability applicability;
	private final boolean requireAllTriggers;
	private final List<Def> triggers;
	private final List<StageDefinition> stages;
	private final List<Def> treatments;
	private final Map<Identifier, Float> comorbidities;
	private final boolean chronic;
	private final int color;
	/**
	 * 确诊这个病需要哪种检查。默认：心理疾病 = {@code interview}，精神疾病 = {@code eeg}。
	 * 未确诊前疾病对玩家完全隐藏，也无法在手机药店里买到对应药物。
	 */
	private final String exam;

	public DiseaseDefinition(Identifier id, DiseaseCategory category, String displayName, String description,
							 Applicability applicability, boolean requireAllTriggers, List<Def> triggers,
							 List<StageDefinition> stages, List<Def> treatments,
							 Map<Identifier, Float> comorbidities, boolean chronic, int color, String exam) {
		this.id = id;
		this.category = category;
		this.displayName = displayName;
		this.description = description;
		this.applicability = applicability;
		this.requireAllTriggers = requireAllTriggers;
		this.triggers = triggers;
		this.stages = stages;
		this.treatments = treatments;
		this.comorbidities = comorbidities;
		this.chronic = chronic;
		this.color = color;
		this.exam = exam;
	}

	public String getExam() {
		return exam;
	}

	public Identifier getId() {
		return id;
	}

	public DiseaseCategory getCategory() {
		return category;
	}

	/** 显示名。以 "{" 开头视为翻译键，否则为字面量 */
	public String getDisplayName() {
		return displayName;
	}

	public String getDescription() {
		return description;
	}

	public Applicability getApplicability() {
		return applicability;
	}

	public boolean isRequireAllTriggers() {
		return requireAllTriggers;
	}

	public List<Def> getTriggers() {
		return triggers;
	}

	public List<StageDefinition> getStages() {
		return stages;
	}

	public List<Def> getTreatments() {
		return treatments;
	}

	public Map<Identifier, Float> getComorbidities() {
		return comorbidities;
	}

	public boolean isChronic() {
		return chronic;
	}

	public int getColor() {
		return color;
	}

	public int getMaxStage() {
		return Math.max(0, stages.size() - 1);
	}

	public StageDefinition stage(int index) {
		if (stages.isEmpty()) {
			return new StageDefinition(0, Long.MAX_VALUE, 0.0f, 0.0f, List.of());
		}
		return stages.get(Math.max(0, Math.min(index, stages.size() - 1)));
	}
}
