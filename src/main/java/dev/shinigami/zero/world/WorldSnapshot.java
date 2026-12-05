package dev.shinigami.zero.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Exactly one entity scan per client tick. Everyone else reads this snapshot. */
public final class WorldSnapshot {
	public static final double SCAN_RADIUS = 64.0;
	private final List<Entity> entities = new ArrayList<>(128);

	public void scan(Minecraft mc) {
		entities.clear();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) return;
		AABB box = player.getBoundingBox().inflate(SCAN_RADIUS, SCAN_RADIUS, SCAN_RADIUS);
		entities.addAll(mc.level.getEntities(player, box,
			e -> e != player && e.isAlive() && !e.isRemoved()
				&& !(e instanceof Player p && p.isSpectator())));
	}

	public List<Entity> all() {
		return entities;
	}

	public LivingEntity findPlayer(String name) {
		for (Entity entity : entities) {
			if (!(entity instanceof Player player)) continue;
			if (nameMatches(player, name)) return player;
		}
		return null;
	}

	private static boolean nameMatches(Player player, String name) {
		if (name == null || name.isBlank()) return false;
		if (player.getName().getString().equalsIgnoreCase(name)) return true;
		try {
			return player.getDisplayName().getString().equalsIgnoreCase(name);
		} catch (Exception ignored) {
			return false;
		}
	}

	public LivingEntity nearestOfType(EntityType<?> type, LocalPlayer viewer) {
		LivingEntity best = null;
		double bestDistance = Double.MAX_VALUE;
		for (Entity entity : entities) {
			if (!(entity instanceof LivingEntity living) || living.getType() != type) continue;
			if (!Visibility.validTarget(living, viewer) || !Visibility.canSee(viewer, living)) continue;
			double d = living.distanceToSqr(viewer);
			if (d < bestDistance) {
				bestDistance = d;
				best = living;
			}
		}
		return best;
	}

	public LivingEntity nearestVisibleThreat(LocalPlayer viewer) {
		LivingEntity best = null;
		double bestDistance = Double.MAX_VALUE;
		for (Entity entity : entities) {
			if (!(entity instanceof LivingEntity living) || !isThreat(living)) continue;
			if (!Visibility.validTarget(living, viewer) || !Visibility.canSee(viewer, living)) continue;
			double d = living.distanceToSqr(viewer);
			if (d < bestDistance) {
				bestDistance = d;
				best = living;
			}
		}
		return best;
	}

	public LivingEntity nearestVisibleAttacker(LocalPlayer viewer) {
		LivingEntity hurtBy = viewer.getLastHurtByMob();
		int hurtAge = viewer.tickCount - viewer.getLastHurtByMobTimestamp();
		if (hurtBy != null && hurtAge <= 100 && Visibility.validTarget(hurtBy, viewer)
			&& Visibility.canSee(viewer, hurtBy)) {
			return hurtBy;
		}
		LivingEntity best = null;
		double bestDistance = Double.MAX_VALUE;
		for (Entity entity : entities) {
			if (!(entity instanceof LivingEntity living) || !isHostile(living)) continue;
			if (!Visibility.validTarget(living, viewer) || !Visibility.canSee(viewer, living)) continue;
			boolean attacking = living == hurtBy
				|| (living instanceof Mob mob && mob.getTarget() == viewer);
			if (!attacking) continue;
			double d = living.distanceToSqr(viewer);
			if (d < bestDistance) {
				bestDistance = d;
				best = living;
			}
		}
		return best;
	}

	public static boolean isThreat(LivingEntity entity) {
		if (entity instanceof Player player) return !player.isCreative() && !player.isSpectator();
		return entity instanceof Enemy;
	}

	public static boolean isHostile(LivingEntity entity) {
		return entity instanceof Enemy;
	}

	public Entity entityById(int id) {
		for (Entity entity : entities) {
			if (entity.getId() == id) return entity;
		}
		return null;
	}
}
