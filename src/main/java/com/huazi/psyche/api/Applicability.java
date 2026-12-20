package com.huazi.psyche.api;

import java.util.Set;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

/**
 * 疾病"谁可能得"。三个字段都是并集筛选：
 * 先排除 excluded，再要求命中 entityTypes 或 entityTags 之一（为空则视为不限制）。
 *
 * 空 applicability = 所有生物都可能患病（含玩家、动物、怪物、村民）。
 */
public class Applicability {
	private final Set<Identifier> entityTypes;
	private final Set<Identifier> entityTags;
	private final Set<Identifier> excludedTypes;

	public Applicability(Set<Identifier> entityTypes, Set<Identifier> entityTags, Set<Identifier> excludedTypes) {
		this.entityTypes = entityTypes;
		this.entityTags = entityTags;
		this.excludedTypes = excludedTypes;
	}

	public boolean matches(LivingEntity entity) {
		EntityType<?> type = entity.getType();
		Identifier typeId = Registries.ENTITY_TYPE.getId(type);

		if (excludedTypes.contains(typeId)) {
			return false;
		}
		if (entityTypes.isEmpty() && entityTags.isEmpty()) {
			return true;
		}
		if (entityTypes.contains(typeId)) {
			return true;
		}
		for (Identifier tagId : entityTags) {
			TagKey<EntityType<?>> tag = TagKey.of(RegistryKeys.ENTITY_TYPE, tagId);
			if (type.isIn(tag)) {
				return true;
			}
		}
		return false;
	}

	public Set<Identifier> getEntityTypes() {
		return entityTypes;
	}

	public Set<Identifier> getEntityTags() {
		return entityTags;
	}

	public Set<Identifier> getExcludedTypes() {
		return excludedTypes;
	}
}
