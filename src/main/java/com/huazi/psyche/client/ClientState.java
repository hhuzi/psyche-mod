package com.huazi.psyche.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.huazi.psyche.api.Emotion;

/** 客户端缓存的服务端同步数据，供 HUD 与心境面板使用 */
public final class ClientState {
	/** 一条疾病的完整展示信息，全部由服务端下发 */
	public record DiseaseView(String id, String name, String categoryKey, String description,
							  int stage, int maxStage, float severity, String treatments) {
		/** 是否器质性（用翻译键的结尾判断，避免额外字段） */
		public boolean organic() {
			return categoryKey.endsWith("psychiatric");
		}
	}

	public static float mentalHealth = 70.0f;
	public static int deathCount;
	/** 面板底部"正在服用"一行用的数据：药名 / 已叠剂数 / 剩余 tick / 该药满效 tick */
	public record DrugView(String name, int dose, long remaining, long total) {
	}

	public static List<DrugView> drugs = new ArrayList<>();
	/** 还没做检查、因此对玩家隐藏的疾病数量（只给一个数字，不给内容） */
	public static int undetectedCount;
	public static String topEmotion = "";
	public static float topEmotionValue;
	public static final Map<Emotion, Float> emotions = new EnumMap<>(Emotion.class);
	public static List<DiseaseView> diseases = new ArrayList<>();

	private ClientState() {
	}

	public static void update(float mentalHealthValue, int deathCountValue, int undetected, String emotion,
							  float emotionValue, Map<Emotion, Float> emotionValues,
							  List<DiseaseView> diseaseList, List<DrugView> drugList) {
		mentalHealth = mentalHealthValue;
		deathCount = deathCountValue;
		undetectedCount = undetected;
		topEmotion = emotion;
		topEmotionValue = emotionValue;
		emotions.clear();
		emotions.putAll(emotionValues);
		diseases = diseaseList;
		drugs = drugList;
	}

	public static void reset() {
		mentalHealth = 70.0f;
		deathCount = 0;
		undetectedCount = 0;
		topEmotion = "";
		topEmotionValue = 0.0f;
		emotions.clear();
		diseases = new ArrayList<>();
		drugs = new ArrayList<>();
	}
}
