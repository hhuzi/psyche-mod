package com.huazi.psyche.api;

/**
 * 疾病大类。这是本模组最核心的一条分类原则：
 *
 * <ul>
 *   <li>{@link #PSYCHOLOGICAL} 心理疾病（非器质性）：由心理社会因素诱发，例如长期情绪失衡、
 *       精神健康值过低、经历创伤事件。靠改善环境、陪伴、睡眠、心理治疗缓解。</li>
 *   <li>{@link #PSYCHIATRIC} 精神疾病（器质性）：由躯体因素诱发，例如外伤、中毒、饥饿、
 *       药水效果、高温/低温、窒息。需要药物类手段干预，单纯"心情好"不会痊愈。</li>
 * </ul>
 *
 * 现实中两者界限远比这复杂（很多精神障碍既有器质基础也有心理诱因），
 * 本模组按"致病因素来源"划分，是为了让玩法逻辑清晰，不构成医学分类主张。
 */
public enum DiseaseCategory {
	PSYCHOLOGICAL("psychological", false),
	PSYCHIATRIC("psychiatric", true);

	private final String key;
	private final boolean organic;

	DiseaseCategory(String key, boolean organic) {
		this.key = key;
		this.organic = organic;
	}

	public String getKey() {
		return key;
	}

	/** 是否为器质性（有躯体病因） */
	public boolean isOrganic() {
		return organic;
	}

	public String getTranslationKey() {
		return "psyche.category." + key;
	}

	public static DiseaseCategory byKey(String key) {
		for (DiseaseCategory c : values()) {
			if (c.key.equalsIgnoreCase(key)) {
				return c;
			}
		}
		return null;
	}
}
