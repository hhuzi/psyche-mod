package com.huazi.psyche;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 配置。初期数值肯定要反复调，所以全部可配，改完 /reload 或重启即可。
 */
public class PsycheConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static PsycheConfig instance = new PsycheConfig();

	// ---- 总开关 ----
	public boolean enabled = true;
	/** 是否让所有生物都会得病（默认关：只模拟玩家，最省性能） */
	public boolean affectAllLivingEntities = false;
	/** 未开 affectAllLivingEntities 时，村民与流浪商人是否也参与模拟 */
	public boolean affectVillagers = true;
	/** 未开 affectAllLivingEntities 时，已驯服的宠物是否也参与模拟 */
	public boolean affectTamedPets = true;
	/** 是否允许自然发病（关闭后只能用命令手动上病） */
	public boolean allowNewDiseases = true;
	/** 模拟间隔（tick），最低 20 */
	public int tickIntervalTicks = 20;
	/**
	 * 难度模式："world" = 跟随世界难度（默认），
	 * 也可以写 "peaceful" / "easy" / "normal" / "hard" 强行锁定。
	 */
	public String difficultyMode = "world";
	/** 非玩家生物距离玩家多远内才参与模拟 */
	public double simulationRadius = 64.0;

	// ---- 情绪 ----
	/** 情绪净值每秒对精神健康的影响系数 */
	public float emotionInfluencePerSecond = 0.012f;
	/** 情绪每秒自然衰减比例 */
	public float emotionDecayPerSecond = 0.02f;
	/** 雷雨天焦虑增量 */
	public float thunderAnxiety = 0.5f;

	// ---- 症状表现 ----
	/**
	 * 是否允许"反胃(nausea)"效果。
	 * 默认关闭：这个效果会让画面持续摇晃，反复施加很容易把不晕 3D 的玩家搞晕。
	 */
	public boolean allowNauseaEffect = false;
	/** 是否允许"失明(blindness)"效果（谵妄第二阶段会用到） */
	public boolean allowBlindnessEffect = true;

	// ---- 悲伤 / 羁绊 ----
	/** 已驯服宠物死亡时，主人是否难过 */
	public boolean griefForTamedPets = true;
	/** 村民死亡时，交易最多的玩家是否难过 */
	public boolean griefForVillagers = true;
	/** 其他玩家死亡时，共处最久的玩家是否难过 */
	public boolean griefForPlayers = true;
	/** 村民需要至少交易多少次，才算"有交情的村民" */
	public double minTradesForGrief = 3.0;
	/** 玩家需要至少共处多少秒，才算"一路同行的人" */
	public double minBondSecondsForGrief = 600.0;

	// ---- 低心境幻觉（阴间滤镜 / 幻听 / 幻觉实体） ----
	/** 低心境幻觉总开关 */
	public boolean psychosisEffects = true;
	/** 低于这个心境值才开始出现幻觉 */
	public float psychosisThreshold = 30.0f;
	/** 是否附带"黑暗"视效（1.19+ 的抽气式变暗，不晃镜头，比反胃温和得多） */
	public boolean psychosisDarkness = true;
	/** 是否只对当事人播放怪物音效（幻听） */
	public boolean psychosisSounds = true;
	/** 每秒播放幻觉音效的基础概率，实际概率会随心境降低而上升 */
	public float psychosisSoundChance = 0.10f;
	/** 屏幕边缘的阴间滤镜（心跳式暗角 + 极低心境时压暗画面） */
	public boolean psychosisVignette = true;
	/** 是否出现幻觉实体（只对当事人可见的虚影，不影响实际战斗） */
	public boolean hallucinationEntities = true;
	/** 是否启用原版后处理滤镜（1.7「超秘密设置」那套：wobble / desaturate / invert / spider…） */
	public boolean postFilterEnabled = true;
	/** 每秒进入一次滤镜的基础概率，心境越低概率越高 */
	public float postFilterChance = 0.06f;
	/** 是否允许强滤镜（反色 invert、蜘蛛 spider、苦力怕 creeper、绿屏 green 这类） */
	public boolean postFilterSevere = true;

	/** 一枚药效持续多少 tick（24000 = 1 个游戏日 ≈ 20 分钟真实时间） */
	public int drugDurationTicks = 24000;

	// ---- 被动恢复（v0.6.1）----
	/** 身边有宠物 / 和平动物 / 友好玩家时，心境缓慢回升 */
	public boolean passiveRecoveryEnabled = true;
	/** 恢复上限（默认就是基线 70，不补到 100） */
	public float passiveRecoveryCap = 70.0f;
	/** 扫描半径 */
	public double passiveRecoveryRadius = 16.0;
	/** 自己的宠物提供的每秒恢复量 */
	public float passiveRecoveryPetsRate = 0.100f;
	/** 附近有 ≥1 只和平动物提供的每秒恢复量 */
	public float passiveRecoveryAnimalsRate = 0.060f;
	/** 附近有其他玩家（且没人正在伤你）提供的每秒恢复量 */
	public float passiveRecoveryPlayersRate = 0.060f;
	/** 每秒恢复总量上限 */
	public float passiveRecoveryMaxRate = 0.200f;
	/** 安慰环境每 5 秒额外给的平静/喜悦（会拉动情绪净值转正） */
	public float passiveRecoveryCalm = 0.8f;
	public float passiveRecoveryJoy = 0.3f;
	/** 每 20 秒提示一次"在恢复" */
	public boolean passiveRecoveryFeedback = true;

	// ---- 手机 / 检查 / 购药 ----
	/** 新玩家手机里的初始绿宝石 */
	public int startingEmeralds = 1000;
	/** 首次进入时是否自动发一部手机（防止没手机就走不了诊断流程） */
	public boolean givePhoneOnJoin = true;
	/** 检查是否免费（v0.7.1 默认 true；设为 false 则按下面的价格收费） */
	public boolean examFree = true;
	/** 心理访谈价格 */
	public int examInterviewCost = 150;
	/** 脑电波价格 */
	public int examEegCost = 300;
	/** 血液与影像价格 */
	public int examImagingCost = 280;
	/** 一枚绿宝石能充多少钱 */
	public int emeraldToMoney = 20;
	/**
	 * 被「入睡困难」从床上拽醒累计多少次后，安眠药不用确诊也能买。
	 * 设成 0 或负数表示永远要确诊才行。
	 */
	public int sleepBlockUnlockCount = 3;

	// ---- 显示 ----
	public boolean hudEnabled = true;
	public int hudX = 10;
	public int hudY = 10;

	public static PsycheConfig get() {
		return instance;
	}

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("psyche.json");
		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
				PsycheConfig loaded = GSON.fromJson(reader, PsycheConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			} catch (IOException | RuntimeException e) {
				Psyche.LOGGER.error("[Psyche] 配置文件读取失败，使用默认值", e);
			}
		}
		save();
	}

	public static void save() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("psyche.json");
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException e) {
			Psyche.LOGGER.error("[Psyche] 配置文件写入失败", e);
		}
	}
}
