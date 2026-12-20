package com.huazi.psyche.api;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.Identifier;

/**
 * 单个生物的精神状态。玩家和所有 LivingEntity 共用同一套数据结构。
 *
 * 字段说明：
 * <ul>
 *   <li>mentalHealth 精神健康值 0~100，基线 {@link #BASELINE}</li>
 *   <li>emotions 六维情绪瞬时强度</li>
 *   <li>diseases 已患疾病</li>
 *   <li>flags 由事件驱动的数值标记（如近期受到伤害次数、附近死亡次数），随时间衰减，
 *       供数据包里的触发器读取</li>
 * </ul>
 */
public class MentalState {
	public static final float MAX = 100.0f;
	public static final float BASELINE = 70.0f;

	private final UUID owner;
	private float mentalHealth = BASELINE;
	private final EnumMap<Emotion, Float> emotions = new EnumMap<>(Emotion.class);
	private final Map<Identifier, ActiveDisease> diseases = new LinkedHashMap<>();
	private final Map<String, Double> flags = new LinkedHashMap<>();
	/**
	 * 不衰减的关系计数。键格式：
	 * <ul>
	 *   <li>{@code trade:<村民UUID>} 与该村民完成的交易次数</li>
	 *   <li>{@code player:<玩家UUID>} 与该玩家共处的时间（秒）</li>
	 * </ul>
	 * 用于"只对有关系的人死亡产生情绪反应"，以及将来做亲密度系统。
	 */
	private final Map<String, Double> bonds = new LinkedHashMap<>();
	/**
	 * 累计死亡次数。不衰减、随存档保存。
	 * 反复死亡/重生是"器质性精神障碍"的主要诱因，所以单独记一个计数器，
	 * 而不是塞进会衰减的 flags。
	 */
	private int deathCount;
	/**
	 * 被「入睡困难」从床上拽下来的累计次数。不衰减、随存档保存。
	 * 攒够配置里的阈值，手机就认为这人确实睡不着——安眠药不用确诊也能买。
	 */
	private int sleepBlockedCount;
	/** 手机里的绿宝石余额；-1 表示"还没初始化"，由手机服务按配置发放初始资金 */
	private int emeralds = -1;
	/** 是否已经发过手机（首次进入时送一部） */
	private boolean phoneGiven;
	/** 药效剩余时间（tick）。键是物品 id，例如 "psyche:antidepressant" */
	private final Map<String, Long> drugTicks = new HashMap<>();
	/** 药效期内叠加的剂数（过量判定用）。键同上，药效过期时一起清掉 */
	private final Map<String, Integer> drugDoses = new HashMap<>();
	/** 上一次服用这种药时的生物 age（tick），用来判断"短时间内连续吞服" */
	private final Map<String, Long> drugDoseAt = new HashMap<>();
	/**
	 * 创伤源记忆：曾经让这名玩家受过伤的来源 → 次数。
	 * 键格式：{@code entity:<实体类型 id>}（僵尸、玩家、苦力怕…）或
	 * {@code damage:<伤害名>}（fall / drown / lava…）。
	 * 用于 PTSD 的"再遇到同样的东西就炸"判定。
	 */
	private final Map<String, Integer> wounds = new LinkedHashMap<>();
	private long ageTicks;

	public MentalState(UUID owner) {
		this.owner = owner;
	}

	public UUID getOwner() {
		return owner;
	}

	public float getMentalHealth() {
		return mentalHealth;
	}

	/** 直接设定，不触发事件、不做边界外副作用 */
	public void setMentalHealth(float value) {
		this.mentalHealth = clamp(value, 0.0f, MAX);
	}

	public float getEmotion(Emotion emotion) {
		return emotions.getOrDefault(emotion, 0.0f);
	}

	public Map<Emotion, Float> getEmotions() {
		return emotions;
	}

	public void setEmotion(Emotion emotion, float value) {
		emotions.put(emotion, clamp(value, 0.0f, MAX));
	}

	public void addEmotion(Emotion emotion, float amount) {
		setEmotion(emotion, getEmotion(emotion) + amount);
	}

	/** 情绪自然衰减，factor 为每秒衰减比例 */
	public void decayEmotions(float factor) {
		for (Emotion e : Emotion.values()) {
			float v = getEmotion(e) * (1.0f - factor);
			if (v < 0.5f) {
				emotions.remove(e);
			} else {
				emotions.put(e, v);
			}
		}
	}

	/** 情绪净值 -1~1，用于换算精神健康漂移 */
	public float emotionBalance() {
		float sum = 0.0f;
		float weight = 0.0f;
		for (Emotion e : Emotion.values()) {
			float v = getEmotion(e);
			sum += v * e.getValence();
			weight += v;
		}
		if (weight < 1.0f) {
			return 0.0f;
		}
		return clamp(sum / weight, -1.0f, 1.0f);
	}

	public Map<Identifier, ActiveDisease> getDiseases() {
		return diseases;
	}

	public ActiveDisease getDisease(Identifier id) {
		return diseases.get(id);
	}

	public boolean hasDisease(Identifier id) {
		return diseases.containsKey(id);
	}

	public void putDisease(ActiveDisease disease) {
		diseases.put(disease.getId(), disease);
	}

	public ActiveDisease removeDisease(Identifier id) {
		return diseases.remove(id);
	}

	public Map<String, Double> getFlags() {
		return flags;
	}

	public double getFlag(String key) {
		return flags.getOrDefault(key, 0.0);
	}

	public void addFlag(String key, double amount) {
		flags.merge(key, amount, Double::sum);
	}

	public double takeFlag(String key) {
		Double v = flags.remove(key);
		return v == null ? 0.0 : v;
	}

	public void decayFlags(double factor) {
		flags.entrySet().removeIf(e -> {
			double v = e.getValue() * (1.0 - factor);
			if (Math.abs(v) < 0.01) {
				return true;
			}
			e.setValue(v);
			return false;
		});
	}

	// ---------------------------------------------------------------- 关系

	public Map<String, Double> getBonds() {
		return bonds;
	}

	public double getBond(String key) {
		return bonds.getOrDefault(key, 0.0);
	}

	public void addBond(String key, double amount) {
		bonds.merge(key, amount, Double::sum);
	}

	public void setBond(String key, double value) {
		bonds.put(key, value);
	}

	/** 返回某个前缀下数值最大的键（例如 trade: 里交易最多的那个村民） */
	public String topBond(String prefix) {
		String best = null;
		double bestValue = 0.0;
		for (Map.Entry<String, Double> e : bonds.entrySet()) {
			if (e.getKey().startsWith(prefix) && e.getValue() > bestValue) {
				bestValue = e.getValue();
				best = e.getKey();
			}
		}
		return best;
	}

	// ---------------------------------------------------------------- 死亡计数

	public int getDeathCount() {
		return deathCount;
	}

	public void addDeath() {
		deathCount++;
	}

	public void setDeathCount(int value) {
		deathCount = Math.max(0, value);
	}

	// ---------------------------------------------------------------- 入睡困难计数

	public int getSleepBlockedCount() {
		return sleepBlockedCount;
	}

	public void addSleepBlocked() {
		sleepBlockedCount++;
	}

	public void setSleepBlockedCount(int value) {
		sleepBlockedCount = Math.max(0, value);
	}

	// ---------------------------------------------------------------- 手机 / 钱包

	public int getEmeralds() {
		return emeralds;
	}

	public void setEmeralds(int value) {
		emeralds = Math.max(0, value);
	}

	public boolean isPhoneGiven() {
		return phoneGiven;
	}	public void setPhoneGiven(boolean given) {
		phoneGiven = given;
	}

	// ---------------------------------------------------------------- 药效持续时间

	/** 某种药还剩多少 tick 的药效（0 = 没在吃） */
	public long getDrugTicks(String itemId) {
		return drugTicks.getOrDefault(itemId, 0L);
	}

	/** 吃药：把剩余时间拉到至少 ticks（已经吃着就续上，不叠加成两倍） */
	public void setDrugTicks(String itemId, long ticks) {
		if (ticks <= 0) {
			drugTicks.remove(itemId);
		} else {
			drugTicks.put(itemId, ticks);
		}
	}

	/** 每秒扣一次药效，返回是否还有药在生效 */
	public boolean tickDrugs(long elapsedTicks) {
		boolean any = false;
		var iterator = drugTicks.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			long left = entry.getValue() - elapsedTicks;
			if (left <= 0) {
				iterator.remove();
				drugDoses.remove(entry.getKey());
			} else {
				entry.setValue(left);
				any = true;
			}
		}
		return any;
	}

	/**
	 * 当前这种药"叠了几剂"。药效期内再吃一片就 +1（最多 4 剂），
	 * 药效过期时自动清零——副作用概率按这个倍数放大，这就是"过量"。
	 */
	public int getDrugDoses(String itemId) {
		return drugDoses.getOrDefault(itemId, 0);
	}

	public int bumpDrugDose(String itemId) {
		int dose = Math.min(4, getDrugDoses(itemId) + 1);
		drugDoses.put(itemId, dose);
		return dose;
	}

	/** 上次吞这种药时的 age（tick）；-1 表示没记录 */
	public long getDoseAt(String itemId) {
		return drugDoseAt.getOrDefault(itemId, -1L);
	}

	public void markDoseAt(String itemId, long ageTicks) {
		drugDoseAt.put(itemId, ageTicks);
	}

	public Map<String, Long> getDrugTicks() {
		return drugTicks;
	}

	// ---------------------------------------------------------------- 创伤源

	/** 记一次"这种东西伤过我"。同一种来源反复受伤会累加，上限 99 防止溢出式阈值。 */
	public void recordWound(String key) {
		if (key == null || key.isEmpty()) {
			return;
		}
		int count = wounds.getOrDefault(key, 0) + 1;
		wounds.put(key, Math.min(99, count));
	}

	public int getWound(String key) {
		return wounds.getOrDefault(key, 0);
	}

	public Map<String, Integer> getWounds() {
		return wounds;
	}

	/** 是否"这种东西伤过我"，且伤过至少 minCount 次 */
	public boolean hasWound(String key, int minCount) {
		return getWound(key) >= Math.max(1, minCount);
	}


	/**
	 * 该生物是否处于"需要持续跟踪"的状态，用于避免为路人生物白存数据。
	 *
	 * 注意：这里必须把"玩家身上的资产"也算进去。早先只判断疾病和心境，
	 * 结果一个心境正好停在基线 70 附近、兜里却躺着几百绿宝石的玩家，
	 * 下线超过 5 分钟就会被 prune 删掉状态——绿宝石重新按初始值发放，等于白送钱。
	 * 死亡次数同理，被清掉会让"反复死亡"触发的器质性疾病白算。
	 */
	public boolean isInteresting() {
		return !diseases.isEmpty()
				|| Math.abs(mentalHealth - BASELINE) > 0.5f
				|| emeralds >= 0
				|| phoneGiven
				|| deathCount > 0
				|| !bonds.isEmpty();
	}

	public void tickAge() {
		ageTicks++;
	}

	public long getAgeTicks() {
		return ageTicks;
	}

	public NbtCompound toNbt() {
		NbtCompound nbt = new NbtCompound();
		nbt.putUuid("owner", owner);
		nbt.putFloat("mentalHealth", mentalHealth);
		nbt.putLong("ageTicks", ageTicks);
		nbt.putInt("deathCount", deathCount);
		nbt.putInt("sleepBlockedCount", sleepBlockedCount);
		nbt.putInt("emeralds", emeralds);
		nbt.putBoolean("phoneGiven", phoneGiven);

		NbtCompound emo = new NbtCompound();
		for (Map.Entry<Emotion, Float> e : emotions.entrySet()) {
			emo.putFloat(e.getKey().getKey(), e.getValue());
		}
		nbt.put("emotions", emo);

		NbtList list = new NbtList();
		for (ActiveDisease d : diseases.values()) {
			list.add(d.toNbt());
		}
		nbt.put("diseases", list);

		NbtCompound flagNbt = new NbtCompound();
		for (Map.Entry<String, Double> e : flags.entrySet()) {
			flagNbt.putDouble(e.getKey(), e.getValue());
		}
		nbt.put("flags", flagNbt);

		NbtCompound bondNbt = new NbtCompound();
		for (Map.Entry<String, Double> e : bonds.entrySet()) {
			bondNbt.putDouble(e.getKey(), e.getValue());
		}
		nbt.put("bonds", bondNbt);

		NbtCompound drugNbt = new NbtCompound();
		for (Map.Entry<String, Long> e : drugTicks.entrySet()) {
			drugNbt.putLong(e.getKey(), e.getValue());
		}
		nbt.put("drugTicks", drugNbt);

		NbtCompound doseNbt = new NbtCompound();
		for (Map.Entry<String, Integer> e : drugDoses.entrySet()) {
			doseNbt.putInt(e.getKey(), e.getValue());
		}
		nbt.put("drugDoses", doseNbt);

		NbtCompound woundNbt = new NbtCompound();
		for (Map.Entry<String, Integer> e : wounds.entrySet()) {
			woundNbt.putInt(e.getKey(), e.getValue());
		}
		nbt.put("wounds", woundNbt);
		return nbt;
	}

	public static MentalState fromNbt(NbtCompound nbt) {
		UUID owner = nbt.containsUuid("owner") ? nbt.getUuid("owner") : UUID.randomUUID();
		MentalState state = new MentalState(owner);
		state.mentalHealth = clamp(nbt.getFloat("mentalHealth"), 0.0f, MAX);
		state.ageTicks = nbt.getLong("ageTicks");
		state.deathCount = nbt.contains("deathCount") ? nbt.getInt("deathCount") : 0;
		state.sleepBlockedCount = nbt.contains("sleepBlockedCount") ? nbt.getInt("sleepBlockedCount") : 0;
		state.emeralds = nbt.contains("emeralds") ? nbt.getInt("emeralds") : -1;
		state.phoneGiven = nbt.getBoolean("phoneGiven");

		NbtCompound emo = nbt.getCompound("emotions");
		for (String key : emo.getKeys()) {
			Emotion e = Emotion.byKey(key);
			if (e != null) {
				state.emotions.put(e, emo.getFloat(key));
			}
		}

		NbtList list = nbt.getList("diseases", NbtElement.COMPOUND_TYPE);
		for (int i = 0; i < list.size(); i++) {
			ActiveDisease d = ActiveDisease.fromNbt(list.getCompound(i));
			if (d != null) {
				state.diseases.put(d.getId(), d);
			}
		}

		NbtCompound flagNbt = nbt.getCompound("flags");
		for (String key : flagNbt.getKeys()) {
			state.flags.put(key, flagNbt.getDouble(key));
		}

		NbtCompound bondNbt = nbt.getCompound("bonds");
		for (String key : bondNbt.getKeys()) {
			state.bonds.put(key, bondNbt.getDouble(key));
		}

		NbtCompound drugNbt = nbt.getCompound("drugTicks");
		for (String key : drugNbt.getKeys()) {
			state.drugTicks.put(key, drugNbt.getLong(key));
		}

		NbtCompound woundNbt = nbt.getCompound("wounds");
		for (String key : woundNbt.getKeys()) {
			state.wounds.put(key, woundNbt.getInt(key));
		}

		NbtCompound doseNbt = nbt.getCompound("drugDoses");
		for (String key : doseNbt.getKeys()) {
			state.drugDoses.put(key, doseNbt.getInt(key));
		}
		return state;
	}

	public static float clamp(float value, float min, float max) {
		return value < min ? min : Math.min(value, max);
	}

	public static double clamp(double value, double min, double max) {
		return value < min ? min : Math.min(value, max);
	}
}
