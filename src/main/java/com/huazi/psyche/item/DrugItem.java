package com.huazi.psyche.item;

import java.util.List;
import java.util.Set;

import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.MentalState;
import com.huazi.psyche.impl.DrugManager;
import com.huazi.psyche.impl.PhoneService;
import com.huazi.psyche.impl.StateAccess;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 药物。吃下去会写入"药效持续时间"（默认 1 个游戏日 = 24000 tick），
 * 这段时间里疾病 JSON 的 {@code psyche:item_use} 治疗手段每秒按整日剂量生效，
 * 副作用由 {@code DrugEffects} 按概率触发。
 *
 * 药效时长、副作用写在 data/psyche/psyche/drugs/*.json，代码里不写死。
 */
public class DrugItem extends Item {
	public DrugItem(Settings settings) {
		super(settings);
	}

	@Override
	public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
		ItemStack stack = user.getStackInHand(hand);
		if (!(user instanceof ServerPlayerEntity player)) {
			return TypedActionResult.pass(stack);
		}
		MentalState state = StateAccess.getOrCreate(player);
		if (state == null) {
			return TypedActionResult.pass(stack);
		}
		String drugId = Registries.ITEM.getId(this).toString();
		Set<Identifier> treated = PhoneService.diseasesTreatedBy(this);

		boolean effective = false;
		boolean undiagnosed = false;
		for (var disease : state.getDiseases().values()) {
			if (!treated.contains(disease.getId())) {
				continue;
			}
			if (disease.isDetected()) {
				effective = true;
			} else {
				undiagnosed = true;
			}
		}

		// 安眠药另有一条路：被入睡困难拽醒够次数，就算没有确诊也吃得下——
		// 药效期内的效果是"不会再被拽醒"，不需要对应疾病也能生效。
		boolean sleepRelief = "psyche:hypnotic".equals(Registries.ITEM.getId(this).toString())
				&& PsycheConfig.get().sleepBlockUnlockCount > 0
				&& state.getSleepBlockedCount() >= PsycheConfig.get().sleepBlockUnlockCount;
		if (sleepRelief) {
			effective = true;
		}

		if (effective) {
			DrugManager.DrugInfo info = DrugManager.info(Registries.ITEM.getId(this));
			long duration = info == null ? PsycheConfig.get().drugDurationTicks : info.durationTicks();
			// 药效还在的时候再吃一片 = 叠剂量（过量），不是白白刷新时间
			boolean alreadyActive = state.getDrugTicks(drugId) > 0;
			long now = player.age;
			long last = state.getDoseAt(drugId);
			// 20 秒内连吞 → "短时间内超量"，直接中毒
			boolean rapid = last >= 0 && now - last <= 400;
			int dose = state.bumpDrugDose(drugId);
			state.setDrugTicks(drugId, duration);
			state.markDoseAt(drugId, now);
			StateAccess.markDirty(player);
			long days = Math.max(1, Math.round(duration / 24000.0));
			String span = duration >= 24000 ? days + " 个游戏日" : Math.max(1, Math.round(duration / 1200.0)) + " 分钟";
			if (alreadyActive && dose >= 2) {
				player.sendMessage(Text.literal("药效还没过就又吞了一片——剂量叠到 " + dose + " 剂，副作用会明显加重。")
						.formatted(Formatting.RED), true);
			} else if (sleepRelief) {
				player.sendMessage(Text.literal("药已服下，药效持续约 " + span + "。这段时间躺下就不会再被拽起来了。")
						.formatted(Formatting.GREEN), true);
			} else {
				player.sendMessage(Text.literal("药已服下，药效持续约 " + span + "。").formatted(Formatting.GREEN), true);
			}
			// 短时间内超量：中毒（不是反胃，不晃镜头；中毒会掉血但不会直接把人毒死）
			if (rapid || dose >= 2) {
				int ticks = rapid ? 120 + 60 * (dose - 1) : 80;
				int amp = dose >= 3 ? 1 : 0;
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, ticks, amp, true, false, true));
				player.sendMessage(Text.literal(rapid
						? "胃里一阵翻搅，眼前发绿——短时间内吃太多了，中毒了。"
						: "两剂叠在一起，身体开始受不了了。").formatted(Formatting.DARK_GREEN), true);
			}
		} else if (undiagnosed) {
			player.sendMessage(Text.literal("有对得上的病症，但还没确诊——先去做检查，药先留着。").formatted(Formatting.YELLOW), true);
		} else {
			player.sendMessage(Text.literal("没有需要这种药的病，你把药片放回了口袋。").formatted(Formatting.GRAY), true);
		}

		// 没吃下去就别扣药片，省得玩家白花绿宝石
		if (effective && !player.getAbilities().creativeMode) {
			stack.decrement(1);
		}
		player.getItemCooldownManager().set(this, 20);
		return TypedActionResult.success(stack);
	}

	@Override
	public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
		String path = Registries.ITEM.getId(this).getPath();
		tooltip.add(Text.translatable("psyche.drug." + path + ".desc").formatted(Formatting.GRAY));

		if (!isShiftDown()) {
			tooltip.add(Text.translatable("psyche.tooltip.shift").formatted(Formatting.DARK_GRAY));
			return;
		}
		tooltip.add(Text.translatable("psyche.tooltip.usage",
				Text.translatable("psyche.drug." + path + ".usage")).formatted(Formatting.AQUA));
		tooltip.add(Text.translatable("psyche.tooltip.duration", durationText()).formatted(Formatting.GREEN));
		tooltip.add(Text.translatable("psyche.tooltip.side_effects",
				Text.translatable("psyche.drug." + path + ".side")).formatted(Formatting.RED));
		tooltip.add(Text.translatable("psyche.tooltip.overdose").formatted(Formatting.DARK_RED));
	}

	/**
	 * 药效时长文案：满一天就按"游戏日"说，短效药（安眠药之类）按分钟说，
	 * 免得 2400 tick 的安眠药被写成"1 个游戏日"。
	 */
	private Text durationText() {
		long ticks = PsycheConfig.get().drugDurationTicks;
		DrugManager.DrugInfo info = DrugManager.info(Registries.ITEM.getId(this));
		if (info != null && info.durationTicks() > 0) {
			ticks = info.durationTicks();
		}
		if (ticks >= 24000) {
			int days = Math.max(1, Math.round(ticks / 24000.0f));
			return Text.translatable("psyche.tooltip.duration_days", days);
		}
		int minutes = Math.max(1, Math.round(ticks / 1200.0f));
		return Text.translatable("psyche.tooltip.duration_minutes", minutes);
	}

	/**
	 * Shift 检测。材质/提示框只在客户端构建，
	 * 但仍加环境判断，避免专用服务器上加载客户端类。
	 */
	private static boolean isShiftDown() {
		if (FabricLoader.getInstance().getEnvironmentType() != net.fabricmc.api.EnvType.CLIENT) {
			return false;
		}
		return net.minecraft.client.gui.screen.Screen.hasShiftDown();
	}
}
