package com.huazi.psyche.net;

import com.huazi.psyche.impl.PhoneService;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/** 手机界面的两条通道：服务端下发整份数据，客户端上报动作 */
public final class PhoneNetworking {
	public static final Identifier DATA_CHANNEL = new Identifier("psyche", "phone_data");
	public static final Identifier ACTION_CHANNEL = new Identifier("psyche", "phone_action");

	private PhoneNetworking() {
	}

	public static void sendData(ServerPlayerEntity player, PhoneService.PhoneData data) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeInt(data.balance());

		buf.writeInt(data.diseases().size());
		for (PhoneService.DiseaseRow row : data.diseases()) {
			buf.writeString(row.id());
			buf.writeString(row.name());
			buf.writeString(row.categoryKey());
			buf.writeString(row.description());
			buf.writeInt(row.stage());
			buf.writeInt(row.maxStage());
			buf.writeFloat(row.severity());
		}

		buf.writeInt(data.exams().size());
		for (PhoneService.ExamRow row : data.exams()) {
			buf.writeString(row.type());
			buf.writeString(row.nameKey());
			buf.writeInt(row.cost());
			buf.writeBoolean(row.hasTarget());
		}

		buf.writeInt(data.drugs().size());
		for (PhoneService.DrugRow row : data.drugs()) {
			buf.writeString(row.itemId());
			buf.writeString(row.nameKey());
			buf.writeString(row.description());
			buf.writeInt(row.price());
			buf.writeBoolean(row.unlocked());
		}

		// 正在服用的药：药名、剂数、剩余、满效（状态页底部"正在服用"）
		buf.writeInt(data.activeDrugs().size());
		for (PhoneService.ActiveDrugRow row : data.activeDrugs()) {
			buf.writeString(row.name());
			buf.writeInt(row.dose());
			buf.writeLong(row.remaining());
			buf.writeLong(row.total());
		}

		ServerPlayNetworking.send(player, DATA_CHANNEL, buf);
	}
}
