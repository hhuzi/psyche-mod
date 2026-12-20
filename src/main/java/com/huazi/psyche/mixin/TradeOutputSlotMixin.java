package com.huazi.psyche.mixin;

import com.huazi.psyche.impl.BondTracker;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.TradeOutputSlot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.village.Merchant;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在"玩家真正取走交易产物"的瞬间记账一次交易。
 *
 * 挂在 TradeOutputSlot#onTakeItem 上，而不是"打开界面"上，
 * 所以反复开关交易界面不会虚增交易次数。
 */
@Mixin(TradeOutputSlot.class)
public class TradeOutputSlotMixin {
	@Shadow
	@Final
	private Merchant merchant;

	@Inject(method = "onTakeItem", at = @At("HEAD"))
	private void psyche$countTrade(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
		if (player instanceof ServerPlayerEntity serverPlayer && merchant instanceof VillagerEntity villager) {
			BondTracker.recordTrade(serverPlayer, villager);
		}
	}
}
