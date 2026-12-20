package com.huazi.psyche.impl;

import com.huazi.psyche.PsycheConfig;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * 决定"这个生物要不要参与精神模拟"。
 *
 * 默认只模拟玩家。野外的牛羊、僵尸、刷怪笼刷出来的一大群全都直接跳过——
 * 每次心跳都遍历并推进几百个实体的情绪与疾病状态，TPS 掉得比想象中快。
 *
 * 想要更热闹的可以单独打开村民（含流浪商人）或已驯服的宠物，
 * 两者数量有限，代价可控。真想全开就在配置里把 affectAllLivingEntities 打开。
 */
public final class AffectFilter {

	private AffectFilter() {
	}

	public static boolean affects(LivingEntity entity) {
		if (entity instanceof ServerPlayerEntity) {
			return true;
		}
		PsycheConfig config = PsycheConfig.get();
		if (config.affectAllLivingEntities) {
			return true;
		}
		if (config.affectVillagers && entity instanceof MerchantEntity) {
			return true;
		}
		return config.affectTamedPets
				&& entity instanceof TameableEntity tameable
				&& tameable.isTamed();
	}
}
