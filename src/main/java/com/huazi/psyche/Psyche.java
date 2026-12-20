package com.huazi.psyche;

import com.huazi.psyche.command.PsycheCommand;
import com.huazi.psyche.impl.BuiltinTypes;
import com.huazi.psyche.impl.DiseaseManager;
import com.huazi.psyche.impl.DiseaseEngine;
import com.huazi.psyche.impl.DrugManager;
import com.huazi.psyche.impl.MentalEvents;
import com.huazi.psyche.impl.MentalTickHandler;
import com.huazi.psyche.impl.PhoneService;
import com.huazi.psyche.impl.PsycheItems;
import com.huazi.psyche.impl.RegistryHolder;
import com.huazi.psyche.net.PhoneNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resource.ResourceType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Psyche implements ModInitializer {
	public static final String MOD_ID = "psyche";
	public static final Logger LOGGER = LoggerFactory.getLogger("Psyche");

	public static Identifier id(String path) {
		return new Identifier(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		PsycheConfig.load();

		// 内置症状 / 触发器 / 治疗类型
		BuiltinTypes.register();

		// 物品：手机 + 五种药
		PsycheItems.register();

		// 疾病注册表（数据包驱动）
		DiseaseManager diseaseManager = new DiseaseManager();
		RegistryHolder.set(diseaseManager);
		ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(diseaseManager);

		// 药物价目表（数据包驱动，方便调价 / 做活动）
		DrugManager drugManager = new DrugManager();
		ResourceManagerHelper.get(ResourceType.SERVER_DATA).registerReloadListener(drugManager);

		// 手机：首次进入发一部；客户端上报的检查 / 买药 / 充值动作
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				server.execute(() -> PhoneService.maybeGivePhone(handler.getPlayer())));
		ServerPlayNetworking.registerGlobalReceiver(PhoneNetworking.ACTION_CHANNEL,
				(server, player, handler, buf, sender) -> {
					String action = buf.readString();
					String arg = buf.readString();
					server.execute(() -> PhoneService.handleAction(player, action, arg));
				});

		// 每秒模拟
		ServerTickEvents.END_SERVER_TICK.register(new MentalTickHandler());

		// 玩家下线：清掉触发器累积计时，否则长期开服会按 UUID 越攒越多（内存泄漏）
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				DiseaseEngine.clearCounters(handler.getPlayer().getUuid()));

		// 事件刺激源
		// 这两个回调跑在伤害/死亡的调用链里，抛异常会顺着服务端 tick 线程冒上去，
		// 一崩就是整局游戏，所以必须在这里兜住，只记日志。
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			try {
				return MentalEvents.onDamage(entity, source, amount);
			} catch (RuntimeException e) {
				LOGGER.error("[Psyche] 受击事件处理异常：{}", entity.getName().getString(), e);
				return true;
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			try {
				MentalEvents.onDeath(entity, source);
			} catch (RuntimeException e) {
				LOGGER.error("[Psyche] 死亡事件处理异常：{}", entity.getName().getString(), e);
			}
		});
		UseItemCallback.EVENT.register((player, world, hand) -> {
			if (player instanceof ServerPlayerEntity serverPlayer) {
				try {
					MentalEvents.onItemUse(serverPlayer, player.getStackInHand(hand));
				} catch (RuntimeException e) {
					LOGGER.error("[Psyche] 使用物品事件处理异常：{}", serverPlayer.getName().getString(), e);
				}
			}
			return TypedActionResult.pass(player.getStackInHand(hand));
		});

		// 命令
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> PsycheCommand.register(dispatcher));

		LOGGER.info("[Psyche] 心境系统已加载：精神健康值 / 六维情绪 / 双大类疾病框架");
	}
}
