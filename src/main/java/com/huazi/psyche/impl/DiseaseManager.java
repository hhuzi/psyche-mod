package com.huazi.psyche.impl;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.huazi.psyche.Psyche;
import com.huazi.psyche.api.Applicability;
import com.huazi.psyche.api.Def;
import com.huazi.psyche.api.DiseaseCategory;
import com.huazi.psyche.api.DiseaseDefinition;
import com.huazi.psyche.api.DiseaseRegistry;
import com.huazi.psyche.api.StageDefinition;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

/**
 * 疾病定义加载器。
 *
 * 数据包路径：data/&lt;namespace&gt;/psyche/diseases/&lt;name&gt;.json
 * 疾病 id 即为 namespace:name。
 *
 * 注意：这里刻意不缓存"找不到"的结果，热重载（/reload）后新加的疾病立即可用。
 */
public class DiseaseManager implements DiseaseRegistry, SimpleSynchronousResourceReloadListener {
	private static final String DIR = "psyche/diseases";
	private static final Identifier RELOAD_ID = new Identifier(Psyche.MOD_ID, "diseases");

	private final Map<Identifier, DiseaseDefinition> fromDatapack = new LinkedHashMap<>();
	private final Map<Identifier, DiseaseDefinition> fromCode = new LinkedHashMap<>();

	@Override
	public Identifier getFabricId() {
		return RELOAD_ID;
	}

	@Override
	public void reload(ResourceManager manager) {
		fromDatapack.clear();
		Map<Identifier, Resource> found = manager.findResources(DIR, path -> path.getPath().endsWith(".json"));
		for (Map.Entry<Identifier, Resource> entry : found.entrySet()) {
			Identifier fileId = entry.getKey();
			String path = fileId.getPath();
			String name = path.substring((DIR + "/").length(), path.length() - ".json".length());
			Identifier diseaseId = new Identifier(fileId.getNamespace(), name);
			try (InputStream in = entry.getValue().getInputStream()) {
				String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
				DiseaseDefinition def = parse(diseaseId, JsonParser.parseString(json).getAsJsonObject());
				fromDatapack.put(diseaseId, def);
			} catch (IOException | RuntimeException e) {
				Psyche.LOGGER.error("[Psyche] 疾病定义解析失败：{}", diseaseId, e);
			}
		}
		Psyche.LOGGER.info("[Psyche] 已载入 {} 个数据包疾病定义", fromDatapack.size());
	}

	// ------------------------------------------------------------------ 解析

	private static DiseaseDefinition parse(Identifier id, JsonObject json) {
		DiseaseCategory category = DiseaseCategory.byKey(json.has("category") ? json.get("category").getAsString() : "");
		if (category == null) {
			throw new IllegalArgumentException("category 必须是 psychological 或 psychiatric");
		}
		String displayName = json.has("display_name") ? json.get("display_name").getAsString() : "psyche.disease." + id.getPath();
		String description = json.has("description") ? json.get("description").getAsString() : "";

		Applicability applicability = parseApplicability(json.has("applicability") ? json.getAsJsonObject("applicability") : null);
		String mode = json.has("trigger_mode") ? json.get("trigger_mode").getAsString() : "any";
		boolean requireAll = "all".equalsIgnoreCase(mode);

		List<Def> triggers = parseDefs(json.has("triggers") ? json.getAsJsonArray("triggers") : null);
		List<StageDefinition> stages = parseStages(json.has("stages") ? json.getAsJsonArray("stages") : null);
		List<Def> treatments = parseDefs(json.has("treatments") ? json.getAsJsonArray("treatments") : null);

		Map<Identifier, Float> comorbidities = new LinkedHashMap<>();
		if (json.has("comorbidities")) {
			JsonObject obj = json.getAsJsonObject("comorbidities");
			for (String key : obj.keySet()) {
				Identifier other = Identifier.tryParse(key);
				if (other != null) {
					comorbidities.put(other, obj.get(key).getAsFloat());
				}
			}
		}

		boolean chronic = json.has("chronic") && json.get("chronic").getAsBoolean();
		int color = json.has("color") ? json.get("color").getAsInt() : (category.isOrganic() ? 0x9C6BFF : 0x4FB3D9);
		// 需要的检查手段：心理疾病默认心理访谈，精神疾病默认脑电波
		String exam = json.has("exam") ? json.get("exam").getAsString()
				: (category.isOrganic() ? "eeg" : "interview");

		return new DiseaseDefinition(id, category, displayName, description, applicability, requireAll,
				triggers, stages, treatments, comorbidities, chronic, color, exam);
	}

	private static Applicability parseApplicability(JsonObject json) {
		Set<Identifier> types = new LinkedHashSet<>();
		Set<Identifier> tags = new LinkedHashSet<>();
		Set<Identifier> exclude = new LinkedHashSet<>();
		if (json != null) {
			readIds(json, "types", types);
			readIds(json, "tags", tags);
			readIds(json, "exclude", exclude);
		}
		return new Applicability(types, tags, exclude);
	}

	private static void readIds(JsonObject json, String key, Set<Identifier> target) {
		if (!json.has(key) || !json.get(key).isJsonArray()) {
			return;
		}
		for (JsonElement e : json.getAsJsonArray(key)) {
			Identifier id = Identifier.tryParse(e.getAsString());
			if (id != null) {
				target.add(id);
			}
		}
	}

	private static List<Def> parseDefs(JsonArray array) {
		List<Def> list = new ArrayList<>();
		if (array == null) {
			return list;
		}
		for (JsonElement e : array) {
			if (!e.isJsonObject()) {
				continue;
			}
			JsonObject obj = e.getAsJsonObject();
			if (!obj.has("type")) {
				Psyche.LOGGER.warn("[Psyche] 条目缺少 type 字段，已跳过：{}", obj);
				continue;
			}
			Identifier type = Identifier.tryParse(obj.get("type").getAsString());
			if (type == null) {
				continue;
			}
			JsonObject params = obj.deepCopy();
			params.remove("type");
			list.add(new Def(type, params));
		}
		return list;
	}

	private static List<StageDefinition> parseStages(JsonArray array) {
		List<StageDefinition> stages = new ArrayList<>();
		if (array == null || array.isEmpty()) {
			stages.add(new StageDefinition(0, Long.MAX_VALUE, -2.0f, 1.0f, List.of()));
			return stages;
		}
		for (int i = 0; i < array.size(); i++) {
			JsonObject obj = array.get(i).getAsJsonObject();
			long minTicks = obj.has("min_ticks") ? obj.get("min_ticks").getAsLong() : 24000L * 2;
			float mentalDrift = obj.has("mental_drift_per_day") ? obj.get("mental_drift_per_day").getAsFloat() : -2.0f;
			float severityDrift = obj.has("severity_drift_per_day") ? obj.get("severity_drift_per_day").getAsFloat() : 1.0f;
			List<Def> symptoms = parseDefs(obj.has("symptoms") ? obj.getAsJsonArray("symptoms") : null);
			stages.add(new StageDefinition(i, minTicks, mentalDrift, severityDrift, symptoms));
		}
		return stages;
	}

	// ------------------------------------------------------------------ 注册表

	@Override
	public DiseaseDefinition get(Identifier id) {
		DiseaseDefinition def = fromDatapack.get(id);
		return def != null ? def : fromCode.get(id);
	}

	@Override
	public Collection<DiseaseDefinition> all() {
		Map<Identifier, DiseaseDefinition> merged = new HashMap<>(fromDatapack);
		merged.putAll(fromCode);
		return merged.values();
	}

	@Override
	public void register(DiseaseDefinition definition) {
		fromCode.put(definition.getId(), definition);
	}

	@Override
	public boolean remove(Identifier id) {
		boolean removed = fromCode.remove(id) != null;
		return fromDatapack.remove(id) != null || removed;
	}

	public int size() {
		return all().size();
	}
}
