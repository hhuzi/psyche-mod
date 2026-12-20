package com.huazi.psyche.impl;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.huazi.psyche.Psyche;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

/**
 * 药物价目与副作用表。数据包路径：data/&lt;namespace&gt;/psyche/drugs/&lt;name&gt;.json
 * 药物 id 必须与已注册物品一致（例如 psyche:antidepressant）。
 *
 * 药效持续时间、副作用、情绪钝化都在这里配，代码只负责按秒执行。
 */
public class DrugManager implements SimpleSynchronousResourceReloadListener {
	private static final String DIR = "psyche/drugs";
	private static final Identifier RELOAD_ID = new Identifier(Psyche.MOD_ID, "drugs");

	/** 一条副作用：状态效果 或 行动栏消息 */
	public record SideEffect(String kind, String effect, int duration, int amplifier, double chance, String text) {
	}

	/** 药物价目条目 */
	public record DrugInfo(String displayName, String description, int price, int durationTicks,
						   float mentalDriftPerDay, List<SideEffect> sideEffects) {
	}

	private static final Map<Identifier, DrugInfo> DRUGS = new LinkedHashMap<>();
	private static DrugManager instance;

	public DrugManager() {
		instance = this;
	}

	public static DrugManager get() {
		return instance;
	}

	public static Map<Identifier, DrugInfo> all() {
		return DRUGS;
	}

	/** 客户端没有数据包加载器，取不到时返回 null，调用方要能接受 */
	public static DrugInfo info(Identifier id) {
		return id == null ? null : DRUGS.get(id);
	}

	@Override
	public Identifier getFabricId() {
		return RELOAD_ID;
	}

	@Override
	public void reload(ResourceManager manager) {
		DRUGS.clear();
		Map<Identifier, Resource> found = manager.findResources(DIR, path -> path.getPath().endsWith(".json"));
		for (Map.Entry<Identifier, Resource> entry : found.entrySet()) {
			Identifier fileId = entry.getKey();
			String path = fileId.getPath();
			String name = path.substring((DIR + "/").length(), path.length() - ".json".length());
			Identifier drugId = new Identifier(fileId.getNamespace(), name);
			try (InputStream in = entry.getValue().getInputStream()) {
				JsonObject json = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
						.getAsJsonObject();
				String displayName = json.has("display_name")
						? json.get("display_name").getAsString() : "psyche.drug." + name;
				String description = json.has("description") ? json.get("description").getAsString() : "";
				int price = json.has("price") ? json.get("price").getAsInt() : 50;
				int duration = json.has("duration_ticks") ? json.get("duration_ticks").getAsInt() : 24000;
				float drift = json.has("mental_drift_per_day") ? json.get("mental_drift_per_day").getAsFloat() : 0.0f;
				List<SideEffect> effects = new ArrayList<>();
				if (json.has("side_effects")) {
					for (JsonElement element : json.getAsJsonArray("side_effects")) {
						JsonObject effect = element.getAsJsonObject();
						String kind = effect.has("type") ? effect.get("type").getAsString() : "status_effect";
						effects.add(new SideEffect(kind,
								effect.has("effect") ? effect.get("effect").getAsString() : "",
								effect.has("duration") ? effect.get("duration").getAsInt() : 200,
								effect.has("amplifier") ? effect.get("amplifier").getAsInt() : 0,
								effect.has("chance") ? effect.get("chance").getAsDouble() : 0.01,
								effect.has("text") ? effect.get("text").getAsString() : ""));
					}
				}
				DRUGS.put(drugId, new DrugInfo(displayName, description, Math.max(1, price),
						Math.max(200, duration), drift, effects));
			} catch (IOException | RuntimeException e) {
				Psyche.LOGGER.error("[Psyche] 药物价目解析失败：{}", drugId, e);
			}
		}
		Psyche.LOGGER.info("[Psyche] 已载入 {} 条药物价目", DRUGS.size());
	}
}
