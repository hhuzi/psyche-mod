package com.huazi.psyche.client;

import com.huazi.psyche.PsycheConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * 低心境"阴间滤镜"：屏幕四周的心跳式暗角，心境极低时整屏压暗并偏红。
 *
 * 全部用 DrawContext 画半透明矩形叠出来，不依赖着色器，兼容性最好；
 * 参数全部走 config/psyche.json，觉得太重就把 psychosisVignette 关掉。
 */
public final class PsycheOverlay {
	private PsycheOverlay() {
	}

	public static void render(DrawContext context) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.player == null || client.options.hudHidden || client.player.isSpectator()) {
			return;
		}
		PsycheConfig config = PsycheConfig.get();
		if (!config.psychosisEffects || !config.psychosisVignette) {
			return;
		}
		float threshold = Math.max(1.0f, config.psychosisThreshold);
		float mental = ClientState.mentalHealth;
		if (mental > threshold) {
			return;
		}
		// 0（刚到阈值）→ 1（心境 0）
		float severity = Math.min(1.0f, 1.0f - Math.max(0.0f, mental) / threshold);
		int width = context.getScaledWindowWidth();
		int height = context.getScaledWindowHeight();

		// 心跳节奏：周期约 1.1 秒，越低落越快
		double period = 700.0 - 260.0 * severity;
		float pulse = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / period * Math.PI * 2.0));

		// 四周暗角：由外向内叠 7 层，每层半透明黑
		int layers = 7;
		int thickness = Math.max(6, (int) (height * 0.012f));
		for (int i = 0; i < layers; i++) {
			int inset = i * thickness;
			int alpha = (int) ((8 + 20 * pulse) * severity);
			if (alpha <= 0) {
				continue;
			}
			if (inset * 2 >= width || inset * 2 >= height) {
				break;
			}
			drawFrame(context, inset, inset, width - inset, height - inset, thickness, (alpha << 24));
		}

		// 心境极低：整屏压暗 + 偏红
		if (mental <= threshold * 0.4f) {
			int dim = (int) ((10 + 26 * pulse) * severity);
			context.fill(0, 0, width, height, (dim << 24) | 0x1A0000);
		}

		// 偶发"一闪"：整屏瞬间变白/变黑，模拟光感应异常
		if (severity > 0.55f && Math.random() < 0.004) {
			context.fill(0, 0, width, height, 0x14FFFFFF);
		}
	}

	private static void drawFrame(DrawContext context, int left, int top, int right, int bottom,
								  int thickness, int color) {
		context.fill(left, top, right, top + thickness, color);
		context.fill(left, bottom - thickness, right, bottom, color);
		context.fill(left, top, left + thickness, bottom, color);
		context.fill(right - thickness, top, right, bottom, color);
	}
}
