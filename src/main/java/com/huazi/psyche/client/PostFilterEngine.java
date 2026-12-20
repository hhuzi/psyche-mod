package com.huazi.psyche.client;

import java.util.Random;

import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.mixin.GameRendererAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;

/**
 * 1.7 时代「超秘密设置」（Super Secret Settings）那套后处理滤镜的再利用。
 *
 * 那些滤镜**至今还在游戏里**：1.20.1 的 minecraft jar 里 assets/minecraft/shaders/post/
 * 下仍然是当年那一整套（notch / art / bits / blobs / color_convolve / creeper / deconverge /
 * desaturate / invert / ntsc / pencil / phosphor / scan_pincushion / sobel / spider / wobble ……）。
 * 引擎也没变：GameRenderer#loadPostProcessor 挂上去，GameRenderer 每帧自动渲染，
 * disablePostProcessor 摘掉——和当年按那个按钮是同一套机制。
 *
 * 这里按心境分三档挑滤镜：轻=色彩失真，中=画面扭曲，重=反色/幻视。
 */
public final class PostFilterEngine {
	private static final String[] MILD = {
			"desaturate", "color_convolve", "notch", "art"
	};
	private static final String[] MEDIUM = {
			"wobble", "deconverge", "scan_pincushion", "ntsc", "blobs", "blobs2", "bumpy"
	};
	private static final String[] SEVERE = {
			"invert", "spider", "creeper", "green", "bits", "phosphor", "sobel"
	};

	private static final Random RANDOM = new Random();
	private static String activeFilter;
	private static int ticksLeft;
	private static int cooldown;

	private PostFilterEngine() {
	}

	public static void tick(MinecraftClient client) {
		PsycheConfig config = PsycheConfig.get();
		if (!config.psychosisEffects || !config.postFilterEnabled) {
			if (activeFilter != null) {
				stop(client);
			}
			return;
		}
		if (client.world == null || client.player == null) {
			activeFilter = null;
			ticksLeft = 0;
			return;
		}
		if (ticksLeft > 0) {
			if (--ticksLeft == 0) {
				stop(client);
			}
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		float threshold = Math.max(1.0f, config.psychosisThreshold);
		float mental = ClientState.mentalHealth;
		if (mental > threshold) {
			return;
		}
		float severity = 1.0f - Math.max(0.0f, mental) / threshold;
		// 每秒 postFilterChance 次机会 → 每 tick 除以 20
		if (RANDOM.nextFloat() > config.postFilterChance / 20.0f * (0.3f + 1.5f * severity)) {
			return;
		}
		start(client, severity, config);
	}

	private static void start(MinecraftClient client, float severity, PsycheConfig config) {
		String[] pool;
		int minTicks;
		int maxTicks;
		if (severity < 0.35f) {
			pool = MILD;
			minTicks = 140;
			maxTicks = 260;
		} else if (severity < 0.7f) {
			pool = MEDIUM;
			minTicks = 90;
			maxTicks = 180;
		} else {
			pool = config.postFilterSevere ? SEVERE : MEDIUM;
			minTicks = 50;
			maxTicks = 110;
		}
		String name = pool[RANDOM.nextInt(pool.length)];
		Identifier id = new Identifier("minecraft", "shaders/post/" + name + ".json");
		try {
			((GameRendererAccessor) client.gameRenderer).psyche$loadPostProcessor(id);
			activeFilter = name;
			ticksLeft = minTicks + RANDOM.nextInt(Math.max(1, maxTicks - minTicks));
			cooldown = 900 + RANDOM.nextInt(900); // 摘掉后 45~90 秒不再来（v0.7.1 降频）
		} catch (RuntimeException e) {
			activeFilter = null;
			ticksLeft = 0;
			cooldown = 200;
		}
	}

	private static void stop(MinecraftClient client) {
		try {
			client.gameRenderer.disablePostProcessor();
		} catch (RuntimeException ignored) {
			// 世界正在卸载时可能已经清理过了
		}
		activeFilter = null;
		ticksLeft = 0;
	}

	public static String getActiveFilter() {
		return activeFilter;
	}
}
