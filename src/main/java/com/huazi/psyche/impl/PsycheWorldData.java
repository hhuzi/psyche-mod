package com.huazi.psyche.impl;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.huazi.psyche.api.MentalState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.world.PersistentState;

/**
 * 世界级的持久化存储：所有生物的精神状态都放在这里，随存档保存。
 *
 * 不用 Capability / Attachment 的原因：本模组要覆盖"所有生物"，
 * 而非只有玩家，用世界存档统一存一份最省事，也不会因为实体卸载丢数据。
 */
public class PsycheWorldData extends PersistentState {
	public static final String ID = "psyche_states";

	private final Map<UUID, MentalState> states = new HashMap<>();

	public MentalState getExisting(UUID id) {
		return states.get(id);
	}

	public MentalState getOrCreate(UUID id) {
		return states.computeIfAbsent(id, MentalState::new);
	}

	public Collection<MentalState> all() {
		return states.values();
	}

	public Collection<UUID> owners() {
		return states.keySet();
	}

	public void remove(UUID id) {
		if (states.remove(id) != null) {
			markDirty();
		}
	}

	/** 清理无意义的状态，避免长期游玩后存档膨胀 */
	public int prune(java.util.Set<UUID> keep) {
		int before = states.size();
		states.entrySet().removeIf(e -> !keep.contains(e.getKey()) && !e.getValue().isInteresting());
		int removed = before - states.size();
		if (removed > 0) {
			markDirty();
		}
		return removed;
	}

	@Override
	public NbtCompound writeNbt(NbtCompound nbt) {
		NbtList list = new NbtList();
		for (MentalState state : states.values()) {
			list.add(state.toNbt());
		}
		nbt.put("states", list);
		return nbt;
	}

	public static PsycheWorldData fromNbt(NbtCompound nbt) {
		PsycheWorldData data = new PsycheWorldData();
		NbtList list = nbt.getList("states", NbtElement.COMPOUND_TYPE);
		for (int i = 0; i < list.size(); i++) {
			MentalState state = MentalState.fromNbt(list.getCompound(i));
			data.states.put(state.getOwner(), state);
		}
		return data;
	}
}
