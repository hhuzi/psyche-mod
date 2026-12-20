package com.huazi.psyche.impl;

import com.huazi.psyche.Psyche;
import com.huazi.psyche.item.DrugItem;
import com.huazi.psyche.item.PsychePhoneItem;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/**
 * 本模组的物品：一部手机 + 五种药。
 *
 * 贴图是占位符（纯色药片），路径在 assets/psyche/textures/item/*.png，
 * 直接用同名文件覆盖即可换成自己的美术资源，不用改代码。
 */
public final class PsycheItems {
	public static final Item PHONE = new PsychePhoneItem(new Item.Settings().maxCount(1));

	public static final Item ANTIDEPRESSANT = new DrugItem(new Item.Settings().maxCount(16));
	public static final Item ANTIPSYCHOTIC = new DrugItem(new Item.Settings().maxCount(16));
	public static final Item MOOD_STABILIZER = new DrugItem(new Item.Settings().maxCount(16));
	public static final Item ANTICONVULSANT = new DrugItem(new Item.Settings().maxCount(16));
	public static final Item SEDATIVE = new DrugItem(new Item.Settings().maxCount(16));
	public static final Item HYPNOTIC = new DrugItem(new Item.Settings().maxCount(16));

	private PsycheItems() {
	}

	public static void register() {
		register("phone", PHONE);
		register("antidepressant", ANTIDEPRESSANT);
		register("antipsychotic", ANTIPSYCHOTIC);
		register("mood_stabilizer", MOOD_STABILIZER);
		register("anticonvulsant", ANTICONVULSANT);
		register("sedative", SEDATIVE);
		register("hypnotic", HYPNOTIC);

		ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(PHONE));
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.FOOD_AND_DRINK).register(entries -> {
			entries.add(ANTIDEPRESSANT);
			entries.add(ANTIPSYCHOTIC);
			entries.add(MOOD_STABILIZER);
			entries.add(ANTICONVULSANT);
			entries.add(SEDATIVE);
			entries.add(HYPNOTIC);
		});
	}

	private static void register(String path, Item item) {
		Registry.register(Registries.ITEM, Psyche.id(path), item);
	}
}
