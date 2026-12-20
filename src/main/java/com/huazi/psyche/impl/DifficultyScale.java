package com.huazi.psyche.impl;

import com.huazi.psyche.PsycheConfig;
import net.minecraft.world.Difficulty;

/**
 * 难度缩放：把模组的心智压力接在原版世界难度上。
 *
 * 默认 followWorld = true，取服务端当前世界难度（和平 / 简单 / 普通 / 困难）；
 * 想脱离世界难度自己定，就在 config/psyche.json 里把 difficultyMode 改成
 * "peaceful" / "easy" / "normal" / "hard"。
 *
 * 三个倍率分别作用在：
 *   trigger   触发器累积速度（发病快慢）
 *   drift     情绪换算出的心境漂移（掉得快不快）
 *   psychosis 幻觉出现频率
 */
public final class DifficultyScale {

	private static volatile Difficulty worldDifficulty = Difficulty.NORMAL;

	private DifficultyScale() {
	}

	/** 每个 tick 由 MentalTickHandler 刷新一次，取主世界难度 */
	public static void update(Difficulty difficulty) {
		if (difficulty != null) {
			worldDifficulty = difficulty;
		}
	}

	public static Difficulty effective() {
		PsycheConfig config = PsycheConfig.get();
		String mode = config.difficultyMode == null ? "world" : config.difficultyMode.trim().toLowerCase();
		switch (mode) {
			case "peaceful":
				return Difficulty.PEACEFUL;
			case "easy":
				return Difficulty.EASY;
			case "normal":
				return Difficulty.NORMAL;
			case "hard":
				return Difficulty.HARD;
			default:
				return worldDifficulty;
		}
	}

	/** 和平难度下不再自然发病（已有的病照常推进、可以治好） */
	public static boolean blocksNewDiseases() {
		return effective() == Difficulty.PEACEFUL;
	}

	public static float triggerRate() {
		return switch (effective()) {
			case PEACEFUL -> 0.0f;
			case EASY -> 0.7f;
			case HARD -> 1.35f;
			default -> 1.0f;
		};
	}

	public static float driftRate() {
		return switch (effective()) {
			case PEACEFUL -> 0.5f;
			case EASY -> 0.85f;
			case HARD -> 1.2f;
			default -> 1.0f;
		};
	}

	public static float psychosisRate() {
		return switch (effective()) {
			case PEACEFUL -> 0.0f;
			case EASY -> 0.7f;
			case HARD -> 1.35f;
			default -> 1.0f;
		};
	}
}
