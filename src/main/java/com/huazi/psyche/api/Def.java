package com.huazi.psyche.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.Identifier;

/**
 * 数据驱动的通用定义条目：症状 / 触发器 / 治疗手段都用它表示。
 *
 * 之所以把参数放成原始 JSON，是为了让第三方 Mod 注册自定义 type 时
 * 可以直接读取自己的字段，不需要本模组预先定义好强类型参数。
 */
public class Def {
	private final Identifier type;
	private final JsonObject params;

	public Def(Identifier type, JsonObject params) {
		this.type = type;
		this.params = params == null ? new JsonObject() : params;
	}

	public Identifier getType() {
		return type;
	}

	public JsonObject getParams() {
		return params;
	}

	public boolean has(String key) {
		return params.has(key);
	}

	public String str(String key, String fallback) {
		JsonElement e = params.get(key);
		return e == null || e.isJsonNull() ? fallback : e.getAsString();
	}

	public Identifier identifier(String key, Identifier fallback) {
		String s = str(key, null);
		if (s == null) {
			return fallback;
		}
		Identifier id = Identifier.tryParse(s);
		return id == null ? fallback : id;
	}

	public float f(String key, float fallback) {
		JsonElement e = params.get(key);
		return e == null || e.isJsonNull() ? fallback : e.getAsFloat();
	}

	public int i(String key, int fallback) {
		JsonElement e = params.get(key);
		return e == null || e.isJsonNull() ? fallback : e.getAsInt();
	}

	public long l(String key, long fallback) {
		JsonElement e = params.get(key);
		return e == null || e.isJsonNull() ? fallback : e.getAsLong();
	}

	public boolean b(String key, boolean fallback) {
		JsonElement e = params.get(key);
		return e == null || e.isJsonNull() ? fallback : e.getAsBoolean();
	}
}
