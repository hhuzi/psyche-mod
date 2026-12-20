package com.huazi.psyche.api;

/**
 * 六维情绪。所有情绪取值 0~100，会随时间自然衰减。
 * valence 表示该情绪对精神健康的倾向：正数改善，负数消耗。
 */
public enum Emotion {
	JOY("joy", 1.0f),
	SADNESS("sadness", -1.0f),
	FEAR("fear", -0.9f),
	ANGER("anger", -0.6f),
	ANXIETY("anxiety", -1.0f),
	CALM("calm", 0.7f);

	private final String key;
	private final float valence;

	Emotion(String key, float valence) {
		this.key = key;
		this.valence = valence;
	}

	public String getKey() {
		return key;
	}

	public float getValence() {
		return valence;
	}

	public String getTranslationKey() {
		return "psyche.emotion." + key;
	}

	public static Emotion byKey(String key) {
		for (Emotion e : values()) {
			if (e.key.equalsIgnoreCase(key)) {
				return e;
			}
		}
		return null;
	}
}
