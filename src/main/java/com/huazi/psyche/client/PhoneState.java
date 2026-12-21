package com.huazi.psyche.client;

import java.util.ArrayList;
import java.util.List;

import com.huazi.psyche.net.PhoneNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;

/** 手机界面的客户端缓存。数据每次开手机、每次买/检查/充值后由服务端整份重发。 */
public final class PhoneState {
	public record DiseaseRow(String id, String name, String categoryKey, String description,
							 int stage, int maxStage, float severity) {
		public boolean organic() {
			return categoryKey != null && categoryKey.endsWith("psychiatric");
		}
	}

	public record ExamRow(String type, String nameKey, int cost, boolean hasTarget) {
	}

	public record DrugRow(String itemId, String nameKey, String description, int price, boolean unlocked) {
	}

	/** 正在服用的药：药名 / 剂数 / 剩余 tick / 满效 tick */
	public record ActiveDrugRow(String name, int dose, long remaining, long total) {
	}

	public static int balance;
	public static List<DiseaseRow> diseases = new ArrayList<>();
	public static List<ExamRow> exams = new ArrayList<>();
	public static List<DrugRow> drugs = new ArrayList<>();
	public static List<ActiveDrugRow> activeDrugs = new ArrayList<>();

	private PhoneState() {
	}

	public static void update(int newBalance, List<DiseaseRow> newDiseases, List<ExamRow> newExams,
							  List<DrugRow> newDrugs, List<ActiveDrugRow> newActiveDrugs) {
		balance = newBalance;
		diseases = newDiseases;
		exams = newExams;
		drugs = newDrugs;
		activeDrugs = newActiveDrugs;
	}

	public static void reset() {
		balance = 0;
		diseases = new ArrayList<>();
		exams = new ArrayList<>();
		drugs = new ArrayList<>();
		activeDrugs = new ArrayList<>();
	}

	public static void sendAction(String action, String arg) {
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(action);
		buf.writeString(arg == null ? "" : arg);
		ClientPlayNetworking.send(PhoneNetworking.ACTION_CHANNEL, buf);
	}
}
