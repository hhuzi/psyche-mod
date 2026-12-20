package com.huazi.psyche.impl;

import com.huazi.psyche.PsycheConfig;
import com.huazi.psyche.api.Emotion;
import com.huazi.psyche.api.MentalState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;

/**
 * 事件刺激源：受击、目睹死亡、使用物品。
 * 这些事件会写入情绪与 flag，供数据包的触发器读取。
 */
public final class MentalEvents {
	private MentalEvents() {
	}

	/** 受击：恐惧 + 愤怒、精神健康小幅下降、记一次伤情（器质性诱因） */
	public static boolean onDamage(LivingEntity entity, DamageSource source, float damageTaken) {
		if (damageTaken <= 0) {
			return true;
		}
		if (!(entity.getWorld() instanceof ServerWorld world)) {
			return true;
		}
		if (!PsycheConfig.get().affectAllLivingEntities
				&& !(entity instanceof ServerPlayerEntity)) {
			return true;
		}
		MentalState state = StateAccess.getOrCreate(entity);
		if (state == null) {
			return true;
		}
		float scale = Math.min(3.0f, damageTaken / Math.max(1.0f, entity.getMaxHealth()) * 10.0f);
		state.addEmotion(Emotion.FEAR, 3.0f + 2.0f * scale);
		state.addFlag("damage_taken", 1.0);
		state.addFlag("damage_total", damageTaken);
		if (source.getAttacker() != null) {
			state.addEmotion(Emotion.ANGER, 2.0f + scale);
		}
		// 伤害来自玩家：在被打的人身上记一笔"人就是刺激源"，
		// 标记还在时（约几分钟）别人不会给他提供被动恢复
		if (source.getAttacker() instanceof ServerPlayerEntity attacker && attacker != entity) {
			state.addFlag("stress:player:" + attacker.getUuidAsString(), 1.0);
		}
		// 头部/摔落/溺水这类外伤更容易诱发器质性问题
		String name = source.getName();
		if ("fall".equals(name) || "flyIntoWall".equals(name) || "drown".equals(name) || "inWall".equals(name)) {
			state.addFlag("trauma:" + name, 1.0);
		}

		// 记下"这次是什么东西伤的我"：实体伤害记实体类型，环境伤害记伤害名。
		// 以后 PTSD 会用这份记录判断"又碰见当年伤我的东西了"。
		if (source.getAttacker() != null) {
			state.recordWound("entity:" + Registries.ENTITY_TYPE.getId(source.getAttacker().getType()));
		} else {
			state.recordWound("damage:" + name);
		}
		StateAccess.addMentalHealth(entity, -0.8f * scale);
		StateAccess.markDirty(entity);
		return true;
	}

	/**
	 * 死亡事件：
	 * <ol>
	 *   <li>先给死者自己记账——累计死亡次数 +1（这是"反复死亡"类器质性疾病的诱因），
	 *       同时留下死亡冲击（恐惧、悲伤、精神健康下降）；</li>
	 *   <li>再交给 {@link GriefEngine} 按"关系"判定谁该难过。</li>
	 * </ol>
	 */
	public static void onDeath(LivingEntity dead, DamageSource source) {
		recordOwnDeath(dead);
		GriefEngine.onDeath(dead, source);
	}

	/** 死者自己的账：死亡次数、死亡冲击 */
	private static void recordOwnDeath(LivingEntity dead) {
		if (!(dead.getWorld() instanceof ServerWorld)) {
			return;
		}
		MentalState state = dead instanceof ServerPlayerEntity
				? StateAccess.getOrCreate(dead)
				: StateAccess.get(dead);
		if (state == null) {
			return;
		}
		state.addDeath();
		state.addFlag("death", 1.0);
		state.addEmotion(Emotion.FEAR, 18.0f);
		state.addEmotion(Emotion.SADNESS, 10.0f);
		state.setMentalHealth(state.getMentalHealth() - 6.0f);
		StateAccess.markDirty(dead);
	}

	/** 使用物品：写入一次性标记，供 item_use 类治疗手段消费 */
	public static void onItemUse(ServerPlayerEntity player, ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}
		MentalState state = StateAccess.get(player);
		if (state == null) {
			return;
		}
		String id = Registries.ITEM.getId(stack.getItem()).toString();
		// 本模组的药自己决定要不要写标记：只有"对症且已确诊"才算吃对药
		if (stack.getItem() instanceof com.huazi.psyche.item.DrugItem) {
			return;
		}
		state.addFlag("item_use:" + id, 1.0);
		StateAccess.markDirty(player);
	}
}
