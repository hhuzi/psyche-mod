package com.huazi.psyche.api;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Identifier;

/**
 * 一个生物身上的一个"进行中疾病"实例。
 *
 * severity 0~1 是病情严重程度：治疗手段把它压到 0 即痊愈，
 * 病情自身会随阶段推进而加重。stage 是阶段下标（对应 JSON 的 stages 数组）。
 */
public class ActiveDisease {
	private final Identifier id;
	private int stage;
	private long ticksInStage;
	private long ageTicks;
	private float severity = 0.35f;
	private boolean chronic;
	/**
	 * 是否已被确诊（通过检查/检测）。
	 * 未确诊的疾病不会显示在 HUD 与心境面板里，也不会出现在手机的药店里——
	 * 只能靠"精神检查"（心理访谈 / 脑电波 / 血液影像）翻出来。
	 */
	private boolean detected;

	public ActiveDisease(Identifier id, float severity) {
		this.id = id;
		this.severity = severity;
	}

	public Identifier getId() {
		return id;
	}

	public int getStage() {
		return stage;
	}

	public void setStage(int stage) {
		this.stage = Math.max(0, stage);
		this.ticksInStage = 0;
	}

	public long getTicksInStage() {
		return ticksInStage;
	}

	public void addTicksInStage(long ticks) {
		this.ticksInStage += ticks;
	}

	public long getAgeTicks() {
		return ageTicks;
	}

	public void addAgeTicks(long ticks) {
		this.ageTicks += ticks;
	}

	public float getSeverity() {
		return severity;
	}

	public void setSeverity(float severity) {
		this.severity = MentalState.clamp(severity, 0.0f, 1.0f);
	}

	public void addSeverity(float delta) {
		setSeverity(severity + delta);
	}

	public boolean isChronic() {
		return chronic;
	}

	public void setChronic(boolean chronic) {
		this.chronic = chronic;
	}

	public boolean isDetected() {
		return detected;
	}

	public void setDetected(boolean detected) {
		this.detected = detected;
	}

	/** 症状强度倍率：病情越重、阶段越晚，症状越明显 */
	public float intensity() {
		return severity * (1.0f + 0.35f * stage);
	}

	public NbtCompound toNbt() {
		NbtCompound nbt = new NbtCompound();
		nbt.putString("id", id.toString());
		nbt.putInt("stage", stage);
		nbt.putLong("ticksInStage", ticksInStage);
		nbt.putLong("ageTicks", ageTicks);
		nbt.putFloat("severity", severity);
		nbt.putBoolean("chronic", chronic);
		nbt.putBoolean("detected", detected);
		return nbt;
	}

	public static ActiveDisease fromNbt(NbtCompound nbt) {
		Identifier id = Identifier.tryParse(nbt.getString("id"));
		if (id == null) {
			return null;
		}
		ActiveDisease d = new ActiveDisease(id, nbt.getFloat("severity"));
		d.stage = nbt.getInt("stage");
		d.ticksInStage = nbt.getLong("ticksInStage");
		d.ageTicks = nbt.getLong("ageTicks");
		d.chronic = nbt.getBoolean("chronic");
		d.detected = nbt.getBoolean("detected");
		return d;
	}
}
