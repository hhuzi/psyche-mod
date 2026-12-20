package com.huazi.psyche.command;

import com.huazi.psyche.api.ActiveDisease;
import com.huazi.psyche.api.DiseaseDefinition;
import com.huazi.psyche.api.Emotion;
import com.huazi.psyche.api.MentalState;
import com.huazi.psyche.impl.RegistryHolder;
import com.huazi.psyche.impl.StateAccess;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.Map;

/**
 * /psyche —— 调试与运营用命令。需要 OP（权限等级 2）。
 */
public final class PsycheCommand {
	private PsycheCommand() {
	}

	public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
		dispatcher.register(CommandManager.literal("psyche")
				.requires(source -> source.hasPermissionLevel(2))
				// /psyche get [target]
				.then(CommandManager.literal("get")
						.executes(ctx -> showState(ctx, ctx.getSource().getPlayerOrThrow()))
						.then(CommandManager.argument("target", EntityArgumentType.entity())
								.executes(ctx -> showState(ctx, EntityArgumentType.getEntity(ctx, "target")))))
				// /psyche set <value> [target]
				.then(CommandManager.literal("set")
						.then(CommandManager.argument("value", FloatArgumentType.floatArg(0.0f, 100.0f))
								.executes(ctx -> setState(ctx, ctx.getSource().getPlayerOrThrow(), FloatArgumentType.getFloat(ctx, "value")))
								.then(CommandManager.argument("target", EntityArgumentType.entity())
										.executes(ctx -> setState(ctx, EntityArgumentType.getEntity(ctx, "target"), FloatArgumentType.getFloat(ctx, "value"))))))
				// /psyche emotion <emotion> <value> [target]
				.then(CommandManager.literal("emotion")
						.then(CommandManager.argument("emotion", StringArgumentType.word())
								.then(CommandManager.argument("value", FloatArgumentType.floatArg(0.0f, 100.0f))
										.executes(ctx -> setEmotion(ctx, ctx.getSource().getPlayerOrThrow()))
										.then(CommandManager.argument("target", EntityArgumentType.entity())
												.executes(ctx -> setEmotion(ctx, EntityArgumentType.getEntity(ctx, "target")))))))
				// /psyche diagnose [target]
				.then(CommandManager.literal("diagnose")
						.executes(ctx -> diagnose(ctx, ctx.getSource().getPlayerOrThrow()))
						.then(CommandManager.argument("target", EntityArgumentType.entity())
								.executes(ctx -> diagnose(ctx, EntityArgumentType.getEntity(ctx, "target")))))
				// /psyche afflict <disease> [target]
				.then(CommandManager.literal("afflict")
						.then(CommandManager.argument("disease", IdentifierArgumentType.identifier())
								.suggests((ctx, builder) -> {
									RegistryHolder.registry().all().forEach(d -> builder.suggest(d.getId().toString()));
									return builder.buildFuture();
								})
								.executes(ctx -> afflict(ctx, ctx.getSource().getPlayerOrThrow(),
										IdentifierArgumentType.getIdentifier(ctx, "disease")))
								.then(CommandManager.argument("target", EntityArgumentType.entity())
										.executes(ctx -> afflict(ctx, EntityArgumentType.getEntity(ctx, "target"),
												IdentifierArgumentType.getIdentifier(ctx, "disease"))))))
				// /psyche cure <disease|all> [target]
				.then(CommandManager.literal("cure")
						.then(CommandManager.argument("disease", IdentifierArgumentType.identifier())
								.suggests((ctx, builder) -> {
									builder.suggest("all");
									RegistryHolder.registry().all().forEach(d -> builder.suggest(d.getId().toString()));
									return builder.buildFuture();
								})
								.executes(ctx -> cure(ctx, ctx.getSource().getPlayerOrThrow(),
										IdentifierArgumentType.getIdentifier(ctx, "disease")))
								.then(CommandManager.argument("target", EntityArgumentType.entity())
										.executes(ctx -> cure(ctx, EntityArgumentType.getEntity(ctx, "target"),
												IdentifierArgumentType.getIdentifier(ctx, "disease"))))))
				// /psyche list
				.then(CommandManager.literal("list").executes(PsycheCommand::list))
				// /psyche bonds [target] —— 查看交易次数 / 共处时长这些关系数据
				.then(CommandManager.literal("bonds")
						.executes(ctx -> bonds(ctx, ctx.getSource().getPlayerOrThrow()))
						.then(CommandManager.argument("target", EntityArgumentType.entity())
								.executes(ctx -> bonds(ctx, EntityArgumentType.getEntity(ctx, "target"))))));
	}

	private static LivingEntity living(Entity entity) {
		return entity instanceof LivingEntity living ? living : null;
	}

	private static int showState(CommandContext<ServerCommandSource> ctx, Entity target) {
		LivingEntity living = living(target);
		if (living == null) {
			ctx.getSource().sendError(Text.literal("目标不是生物"));
			return 0;
		}
		MentalState state = StateAccess.get(living);
		if (state == null) {
			ctx.getSource().sendFeedback(() -> Text.literal(living.getName().getString() + " 暂无精神数据（未被模拟过）"), false);
			return 0;
		}
		ctx.getSource().sendFeedback(() -> Text.literal("=== " + living.getName().getString() + " 的精神状态 ===")
				.formatted(Formatting.AQUA), false);
		ctx.getSource().sendFeedback(() -> Text.literal(String.format("精神健康值：%.1f / 100", state.getMentalHealth())), false);
		ctx.getSource().sendFeedback(() -> Text.literal("累计死亡次数：" + state.getDeathCount()), false);
		StringBuilder sb = new StringBuilder("情绪：");
		for (Emotion emotion : Emotion.values()) {
			float v = state.getEmotion(emotion);
			if (v >= 1.0f) {
				sb.append(Text.translatable(emotion.getTranslationKey()).getString()).append(String.format(" %.0f  ", v));
			}
		}
		String emotions = sb.toString();
		ctx.getSource().sendFeedback(() -> Text.literal(emotions), false);
		ctx.getSource().sendFeedback(() -> Text.literal("患病："
				+ (state.getDiseases().isEmpty() ? "无" : state.getDiseases().size() + " 种")), false);
		return 1;
	}

	private static int setState(CommandContext<ServerCommandSource> ctx, Entity target, float value) {
		LivingEntity living = living(target);
		if (living == null) {
			ctx.getSource().sendError(Text.literal("目标不是生物"));
			return 0;
		}
		MentalState state = StateAccess.forceGetOrCreate(living);
		if (state == null) {
			ctx.getSource().sendError(Text.literal("无法创建状态（服务端环境异常）"));
			return 0;
		}
		state.setMentalHealth(value);
		StateAccess.markDirty(living);
		ctx.getSource().sendFeedback(() -> Text.literal("已将 " + living.getName().getString() + " 的精神健康值设为 " + value), true);
		return 1;
	}

	private static int setEmotion(CommandContext<ServerCommandSource> ctx, Entity target) {
		LivingEntity living = living(target);
		if (living == null) {
			ctx.getSource().sendError(Text.literal("目标不是生物"));
			return 0;
		}
		String key = StringArgumentType.getString(ctx, "emotion");
		Emotion emotion = Emotion.byKey(key);
		if (emotion == null) {
			ctx.getSource().sendError(Text.literal("未知情绪：" + key + "（可选 joy/sadness/fear/anger/anxiety/calm）"));
			return 0;
		}
		float value = FloatArgumentType.getFloat(ctx, "value");
		MentalState state = StateAccess.forceGetOrCreate(living);
		if (state == null) {
			return 0;
		}
		state.setEmotion(emotion, value);
		StateAccess.markDirty(living);
		ctx.getSource().sendFeedback(() -> Text.literal("已设置情绪 " + key + " = " + value), true);
		return 1;
	}

	private static int diagnose(CommandContext<ServerCommandSource> ctx, Entity target) {
		LivingEntity living = living(target);
		if (living == null) {
			ctx.getSource().sendError(Text.literal("目标不是生物"));
			return 0;
		}
		MentalState state = StateAccess.get(living);
		if (state == null || state.getDiseases().isEmpty()) {
			ctx.getSource().sendFeedback(() -> Text.literal("未检出任何心理 / 精神疾病"), false);
			return 1;
		}
		for (Map.Entry<Identifier, ActiveDisease> entry : state.getDiseases().entrySet()) {
			DiseaseDefinition def = RegistryHolder.registry().get(entry.getKey());
			ActiveDisease active = entry.getValue();
			String name = def == null ? entry.getKey().toString() : def.getDisplayName();
			String category = def == null ? "?" : Text.translatable(def.getCategory().getTranslationKey()).getString();
			ctx.getSource().sendFeedback(() -> Text.literal(String.format("[%s] %s｜阶段 %d｜严重度 %.0f%%｜病程 %d 分钟",
					category, name, active.getStage() + 1, active.getSeverity() * 100,
					active.getAgeTicks() / 1200)).formatted(Formatting.YELLOW), false);
		}
		return 1;
	}

	private static int afflict(CommandContext<ServerCommandSource> ctx, Entity target, Identifier diseaseId) {
		LivingEntity living = living(target);
		if (living == null) {
			ctx.getSource().sendError(Text.literal("目标不是生物"));
			return 0;
		}
		if (RegistryHolder.registry().get(diseaseId) == null) {
			ctx.getSource().sendError(Text.literal("没有这个疾病定义：" + diseaseId));
			return 0;
		}
		boolean ok = StateAccess.afflict(living, diseaseId, 0.4f);
		ctx.getSource().sendFeedback(() -> Text.literal(ok
				? "已让 " + living.getName().getString() + " 患上 " + diseaseId
				: "该目标已经患有此病"), true);
		return ok ? 1 : 0;
	}

	private static int cure(CommandContext<ServerCommandSource> ctx, Entity target, Identifier diseaseId) {
		LivingEntity living = living(target);
		if (living == null) {
			ctx.getSource().sendError(Text.literal("目标不是生物"));
			return 0;
		}
		MentalState state = StateAccess.get(living);
		if (state == null) {
			ctx.getSource().sendFeedback(() -> Text.literal("该目标没有任何疾病"), false);
			return 0;
		}
		if ("all".equals(diseaseId.getPath()) && "all".equals(diseaseId.getNamespace())) {
			int count = state.getDiseases().size();
			for (Identifier id : state.getDiseases().keySet().toArray(new Identifier[0])) {
				StateAccess.cure(living, id);
			}
			ctx.getSource().sendFeedback(() -> Text.literal("已治愈 " + count + " 种疾病"), true);
			return count;
		}
		boolean ok = StateAccess.cure(living, diseaseId);
		ctx.getSource().sendFeedback(() -> Text.literal(ok ? "已治愈 " + diseaseId : "该目标没有这个病"), true);
		return ok ? 1 : 0;
	}

	private static int bonds(CommandContext<ServerCommandSource> ctx, Entity target) {
		LivingEntity living = living(target);
		if (living == null) {
			ctx.getSource().sendError(Text.literal("目标不是生物"));
			return 0;
		}
		MentalState state = StateAccess.get(living);
		if (state == null || state.getBonds().isEmpty()) {
			ctx.getSource().sendFeedback(() -> Text.literal("暂无关系数据（未交易、未与玩家共处过）"), false);
			return 0;
		}
		ctx.getSource().sendFeedback(() -> Text.literal("=== " + living.getName().getString() + " 的关系 ===")
				.formatted(Formatting.AQUA), false);
		var sorted = state.getBonds().entrySet().stream()
				.sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
				.limit(10)
				.toList();
		var server = ctx.getSource().getServer();
		for (var entry : sorted) {
			String key = entry.getKey();
			String label;
			if (key.startsWith("trade:")) {
				label = "交易村民 " + key.substring(6);
			} else if (key.startsWith("player:")) {
				try {
					var player = server.getPlayerManager().getPlayer(java.util.UUID.fromString(key.substring(7)));
					label = "共处玩家 " + (player == null ? key.substring(7) : player.getName().getString());
				} catch (IllegalArgumentException e) {
					label = key;
				}
			} else {
				label = key;
			}
			String line = " - " + label + "：" + String.format("%.0f", entry.getValue());
			ctx.getSource().sendFeedback(() -> Text.literal(line), false);
		}
		return 1;
	}

	private static int list(CommandContext<ServerCommandSource> ctx) {		var all = RegistryHolder.registry().all();
		ctx.getSource().sendFeedback(() -> Text.literal("已注册疾病定义：" + all.size() + " 条").formatted(Formatting.AQUA), false);
		for (DiseaseDefinition def : all) {
			String category = Text.translatable(def.getCategory().getTranslationKey()).getString();
			ctx.getSource().sendFeedback(() -> Text.literal(" - [" + category + "] " + def.getId() + "（" + def.getDisplayName() + "）"), false);
		}
		return all.size();
	}
}
