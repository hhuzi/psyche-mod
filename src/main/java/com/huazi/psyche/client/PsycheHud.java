package com.huazi.psyche.client;

import com.huazi.psyche.PsycheConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * HUD：精神健康条 + 主导情绪 + 患病标记。
 * 位置在快捷栏左上方，可以用 K 键开关。
 */
public final class PsycheHud {
	private static final int WIDTH = 110;
	private static final int HEIGHT = 4;

	private PsycheHud() {
	}

	public static void render(DrawContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null || client.options.hudHidden || client.player.isSpectator()) {
			return;
		}
		PsycheConfig config = PsycheConfig.get();
		int screenHeight = client.getWindow().getScaledHeight();
		int x = config.hudX;
		int y = screenHeight - 45;

		float value = ClientState.mentalHealth;
		float ratio = Math.max(0.0f, Math.min(1.0f, value / 100.0f));

		// 背景槽
		context.fill(x - 1, y - 1, x + WIDTH + 1, y + HEIGHT + 1, 0x90000000);
		// 数值条
		int color;
		if (ratio > 0.6f) {
			color = 0xFF4FD17A;
		} else if (ratio > 0.35f) {
			color = 0xFFE0C040;
		} else {
			color = 0xFFE05A5A;
		}
		context.fill(x, y, x + (int) (WIDTH * ratio), y + HEIGHT, color);

		// 文字：心境 74
		Text label = Text.literal("心境 ").append(String.format("%.0f", value));
		context.drawTextWithShadow(client.textRenderer, label, x, y - 11, 0xFFFFFF);

		// 主导情绪
		if (!ClientState.topEmotion.isEmpty() && ClientState.topEmotionValue >= 5.0f) {
			Text emotion = Text.translatable("psyche.emotion." + ClientState.topEmotion).formatted(Formatting.GRAY);
			context.drawTextWithShadow(client.textRenderer, emotion, x + 52, y - 11, 0xAAAAAA);
		}

		// 患病提示：按 J 可展开查看详情
		if (!ClientState.diseases.isEmpty()) {
			Text disease = Text.literal("疾病 " + ClientState.diseases.size() + " · J 查看").formatted(Formatting.RED);
			context.drawTextWithShadow(client.textRenderer, disease, x + 82, y - 11, 0xFF5555);
		}
	}
}
