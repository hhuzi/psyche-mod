package com.huazi.psyche.impl;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.huazi.psyche.Psyche;
import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.ActiveDisease;
import com.huazi.psyche.api.Def;
import com.huazi.psyche.api.DiseaseDefinition;
import com.huazi.psyche.api.MentalState;
import com.huazi.psyche.net.PhoneNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/**
 * 手机业务：余额、检查确诊、买药、充值，以及"久病自动减价"。
 *
 * 所有数值都由服务端算，客户端只负责画。
 */
public final class PhoneService {
	/** 三种检查。心理疾病走 interview，器质性/精神病性走 eeg 或 imaging */
	public static final String[] EXAMS = {"interview", "eeg", "imaging"};

	private PhoneService() {
	}

	// ------------------------------------------------------------ 打开 / 数据

	public static void open(ServerPlayerEntity player) {
		MentalState state = ensureState(player);
		if (state == null) {
			return;
		}
		PhoneNetworking.sendData(player, buildData(state));
	}

	private static MentalState ensureState(ServerPlayerEntity player) {
		MentalState state = StateAccess.getOrCreate(player);
		if (state == null) {
			return null;
		}
		if (state.getEmeralds() < 0) {
			state.setEmeralds(PsycheConfig.get().startingEmeralds);
			StateAccess.markDirty(player);
		}
		return state;
	}

	/** 首次进入送一部手机，避免"没手机 → 永远查不出病 → 永远买不到药" */
	public static void maybeGivePhone(ServerPlayerEntity player) {
		if (!PsycheConfig.get().givePhoneOnJoin) {
			return;
		}
		MentalState state = ensureState(player);
		if (state == null || state.isPhoneGiven()) {
			return;
		}
		state.setPhoneGiven(true);
		StateAccess.markDirty(player);
		ItemStack phone = new ItemStack(PsycheItems.PHONE);
		if (!player.getInventory().insertStack(phone)) {
			player.dropItem(phone, false);
		}
		player.sendMessage(Text.literal("口袋里多了一部「心境手机」——右键打开，先做一次检查。")
				.formatted(Formatting.AQUA), false);
	}

	/** 手机界面所需的全部数据 */
	public record PhoneData(int balance, java.util.List<DiseaseRow> diseases, java.util.List<ExamRow> exams,
							java.util.List<DrugRow> drugs, java.util.List<ActiveDrugRow> activeDrugs) {
	}

	/** 状态页底部"正在服用"的一行：药名 / 叠了几剂 / 还剩多久 / 满效多久 */
	public record ActiveDrugRow(String name, int dose, long remaining, long total) {
	}

	public record DiseaseRow(String id, String name, String categoryKey, String description, int stage, int maxStage,
							 float severity) {
	}

	public record ExamRow(String type, String nameKey, int cost, boolean hasTarget) {
	}

	public record DrugRow(String itemId, String nameKey, String description, int price, boolean unlocked) {
	}

	private static PhoneData buildData(MentalState state) {
		java.util.List<DiseaseRow> diseases = new java.util.ArrayList<>();
		Set<String> pendingExams = new HashSet<>();
		for (ActiveDisease disease : state.getDiseases().values()) {
			DiseaseDefinition def = RegistryHolder.registry().get(disease.getId());
			if (!disease.isDetected()) {
				if (def != null) {
					pendingExams.add(def.getExam());
				}
				continue;
			}
			diseases.add(new DiseaseRow(disease.getId().toString(),
					def == null ? disease.getId().toString() : def.getDisplayName(),
					def == null ? "" : def.getCategory().getTranslationKey(),
					def == null ? "" : def.getDescription(),
					disease.getStage(), def == null ? 1 : def.getMaxStage() + 1,
					disease.getSeverity()));
		}

		java.util.List<ExamRow> exams = new java.util.ArrayList<>();
		for (String type : EXAMS) {
			exams.add(new ExamRow(type, "psyche.exam." + type, examCost(type), pendingExams.contains(type)));
		}

		java.util.List<DrugRow> drugs = new java.util.ArrayList<>();
		for (Map.Entry<Identifier, DrugManager.DrugInfo> entry : DrugManager.all().entrySet()) {
			Identifier drugId = entry.getKey();
			if (!Registries.ITEM.containsId(drugId)) {
				continue;
			}
			DrugManager.DrugInfo info = entry.getValue();
			boolean hypnotic = "psyche:hypnotic".equals(drugId.toString());
			boolean unlocked = canBuy(state, drugId);
			// 还没解锁时在说明里写清差几次，免得玩家对着"未确诊"发呆
			int need = com.huazi.psyche.PsycheConfig.get().sleepBlockUnlockCount;
			String description = info.description();
			if (hypnotic && !unlocked && need > 0) {
				description = description + "（被入睡困难拽醒 " + state.getSleepBlockedCount() + "/" + need + " 次后可买）";
			}
			drugs.add(new DrugRow(drugId.toString(), info.displayName(), description,
					priceFor(state, drugId), unlocked));
		}

		return new PhoneData(Math.max(0, state.getEmeralds()), diseases, exams, drugs, activeDrugs(state));
	}

	/** 正在生效的药，供状态页展示（单剂也要显示，不是只有过量才冒出来） */
	private static java.util.List<ActiveDrugRow> activeDrugs(MentalState state) {
		java.util.List<ActiveDrugRow> rows = new java.util.ArrayList<>();
		for (Map.Entry<String, Long> e : state.getDrugTicks().entrySet()) {
			String itemId = e.getKey();
			Identifier id = Identifier.tryParse(itemId);
			String name = id == null ? itemId : Registries.ITEM.get(id).getName().getString();
			DrugManager.DrugInfo info = id == null ? null : DrugManager.info(id);
			long total = info == null ? e.getValue() : Math.max(1L, info.durationTicks());
			rows.add(new ActiveDrugRow(name, state.getDrugDoses(itemId), e.getValue(), total));
		}
		return rows;
	}

	/** 检查费。v0.7.1 起默认免费（examFree），配置里仍可改回收费。 */
	public static int examCost(String type) {
		PsycheConfig cfg = PsycheConfig.get();
		if (cfg.examFree) {
			return 0;
		}
		switch (type) {
			case "eeg":
				return cfg.examEegCost;
			case "imaging":
				return cfg.examImagingCost;
			default:
				return cfg.examInterviewCost;
		}
	}

	// ------------------------------------------------------------ 价格 / 减价

	/**
	 * 药物价格 = 基础价 × 久病折扣。
	 * 同一种药对应的病拖得越久（≥3 / ≥6 / ≥10 游戏日），价格依次打 8 / 6.5 / 5 折，
	 * 免得长期治不好的人被药价卡死。
	 */
	public static int priceFor(MentalState state, Identifier drugId) {
		DrugManager.DrugInfo info = DrugManager.info(drugId);
		int base = info == null ? 50 : info.price();
		long maxAge = 0;
		for (Identifier diseaseId : diseasesTreatedBy(drugId)) {
			ActiveDisease active = state.getDiseases().get(diseaseId);
			if (active != null && active.isDetected()) {
				maxAge = Math.max(maxAge, active.getAgeTicks());
			}
		}
		double days = maxAge / 24000.0;
		double factor = days >= 10 ? 0.5 : days >= 6 ? 0.65 : days >= 3 ? 0.8 : 1.0;
		return Math.max(1, (int) Math.round(base * factor));
	}

	// ------------------------------------------------------------ 客户端动作

	public static void handleAction(ServerPlayerEntity player, String action, String arg) {
		MentalState state = ensureState(player);
		if (state == null) {
			return;
		}
		switch (action) {
			case "exam" -> doExam(player, state, arg);
			case "buy" -> doBuy(player, state, arg);
			case "topup" -> doTopup(player, state);
			case "sync" -> {
			}
			default -> Psyche.LOGGER.warn("[Psyche] 未知的手机动作：{}", action);
		}
		PhoneNetworking.sendData(player, buildData(state));
	}

	private static void doExam(ServerPlayerEntity player, MentalState state, String type) {
		String exam = type == null || type.isEmpty() ? "interview" : type;
		int cost = examCost(exam);
		if (state.getEmeralds() < cost) {
			player.sendMessage(Text.literal("余额不足，这次检查做不了。").formatted(Formatting.RED), true);
			return;
		}
		int found = 0;
		for (ActiveDisease disease : state.getDiseases().values()) {
			if (disease.isDetected()) {
				continue;
			}
			DiseaseDefinition def = RegistryHolder.registry().get(disease.getId());
			if (def != null && exam.equals(def.getExam())) {
				disease.setDetected(true);
				found++;
			}
		}
		state.setEmeralds(state.getEmeralds() - cost);
		StateAccess.markDirty(player);
		String fee = cost <= 0 ? "免费" : "花费 " + cost + "，余额 " + state.getEmeralds();
		if (found == 0) {
			player.sendMessage(Text.literal("检查结果：未见异常。（" + fee + "）")
					.formatted(Formatting.GRAY), false);
		} else {
			player.sendMessage(Text.literal("检查结果：发现 " + found + " 项异常，已写入病历。（" + fee + "）")
					.formatted(Formatting.YELLOW), false);
		}
		com.huazi.psyche.net.PsycheNetworking.sendState(player, state);
	}

	private static void doBuy(ServerPlayerEntity player, MentalState state, String itemId) {
		Identifier id = Identifier.tryParse(itemId == null ? "" : itemId);
		if (id == null || !Registries.ITEM.containsId(id)) {
			return;
		}
		Item item = Registries.ITEM.get(id);
		if (!canBuy(state, id)) {
			if ("psyche:hypnotic".equals(id.toString())) {
				int need = com.huazi.psyche.PsycheConfig.get().sleepBlockUnlockCount;
				player.sendMessage(Text.literal(need <= 0
						? "没有对应的确诊病例，开不出这种药。"
						: "先被入睡困难拽醒 " + need + " 次，或者确诊失眠，才开得出安眠药。")
						.formatted(Formatting.RED), true);
			} else {
				player.sendMessage(Text.literal("没有对应的确诊病例，开不出这种药。").formatted(Formatting.RED), true);
			}
			return;
		}
		int price = priceFor(state, id);
		if (state.getEmeralds() < price) {
			player.sendMessage(Text.literal("余额不足：需要 " + price + "，你只有 " + state.getEmeralds() + "。")
					.formatted(Formatting.RED), true);
			return;
		}
		state.setEmeralds(state.getEmeralds() - price);
		StateAccess.markDirty(player);
		ItemStack bought = new ItemStack(item);
		if (!player.getInventory().insertStack(bought)) {
			player.dropItem(bought, false);
		}
		player.sendMessage(Text.literal("买了 1 份药，花了 " + price + "，余额 " + state.getEmeralds() + "。")
				.formatted(Formatting.GREEN), false);
	}

	private static void doTopup(ServerPlayerEntity player, MentalState state) {
		int per = Math.max(1, PsycheConfig.get().emeraldToMoney);
		int count = 0;
		for (ItemStack stack : player.getInventory().main) {
			if (stack.isOf(Items.EMERALD)) {
				count += stack.getCount();
				stack.setCount(0);
			}
		}
		for (ItemStack stack : player.getInventory().offHand) {
			if (stack.isOf(Items.EMERALD)) {
				count += stack.getCount();
				stack.setCount(0);
			}
		}
		if (count == 0) {
			player.sendMessage(Text.literal("背包里没有绿宝石。").formatted(Formatting.GRAY), true);
			return;
		}
		state.setEmeralds(state.getEmeralds() + count * per);
		StateAccess.markDirty(player);
		player.sendMessage(Text.literal("充值 " + count + " 颗绿宝石 → 余额 " + state.getEmeralds() + "。")
				.formatted(Formatting.GREEN), false);
	}

	// ------------------------------------------------------------ 药 ↔ 病

	/** 扫描所有疾病定义：哪些病的治疗手段里有"使用这个物品" */
	public static Set<Identifier> diseasesTreatedBy(Identifier itemId) {
		Set<Identifier> result = new HashSet<>();
		for (DiseaseDefinition def : RegistryHolder.registry().all()) {
			for (Def treatment : def.getTreatments()) {
				if (!"psyche:item_use".equals(treatment.getType().toString())) {
					continue;
				}
				Identifier used = treatment.identifier("item", null);
				if (itemId.equals(used)) {
					result.add(def.getId());
					break;
				}
			}
		}
		return result;
	}

	public static Set<Identifier> diseasesTreatedBy(Item item) {
		return diseasesTreatedBy(Registries.ITEM.getId(item));
	}

	private static boolean hasDetectedDiseaseTreatedBy(MentalState state, Identifier itemId) {
		for (Identifier diseaseId : diseasesTreatedBy(itemId)) {
			ActiveDisease active = state.getDiseases().get(diseaseId);
			if (active != null && active.isDetected()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 某瓶药现在能不能买：确诊了对应疾病，或者——只有安眠药适用——
	 * 已经被「入睡困难」拽醒够配置的次数（默认 3 次）。
	 */
	private static boolean canBuy(MentalState state, Identifier itemId) {
		if (hasDetectedDiseaseTreatedBy(state, itemId)) {
			return true;
		}
		if (!"psyche:hypnotic".equals(itemId.toString())) {
			return false;
		}
		int need = com.huazi.psyche.PsycheConfig.get().sleepBlockUnlockCount;
		return need > 0 && state.getSleepBlockedCount() >= need;
	}

	/** 给药店界面用：某个病用哪几种药（未来的"处方建议"可以接这里） */
	public static Map<Identifier, Integer> priceList(MentalState state) {
		Map<Identifier, Integer> prices = new LinkedHashMap<>();
		for (Identifier id : DrugManager.all().keySet()) {
			prices.put(id, priceFor(state, id));
		}
		return prices;
	}
}
