package com.huazi.psyche.item;

import com.huazi.psyche.impl.PhoneService;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/**
 * 心境手机：右键打开"精神状态 / 检查 / 购药"界面。
 *
 * 界面数据（余额、已确诊疾病、检查项目、药价）全部由服务端现算现发，
 * 客户端不持有任何权威数据——改价、打折、余额都只在服务端生效。
 */
public class PsychePhoneItem extends Item {
	public PsychePhoneItem(Settings settings) {
		super(settings);
	}

	@Override
	public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
		ItemStack stack = user.getStackInHand(hand);
		if (user instanceof ServerPlayerEntity player) {
			PhoneService.open(player);
		}
		return TypedActionResult.success(stack);
	}
}
