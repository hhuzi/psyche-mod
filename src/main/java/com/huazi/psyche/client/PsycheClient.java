package com.huazi.psyche.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.huazi.psyche.Psyche;
import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.Emotion;
import com.huazi.psyche.net.PhoneNetworking;
import com.huazi.psyche.net.PsycheNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class PsycheClient implements ClientModInitializer {
	private static KeyBinding toggleHud;
	private static KeyBinding openPanel;
	private static boolean hudVisible = true;

	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(PsycheNetworking.STATE_CHANNEL, (client, handler, buf, sender) -> {
			float mentalHealth = buf.readFloat();
			String emotion = buf.readString();
			float emotionValue = buf.readFloat();

			Map<Emotion, Float> emotionValues = new EnumMap<>(Emotion.class);
			for (Emotion e : Emotion.values()) {
				emotionValues.put(e, buf.readFloat());
			}

			int deathCount = buf.readInt();
			int undetected = buf.readInt();
			int count = buf.readInt();			List<ClientState.DiseaseView> diseases = new ArrayList<>(count);
			for (int i = 0; i < count; i++) {
				String id = buf.readString();
				String name = buf.readString();
				String categoryKey = buf.readString();
				String description = buf.readString();
				int stage = buf.readInt();
				int maxStage = buf.readInt();
				float severity = buf.readFloat();
				String treatments = buf.readString();
				diseases.add(new ClientState.DiseaseView(id, name, categoryKey, description,
						stage, maxStage, severity, treatments));
			}
			int drugCount = buf.readInt();
			List<ClientState.DrugView> drugs = new ArrayList<>(drugCount);
			for (int i = 0; i < drugCount; i++) {
				buf.readString(); // 物品 id，客户端目前只用来显示名字
				String drugName = buf.readString();
				int dose = buf.readInt();
				long remaining = buf.readLong();
				long total = buf.readLong();
				drugs.add(new ClientState.DrugView(drugName, dose, remaining, total));
			}
			client.execute(() -> ClientState.update(mentalHealth, deathCount, undetected, emotion, emotionValue,
					emotionValues, diseases, drugs));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ClientState.reset();
			PhoneState.reset();
		});

		// 手机数据：整份覆盖后开界面（若手上没别的界面）
		ClientPlayNetworking.registerGlobalReceiver(PhoneNetworking.DATA_CHANNEL,
				(client, handler, buf, sender) -> {
					int balance = buf.readInt();
					int diseaseCount = buf.readInt();
					List<PhoneState.DiseaseRow> diseases = new ArrayList<>(diseaseCount);
					for (int i = 0; i < diseaseCount; i++) {
						diseases.add(new PhoneState.DiseaseRow(buf.readString(), buf.readString(), buf.readString(),
								buf.readString(), buf.readInt(), buf.readInt(), buf.readFloat()));
					}
					int examCount = buf.readInt();
					List<PhoneState.ExamRow> exams = new ArrayList<>(examCount);
					for (int i = 0; i < examCount; i++) {
						exams.add(new PhoneState.ExamRow(buf.readString(), buf.readString(), buf.readInt(),
								buf.readBoolean()));
					}
					int drugCount = buf.readInt();
					List<PhoneState.DrugRow> drugs = new ArrayList<>(drugCount);
					for (int i = 0; i < drugCount; i++) {
						drugs.add(new PhoneState.DrugRow(buf.readString(), buf.readString(), buf.readString(),
								buf.readInt(), buf.readBoolean()));
					}
					int activeCount = buf.readInt();
					List<PhoneState.ActiveDrugRow> activeDrugs = new ArrayList<>(activeCount);
					for (int i = 0; i < activeCount; i++) {
						activeDrugs.add(new PhoneState.ActiveDrugRow(buf.readString(), buf.readInt(),
								buf.readLong(), buf.readLong()));
					}
					client.execute(() -> {
						PhoneState.update(balance, diseases, exams, drugs, activeDrugs);
						if (!(client.currentScreen instanceof PhoneScreen)) {
							client.setScreen(new PhoneScreen());
						}
					});
				});

		toggleHud = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.psyche.toggle_hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "category.psyche"));
		openPanel = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.psyche.panel", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.psyche"));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggleHud.wasPressed()) {
				hudVisible = !hudVisible;
			}
			while (openPanel.wasPressed()) {
				if (client.currentScreen == null && client.player != null) {
					client.setScreen(new PsycheScreen());
				}
			}
			HallucinationEngine.tick(client);
			PostFilterEngine.tick(client);
		});

		// 幻觉虚影：只画在当事人屏幕上
		WorldRenderEvents.AFTER_ENTITIES.register(HallucinationEngine::render);

		HudRenderCallback.EVENT.register((context, tickDelta) -> {
			// 阴间滤镜先画，HUD 文字压在上面
			PsycheOverlay.render(context);
			if (hudVisible && PsycheConfig.get().hudEnabled) {
				PsycheHud.render(context);
			}
		});

		Psyche.LOGGER.info("[Psyche] 客户端已就绪");
	}

	public static boolean isHudVisible() {
		return hudVisible;
	}

	public static void setHudVisible(boolean visible) {
		hudVisible = visible;
	}
}
