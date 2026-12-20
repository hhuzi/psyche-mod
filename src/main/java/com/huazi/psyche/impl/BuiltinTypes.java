package com.huazi.psyche.impl;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import com.huazi.psyche.Psyche;
import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.DefContext;
import com.huazi.psyche.api.Emotion;
import com.huazi.psyche.api.SymptomType;
import com.huazi.psyche.api.TreatmentType;
import com.huazi.psyche.api.TriggerType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.world.LightType;

/**
 * 内置的症状 / 触发器 / 治疗手段。
 * 第三方 Mod 完全可以不用这些，自己注册新的 type。
 */
public final class BuiltinTypes {
	private BuiltinTypes() {
	}

	private record SimpleSymptom(Identifier getId, Consumer<DefContext> fn) implements SymptomType {
		@Override
		public void apply(DefContext ctx) {
			fn.accept(ctx);
		}
	}

	private record SimpleTrigger(Identifier getId, Predicate<DefContext> fn, long defaultTicks) implements TriggerType {
		@Override
		public boolean test(DefContext ctx) {
			return fn.test(ctx);
		}

		@Override
		public long requiredTicks(DefContext ctx) {
			return (long) ctx.f("ticks", (float) defaultTicks);
		}
	}

	private record SimpleTreatment(Identifier getId, Function<DefContext, Float> fn) implements TreatmentType {
		@Override
		public float tick(DefContext ctx) {
			return fn.apply(ctx);
		}
	}

	private static boolean roll(DefContext ctx) {
		float chance = ctx.f("chance", 1.0f);
		return chance >= 1.0f || ctx.getWorld().getRandom().nextFloat() < chance;
	}

	/** 每天的疗效换算成每秒疗效：1 天 = 24000 tick = 1200 次每秒调用 */
	private static float perSecond(DefContext ctx, String key, float perDay) {
		return perDay / 1200.0f;
	}

	public static void register() {
		registerSymptoms();
		registerTriggers();
		registerTreatments();
	}

	// ------------------------------------------------------------- 症状

	private static void registerSymptoms() {
		// 状态效果
		symptom("status_effect", ctx -> {
			if (!roll(ctx)) {
				return;
			}
			Identifier effectId = Identifier.tryParse(ctx.s("effect", ""));
			if (effectId == null) {
				return;
			}
			StatusEffect effect = Registries.STATUS_EFFECT.get(effectId);
			if (effect == null) {
				return;
			}
			// 反胃会让画面持续摇晃，反复施加容易把玩家搞晕，默认关闭
			if (effect == StatusEffects.NAUSEA && !PsycheConfig.get().allowNauseaEffect) {
				return;
			}
			if (effect == StatusEffects.BLINDNESS && !PsycheConfig.get().allowBlindnessEffect) {
				return;
			}
			// 已经带着这个效果就不再刷新，否则 buff 会变成"一秒一刷"的闪烁，又短又烦
			if (ctx.getEntity().hasStatusEffect(effect)) {
				return;
			}
			int duration = ctx.i("duration", 100);
			int amplifier = ctx.i("amplifier", 0);
			ctx.getEntity().addStatusEffect(new StatusEffectInstance(effect, duration, amplifier, true, false, false));
		});

		// 幻听 / 环境音
		symptom("sound", ctx -> {
			if (!roll(ctx)) {
				return;
			}
			Identifier soundId = Identifier.tryParse(ctx.s("sound", "minecraft:ambient.cave"));
			if (soundId == null) {
				return;
			}
			SoundEvent sound = Registries.SOUND_EVENT.get(soundId);
			if (sound == null) {
				return;
			}
			LivingEntity entity = ctx.getEntity();
			ctx.getWorld().playSound(null, entity.getX(), entity.getY(), entity.getZ(), sound,
					SoundCategory.AMBIENT, ctx.f("volume", 0.6f), ctx.f("pitch", 0.9f));
		});

		// 心理暗示文字（只对玩家显示，走 actionbar）
		symptom("message", ctx -> {
			if (!roll(ctx) || !(ctx.getEntity() instanceof ServerPlayerEntity player)) {
				return;
			}
			String raw = ctx.s("text", "");
			if (raw.isEmpty()) {
				return;
			}
			Text text = raw.contains(".") ? Text.translatable(raw) : Text.literal(raw);
			player.sendMessage(text, true);
		});

		// 粒子（幻觉视觉）
		symptom("particle", ctx -> {
			if (!roll(ctx)) {
				return;
			}
			Identifier particleId = Identifier.tryParse(ctx.s("particle", "minecraft:smoke"));
			if (particleId == null) {
				return;
			}
			ParticleType<?> type = Registries.PARTICLE_TYPE.get(particleId);
			if (!(type instanceof ParticleEffect effect)) {
				return;
			}
			LivingEntity entity = ctx.getEntity();
			ctx.getWorld().spawnParticles(effect,
					entity.getX() + (Math.random() - 0.5), entity.getY() + 1.2, entity.getZ() + (Math.random() - 0.5),
					ctx.i("count", 4), 0.3, 0.4, 0.3, 0.01);
		});

		// 入睡困难：药效期内不拽人；每真被拽下来一次就记一笔，次数够了安眠药才开得出
		symptom("sleep_block", ctx -> {
			if (!(ctx.getEntity() instanceof ServerPlayerEntity player)) {
				return;
			}
			// 安眠药在效期内免疫：这药存在的意义就是让你睡下去
			if (ctx.getState().getDrugTicks().containsKey("psyche:hypnotic")) {
				return;
			}
			if (player.isSleeping()) {
				player.wakeUp();
				ctx.getState().addSleepBlocked();
				StateAccess.markDirty(player);
			}
		});

		// 惊恐奔逃（对生物生效）
		symptom("flee", ctx -> {
			if (!(ctx.getEntity() instanceof MobEntity mob) || !roll(ctx)) {
				return;
			}
			mob.setTarget(null);
			double angle = ctx.getWorld().getRandom().nextDouble() * Math.PI * 2;
			mob.addVelocity(Math.cos(angle) * 0.25, 0.15, Math.sin(angle) * 0.25);
			mob.velocityModified = true;
		});

		// 创伤源在场时的应激反应：恐惧飙升、精神健康被拽一把、偶尔弹出闪回文字
		symptom("trauma_proximity", ctx -> {
			LivingEntity found = findWoundSource(ctx, ctx.f("radius", 10.0f), 1);
			if (found == null || !roll(ctx)) {
				return;
			}
			ctx.getState().addEmotion(Emotion.FEAR, ctx.f("fear", 8.0f));
			ctx.getState().addEmotion(Emotion.ANXIETY, ctx.f("anxiety", 5.0f));
			StateAccess.addMentalHealth(ctx.getEntity(), -ctx.f("mental", 0.6f));
			if (ctx.getEntity() instanceof ServerPlayerEntity player) {
				player.sendMessage(Text.translatable("psyche.symptom.stress.trauma_source"), true);
			}
		});
	}

	/**
	 * 在半径内找一只"曾经伤过这名生物"的实体（看创伤源记录里 {@code entity:<类型>} 的计数）。
	 * 计数不够 minCount 次的不算——被同一只怪蹭一下不该留下终身阴影。
	 */
	private static LivingEntity findWoundSource(DefContext ctx, float radius, int minCount) {
		Map<String, Integer> wounds = ctx.getState().getWounds();
		if (wounds.isEmpty()) {
			return null;
		}
		LivingEntity self = ctx.getEntity();
		Box box = self.getBoundingBox().expand(radius);
		for (var entity : ctx.getWorld().getOtherEntities(self, box,
				e -> e instanceof LivingEntity && wounds.getOrDefault(
						"entity:" + Registries.ENTITY_TYPE.getId(e.getType()), 0) >= Math.max(1, minCount))) {
			return (LivingEntity) entity;
		}
		return null;
	}

	// ------------------------------------------------------------- 触发器

	private static void registerTriggers() {
		// 精神健康值低于阈值
		trigger("mental_health_below", ctx -> ctx.getState().getMentalHealth() <= ctx.f("value", 40.0f), 1200);

		// 精神健康值高于阈值（例如躁狂类）
		trigger("mental_health_above", ctx -> ctx.getState().getMentalHealth() >= ctx.f("value", 95.0f), 1200);

		// 某种情绪长期偏高
		trigger("emotion_sustained", ctx -> {
			Emotion emotion = Emotion.byKey(ctx.s("emotion", "sadness"));
			return emotion != null && ctx.getState().getEmotion(emotion) >= ctx.f("value", 50.0f);
		}, 1200);

		// 事件标记（由伤害 / 死亡 / 中毒等事件写入，随时间衰减）
		trigger("flag", ctx -> ctx.getState().getFlag(ctx.s("key", "damage_taken")) >= ctx.f("value", 1.0f), 0);

		// 生命值比例低于阈值（躯体病因，如失血、饥饿到濒死）
		trigger("health_below", ctx -> {
			LivingEntity e = ctx.getEntity();
			return e.getMaxHealth() > 0 && e.getHealth() / e.getMaxHealth() <= ctx.f("value", 0.3f);
		}, 600);

		// 纯随机（器质性易感体质之类）
		trigger("random", ctx -> ctx.getWorld().getRandom().nextFloat() < ctx.f("chance", 0.0001f), 0);

		// 带某种状态效果（中毒 / 虚弱 / 失明 —— 典型器质性诱因）
		trigger("has_effect", ctx -> {
			Identifier effectId = Identifier.tryParse(ctx.s("effect", ""));
			StatusEffect effect = effectId == null ? null : Registries.STATUS_EFFECT.get(effectId);
			return effect != null && ctx.getEntity().hasStatusEffect(effect);
		}, 600);

		// 累计死亡次数（反复死亡 / 重生造成的累积性器质性损伤）
		trigger("death_count", ctx -> ctx.getState().getDeathCount() >= ctx.f("value", 5.0f), 0);

		// 幼年个体（发育期暴露在恶劣条件下 → 发育相关障碍）
		trigger("baby", ctx -> ctx.getEntity() instanceof MobEntity mob && mob.isBaby(), 0);

		// 已患有某种疾病（做"共病 / 继发"类疾病的门槛）
		trigger("has_disease", ctx -> {
			Identifier id = Identifier.tryParse(ctx.s("disease", ""));
			return id != null && ctx.getState().hasDisease(id);
		}, 600);

		// 又碰见了当年伤过我的东西（PTSD 的核心触发：创伤源回忆）
		trigger("trauma_exposure", ctx -> findWoundSource(ctx, ctx.f("radius", 10.0f),
				ctx.i("min_count", 2)) != null, 600);
	}

	// ------------------------------------------------------------- 治疗

	private static void registerTreatments() {
		// 单纯随时间恢复
		treatment("time", ctx -> perSecond(ctx, "amount_per_day", ctx.f("amount_per_day", 0.25f)));

		// 睡眠治疗（正在睡觉才生效）
		treatment("sleep", ctx -> ctx.getEntity().isSleeping()
				? perSecond(ctx, "amount_per_day", ctx.f("amount_per_day", 1.0f)) : 0.0f);

		// 光照治疗（白天 / 明亮环境）
		treatment("light", ctx -> {
			LivingEntity e = ctx.getEntity();
			int light = Math.max(ctx.getWorld().getLightLevel(LightType.BLOCK, e.getBlockPos()),
					ctx.getWorld().getLightLevel(LightType.SKY, e.getBlockPos()));
			return light >= ctx.i("min_light", 12) ? perSecond(ctx, "amount_per_day", ctx.f("amount_per_day", 0.6f)) : 0.0f;
		});

		// 陪伴治疗：附近有已驯服动物或另一名玩家
		treatment("companion", ctx -> {
			double radius = ctx.f("radius", 12.0f);
			Box box = ctx.getEntity().getBoundingBox().expand(radius);
			boolean found = !ctx.getWorld().getEntitiesByClass(TameableEntity.class, box, TameableEntity::isTamed).isEmpty();
			if (!found) {
				found = !ctx.getWorld().getEntitiesByClass(ServerPlayerEntity.class, box,
						p -> p != ctx.getEntity()).isEmpty();
			}
			return found ? perSecond(ctx, "amount_per_day", ctx.f("amount_per_day", 0.5f)) : 0.0f;
		});

		// 使用指定物品（药 / 食物），由 UseItemCallback 写入一次性标记
		treatment("item_use", ctx -> {
			String item = ctx.s("item", "");
			if (item.isEmpty()) {
				return 0.0f;
			}
			double used = ctx.getState().takeFlag("item_use:" + item);
			if (used > 0) {
				// 原版物品（牛奶桶之类）走一次性标记：一次 ≈ 三分之一个游戏日的药量
				return (float) used * ctx.f("amount_per_day", 0.6f) / 3.0f;
			}
			// 本模组的药：按"药效持续时间"每秒给足整日剂量
			if (ctx.getState().getDrugTicks(item) > 0) {
				return perSecond(ctx, "amount_per_day", ctx.f("amount_per_day", 0.6f));
			}
			return 0.0f;
		});
	}

	// ------------------------------------------------------------- 注册辅助

	private static void symptom(String path, Consumer<DefContext> fn) {
		Identifier id = Psyche.id(path);
		PsycheRegistries.SYMPTOMS.put(id, new SimpleSymptom(id, fn));
	}

	private static void trigger(String path, Predicate<DefContext> fn, long defaultTicks) {
		Identifier id = Psyche.id(path);
		PsycheRegistries.TRIGGERS.put(id, new SimpleTrigger(id, fn, defaultTicks));
	}

	private static void treatment(String path, Function<DefContext, Float> fn) {
		Identifier id = Psyche.id(path);
		PsycheRegistries.TREATMENTS.put(id, new SimpleTreatment(id, fn));
	}
}
