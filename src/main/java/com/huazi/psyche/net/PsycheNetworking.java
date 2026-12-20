package com.huazi.psyche.net;

import com.huazi.psyche.api.ActiveDisease;
import com.huazi.psyche.api.Def;
import com.huazi.psyche.api.DiseaseDefinition;
import com.huazi.psyche.api.Emotion;
import com.huazi.psyche.api.MentalState;
import com.huazi.psyche.impl.RegistryHolder;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * 精神健康值的服务端 → 客户端同步。
 *
 * 每秒一次，除了 HUD 需要的数值，还把疾病的显示名、大类、描述、治疗方式一起带上，
 * 这样客户端不用持有疾病注册表也能把"状态栏里的疾病"点开看详情。
 */
public final class PsycheNetworking {
	public static final Identifier STATE_CHANNEL = new Identifier("psyche", "state");

	private PsycheNetworking() {
	}

	public static void sendState(ServerPlayerEntity player, MentalState state) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeFloat(state.getMentalHealth());

		Emotion topEmotion = null;
		float topValue = 0.0f;
		for (Emotion emotion : Emotion.values()) {
			float v = state.getEmotion(emotion);
			if (v > topValue) {
				topValue = v;
				topEmotion = emotion;
			}
		}
		buf.writeString(topEmotion == null ? "" : topEmotion.getKey());
		buf.writeFloat(topValue);

		// 六维情绪全量（做面板用）
		for (Emotion emotion : Emotion.values()) {
			buf.writeFloat(state.getEmotion(emotion));
		}

		// 累计死亡次数（面板上显示"器质性风险"的依据）
		buf.writeInt(state.getDeathCount());

		// 只下发"已确诊"的疾病；未确诊的只给一个数量，内容绝不外泄
		int undetected = 0;
		java.util.List<ActiveDisease> visible = new java.util.ArrayList<>();
		for (ActiveDisease disease : state.getDiseases().values()) {
			if (disease.isDetected()) {
				visible.add(disease);
			} else {
				undetected++;
			}
		}
		buf.writeInt(undetected);

		buf.writeInt(visible.size());
		for (ActiveDisease disease : visible) {
			DiseaseDefinition def = RegistryHolder.registry().get(disease.getId());
			buf.writeString(disease.getId().toString());
			buf.writeString(def == null ? disease.getId().toString() : def.getDisplayName());
			buf.writeString(def == null ? "" : def.getCategory().getTranslationKey());
			buf.writeString(def == null ? "" : def.getDescription());
			buf.writeInt(disease.getStage());
			buf.writeInt(def == null ? 1 : def.getMaxStage() + 1);
			buf.writeFloat(disease.getSeverity());
			buf.writeString(def == null ? "" : treatmentPaths(def));
		}

		// 正在服用的药：药名、叠了几剂、还剩多久、总量（面板底部"正在服用"一栏）
		java.util.Map<String, Long> active = new java.util.HashMap<>(state.getDrugTicks());
		buf.writeInt(active.size());
		for (java.util.Map.Entry<String, Long> e : active.entrySet()) {
			String id = e.getKey();
			buf.writeString(id);
			Identifier ident = Identifier.tryParse(id);
			buf.writeString(ident == null ? id : Registries.ITEM.get(ident).getName().getString());
			buf.writeInt(state.getDrugDoses(id));
			buf.writeLong(e.getValue());
			com.huazi.psyche.impl.DrugManager.DrugInfo info = ident == null ? null : com.huazi.psyche.impl.DrugManager.info(ident);
			buf.writeLong(info == null ? e.getValue() : Math.max(1L, info.durationTicks()));
		}
		ServerPlayNetworking.send(player, STATE_CHANNEL, buf);
	}

	private static String treatmentPaths(DiseaseDefinition def) {
		StringBuilder sb = new StringBuilder();
		for (Def treatment : def.getTreatments()) {
			if (sb.length() > 0) {
				sb.append(',');
			}
			sb.append(treatment.getType().getPath());
		}
		return sb.toString();
	}
}
