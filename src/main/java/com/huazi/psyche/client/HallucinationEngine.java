package com.huazi.psyche.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import com.huazi.psyche.PsycheConfig;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * 幻觉实体：只在当事人屏幕上出现的"虚影"。
 *
 * 纯客户端渲染，不往世界里加实体：虚影不进 ClientEntityManager，不参与碰撞、
 * 不挡视线、不掉落、不会打到人，对服务端和其它玩家完全不存在。
 *
 * v0.7.1 改成两种形态，都在地面上：
 *  - {@link Kind#APPROACH} 逼近型：远处出现，缓慢朝你走过来，走近了才消失
 *  - {@link Kind#TWITCH} 抽搐型：站在地上原地抽动，不会靠近
 *
 * 飞行类（恶魂、恼鬼之类）已经移除——天上飘一个抽搐的怪只会让人出戏。
 */
public final class HallucinationEngine {
	/** 只会在地上站/走的怪 */
	private static final EntityType<?>[] TYPES = {
			EntityType.ZOMBIE,
			EntityType.HUSK,
			EntityType.DROWNED,
			EntityType.SKELETON,
			EntityType.STRAY,
			EntityType.CREEPER,
			EntityType.ENDERMAN,
			EntityType.WITCH,
			EntityType.PILLAGER
	};

	private enum Kind {
		/** 缓慢朝玩家走来 */
		APPROACH,
		/** 站在地上抽搐 */
		TWITCH,
		/** 长得像玩家的虚影：走到近前抬手挥空，只吓人、不掉血 */
		HUMANOID
	}

	private static final int MAX_FAKES = 2;
	private static final Random RANDOM = new Random();

	/** 玩家虚影用的假名字池（名字不会被渲染，只给 GameProfile 凑数） */
	private static final String[] GHOST_NAMES = {
			"???", "Player", "Steve", "Alex", "Herobrine", "Nobody"
	};

	private static final class Fake {
		final Entity entity;
		final Kind kind;
		int life;
		/** 抽搐相位，每 tick 递增 */
		int phase;
		/** 抽搐时的朝向偏移，避免一直同一个姿势 */
		float yawJitter;
		/** 连续多少 tick 被墙挡住（挡住太久就让虚影散掉） */
		int blocked;

		Fake(Entity entity, Kind kind, int life) {
			this.entity = entity;
			this.kind = kind;
			this.life = life;
		}
	}

	private static final List<Fake> FAKES = new ArrayList<>();

	/** 两次"看到东西"之间的间隔（tick），避免一进低心境就满屏虚影 */
	private static int spawnCooldown;

	private HallucinationEngine() {
	}

	/** 每客户端 tick 调用：维护生命周期 + 低心境时偶尔"生成"虚影 */
	public static void tick(MinecraftClient client) {
		// 倒计时：先减，再统一清理（用普通循环，避免边遍历边改集合）
		for (int i = FAKES.size() - 1; i >= 0; i--) {
			Fake fake = FAKES.get(i);
			if (--fake.life <= 0) {
				FAKES.remove(i);
			} else {
				update(client, fake);
			}
		}

		PsycheConfig config = PsycheConfig.get();
		if (!config.psychosisEffects || !config.hallucinationEntities) {
			FAKES.clear();
			return;
		}
		if (client.world == null || client.player == null || client.currentScreen != null) {
			FAKES.clear();
			spawnCooldown = 0;
			return;
		}
		float threshold = Math.max(1.0f, config.psychosisThreshold);
		if (ClientState.mentalHealth > threshold) {
			FAKES.clear();
			spawnCooldown = 0;
			return;
		}
		if (spawnCooldown > 0) {
			spawnCooldown--;
			return;
		}
		if (FAKES.size() >= MAX_FAKES) {
			return;
		}
		float severity = 1.0f - Math.max(0.0f, ClientState.mentalHealth) / threshold;
		spawn(client);
		// 心境刚过阈值时 45~60 秒才来一个；心境见底时 12~18 秒一个
		int base = (int) (900 - 600 * severity);
		spawnCooldown = base + RANDOM.nextInt(300);
	}

	/** 逼近型每 tick 朝玩家挪一点；抽搐型只抖不挪 */
	private static void update(MinecraftClient client, Fake fake) {
		if (client.player == null) {
			return;
		}
		fake.phase++;
		if (fake.kind == Kind.APPROACH || fake.kind == Kind.HUMANOID) {
			double dx = client.player.getX() - fake.entity.getX();
			double dz = client.player.getZ() - fake.entity.getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			// 玩家虚影贴得更近才停，停下就抬手"打"你
			double stopAt = fake.kind == Kind.HUMANOID ? 2.6 : 2.2;
			if (dist > stopAt) {
				// 每秒约 0.9 格，走得比玩家慢，不会追上来
				double step = 0.045;
				double oldX = fake.entity.getX();
				double oldY = fake.entity.getY();
				double oldZ = fake.entity.getZ();
				double nx = oldX + dx / dist * step;
				double nz = oldZ + dz / dist * step;
				// 高度贴着地面走：早先直接把玩家的 Y 赋过去，
				// 玩家一跳虚影就跟着腾空，站在坡上还会陷进土里。
				double groundY = findGroundY(client, nx, oldY, nz);
				double ny = Double.isNaN(groundY) ? oldY : oldY + (groundY - oldY) * 0.25;
				fake.entity.setPosition(nx, ny, nz);
				// 撞墙就别往里钻了：退回原位，堵久了直接消失（比卡在墙里体面）
				if (!client.world.isSpaceEmpty(fake.entity)) {
					fake.entity.setPosition(oldX, oldY, oldZ);
					if (++fake.blocked > 40) {
						fake.life = 1;
					}
				} else {
					fake.blocked = 0;
				}
			} else if (fake.kind == Kind.HUMANOID && fake.entity instanceof LivingEntity living) {
				// 贴到跟前就挥空：只动手臂，不产生任何伤害判定
				float swing = (fake.phase % 16) / 16.0f;
				living.handSwinging = true;
				living.lastHandSwingProgress = swing;
				living.handSwingProgress = swing;
			}
			float yaw = (float) Math.toDegrees(Math.atan2(dx, dz));
			fake.entity.setYaw(yaw);
			fake.entity.setHeadYaw(yaw);
			if (fake.entity instanceof LivingEntity living) {
				living.bodyYaw = yaw;
			}

		} else {
			// 抽搐：每 6~12 tick 猛地一抽，中间安静
			if (fake.phase % 14 == 0) {
				fake.yawJitter = (RANDOM.nextFloat() - 0.5f) * 60.0f;
			} else if (fake.phase % 14 < 4) {
				fake.yawJitter *= 0.6f;
			}
			float yaw = fake.entity.getYaw() + fake.yawJitter * 0.08f;
			fake.entity.setYaw(yaw);
			fake.entity.setHeadYaw(yaw);
			if (fake.entity instanceof LivingEntity living) {
				living.bodyYaw = yaw;
			}
		}
	}

	private static void spawn(MinecraftClient client) {
		// 心境很差时有一定概率刷"人形虚影"：看着像个玩家，走近了还会抬手挥空
		float threshold = Math.max(1.0f, PsycheConfig.get().psychosisThreshold);
		float severity = 1.0f - Math.max(0.0f, ClientState.mentalHealth) / threshold;
		boolean humanoid = severity >= 0.45f && RANDOM.nextFloat() < 0.35f;

		Entity entity;
		Kind kind;
		if (humanoid) {
			entity = createGhostPlayer(client);
			if (entity == null) {
				// 造不出来就退回普通怪，别因为玩家皮肤加载失败把幻觉整个搞没
				EntityType<?> type = TYPES[RANDOM.nextInt(TYPES.length)];
				entity = type.create(client.world);
				kind = RANDOM.nextBoolean() ? Kind.APPROACH : Kind.TWITCH;
			} else {
				kind = Kind.HUMANOID;
			}
		} else {
			EntityType<?> type = TYPES[RANDOM.nextInt(TYPES.length)];
			entity = type.create(client.world);
			kind = RANDOM.nextBoolean() ? Kind.APPROACH : Kind.TWITCH;
		}
		if (entity == null) {
			return;
		}
		float yaw = 0.0f;

		// 找一块"脚下有地、身上没方块"的地方；连试 16 次都不行这次就不刷了，
		// 免得又出现一个嵌在墙里抽搐的怪
		boolean placed = false;
		for (int attempt = 0; attempt < 16 && !placed; attempt++) {
			double angle = RANDOM.nextDouble() * Math.PI * 2.0;
			double distance = kind == Kind.TWITCH
					? 5.0 + RANDOM.nextDouble() * 7.0
					: 9.0 + RANDOM.nextDouble() * 8.0;
			double x = client.player.getX() + Math.cos(angle) * distance;
			double z = client.player.getZ() + Math.sin(angle) * distance;
			double y = findGroundY(client, x, client.player.getY(), z);
			if (Double.isNaN(y)) {
				continue;
			}
			entity.setPosition(x, y, z);
			if (!client.world.isSpaceEmpty(entity)) {
				continue;
			}
			yaw = (float) (Math.toDegrees(Math.atan2(client.player.getX() - x, client.player.getZ() - z)));
			placed = true;
		}
		if (!placed) {
			return;
		}

		entity.setYaw(yaw);
		entity.setPitch(0.0f);
		entity.setHeadYaw(yaw);
		if (entity instanceof LivingEntity living) {
			living.bodyYaw = yaw;
		}
		if (entity instanceof MobEntity mob) {
			mob.setAiDisabled(true);
			mob.setSilent(true);
		}
		int life = kind == Kind.TWITCH ? 90 + RANDOM.nextInt(90) : 120 + RANDOM.nextInt(120);
		FAKES.add(new Fake(entity, kind, life));
	}

	/**
	 * 造一个"看着像玩家"的客户端虚影。
	 * 必须用 OtherClientPlayerEntity：原版 PlayerEntityRenderer 只认 AbstractClientPlayerEntity，
	 * 拿 EntityType.PLAYER 直接 create 出来的 PlayerEntity 渲染时会强转失败（被 render 的 try/catch 吞掉，等于隐身）。
	 * 皮肤取不到就退回默认皮肤，不会报错；真出异常时返回 null，由调用方退回普通怪物。
	 */
	private static Entity createGhostPlayer(MinecraftClient client) {
		try {
			ClientWorld world = client.world;
			if (world == null) {
				return null;
			}
			String name = GHOST_NAMES[RANDOM.nextInt(GHOST_NAMES.length)];
			GameProfile profile = new GameProfile(UUID.randomUUID(), name);
			OtherClientPlayerEntity ghost = new OtherClientPlayerEntity(world, profile);
			ghost.setSilent(true);
			return ghost;
		} catch (RuntimeException e) {
			return null;
		}
	}

	/**
	 * 在 (x, z) 附近找一处可站立的地面高度：从玩家高度上下各扫 4 格，
	 * 要求该处脚下是实心方块、本身是空的。
	 * 找不到返回 NaN。
	 */
	private static double findGroundY(MinecraftClient client, double x, double baseY, double z) {
		BlockPos.Mutable pos = new BlockPos.Mutable();
		for (int dy = 4; dy >= -4; dy--) {
			int y = (int) Math.floor(baseY) + dy;
			pos.set(x, y, z);
			// 站立点必须是空的可通行空间
			if (!client.world.getBlockState(pos).getCollisionShape(client.world, pos).isEmpty()) {
				continue;
			}
			pos.set(x, y + 1, z);
			if (!client.world.getBlockState(pos).getCollisionShape(client.world, pos).isEmpty()) {
				continue;
			}
			pos.set(x, y - 1, z);
			if (client.world.getBlockState(pos).getCollisionShape(client.world, pos).isEmpty()) {
				continue;
			}
			return y;
		}
		return Double.NaN;
	}

	/** 在实体渲染之后画出虚影 */
	public static void render(WorldRenderContext context) {
		if (FAKES.isEmpty()) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
		MatrixStack matrices = context.matrixStack();
		VertexConsumerProvider consumers = context.consumers();
		Vec3d camera = context.camera().getPos();

		for (Fake fake : FAKES) {
			Entity entity = fake.entity;
			try {
				dispatcher.configure(context.world(), context.camera(), entity);
				matrices.push();
				matrices.translate(entity.getX() - camera.x, entity.getY() - camera.y, entity.getZ() - camera.z);
				if (fake.kind == Kind.TWITCH) {
					// 站着抽搐：脚下不离地，只做几厘米的轻微上下抖 + 抖动缩放，
					// 看起来像整个人在痉挛，而不是被放倒
					float bob = (float) Math.abs(Math.sin(fake.phase * 1.9)) * 0.035f;
					matrices.translate(0.0, bob, 0.0);
					float shiver = 1.0f + (float) Math.sin(fake.phase * 2.7) * 0.02f;
					matrices.scale(shiver, 1.0f, shiver);
				}
				// 0xF000F0 = 最亮的打包光照，保证虚影在任何黑暗处都能被看清
				dispatcher.render(entity, 0.0, 0.0, 0.0, entity.getYaw(), context.tickDelta(),
						matrices, consumers, 0xF000F0);
				matrices.pop();
			} catch (RuntimeException ignored) {
				// 某个实体的渲染器不兼容时不至于拖垮整个渲染循环
			}
		}
	}
}
