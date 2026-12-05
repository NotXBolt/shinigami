package dev.shinigami.zero.combat;

import dev.shinigami.zero.util.MathUtil;
import dev.shinigami.zero.world.WorldSnapshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 360-degree threat awareness. Ranged targets are still only acquired through LOS.
 * Reach comes from the attacker's real interaction range, so spears are respected.
 */
public final class ThreatModel {
	public enum Kind {
		MELEE, SPEAR, MACE, PROJECTILE, EXPLOSION
	}

	public static final class Threat {
		public final Entity entity;
		public final Kind kind;
		public final double distance;
		public final double reach;
		public final int ticksToImpact;
		public final double danger;

		Threat(Entity entity, Kind kind, double distance, double reach, int ticksToImpact, double danger) {
			this.entity = entity;
			this.kind = kind;
			this.distance = distance;
			this.reach = reach;
			this.ticksToImpact = ticksToImpact;
			this.danger = danger;
		}

		public boolean imminent() {
			return ticksToImpact <= 2;
		}
	}

	private static final Comparator<Threat> BY_DANGER = Comparator.comparingDouble((Threat t) -> t.danger).reversed();
	private final List<Threat> threats = new ArrayList<>(16);

	public void update(WorldSnapshot snapshot, LocalPlayer player) {
		threats.clear();
		for (Entity entity : snapshot.all()) {
			if (entity == player || !entity.isAlive()) continue;
			if (entity instanceof Projectile projectile) {
				addProjectile(projectile, player);
			} else if (entity instanceof PrimedTnt tnt) {
				addTnt(tnt, player);
			} else if (entity instanceof LivingEntity living && WorldSnapshot.isThreat(living)) {
				addMelee(living, player);
			}
		}
		threats.sort(BY_DANGER);
	}

	private void addMelee(LivingEntity attacker, LocalPlayer player) {
		double distance = attacker.distanceTo(player);
		double reach = attacker instanceof Player p ? p.entityInteractionRange() : 3.0;
		boolean isPlayer = attacker instanceof Player;

		// A falling mace is a vertical threat: centre distance can be huge while the
		// landing point is right on top of us. Check it before the distance cut.
		if (isPlayer && isMace(attacker) && !attacker.onGround() && attacker.getDeltaMovement().y < -0.05) {
			double horizontal = Math.hypot(attacker.getX() - player.getX(), attacker.getZ() - player.getZ());
			if (horizontal <= 4.5) {
				int ticks = (int) MathUtil.clamp(
					Math.ceil((attacker.getY() - player.getY()) / Math.max(0.08, -attacker.getDeltaMovement().y)), 1, 20);
				double danger = 1.0 + (1.0 - MathUtil.clamp(horizontal / 4.5, 0.0, 1.0));
				threats.add(new Threat(attacker, Kind.MACE, distance, reach, ticks, danger));
				return;
			}
		}

		if (distance > reach + 5.0) return;
		boolean aggressive = player.getLastHurtByMob() == attacker
			|| (attacker instanceof Mob mob && mob.getTarget() == player)
			|| (isPlayer && facing(attacker, player))
			|| distance <= reach + 0.75;
		if (!aggressive && distance > 6.0) return;
		if (distance > reach + 2.5) return;
		Kind kind = attacker instanceof Player p && isSpear(p) ? Kind.SPEAR : Kind.MELEE;
		int ticks = attacker.swinging ? 0 : (distance <= reach ? 2 : 5);
		double proximity = 1.0 - MathUtil.clamp((distance - reach) / 3.0, 0.0, 1.0);
		double danger = proximity * (aggressive ? 1.0 : 0.45) + (attacker.swinging ? 0.6 : 0.0);
		threats.add(new Threat(attacker, kind, distance, reach, ticks, danger));
	}

	private void addProjectile(Projectile projectile, LocalPlayer player) {
		if (projectile.getOwner() == player) return;
		if (projectile.position().distanceToSqr(player.position()) > 24.0 * 24.0) return;
		Vec3 velocity = projectile.getDeltaMovement();
		if (velocity.lengthSqr() < 0.02) return;
		Vec3 center = player.getBoundingBox().getCenter();
		double closest = Double.MAX_VALUE;
		int hitTick = 12;
		for (int i = 1; i <= 12; i++) {
			Vec3 point = projectile.position().add(velocity.scale(i));
			double d = player.getBoundingBox().inflate(0.35).distanceToSqr(point);
			if (d < closest) {
				closest = d;
				hitTick = i;
			}
		}
		if (closest > 1.7 * 1.7) return;
		double danger = 0.8 + (1.0 - MathUtil.clamp(closest / 2.0, 0.0, 1.0));
		threats.add(new Threat(projectile, Kind.PROJECTILE, Math.sqrt(closest), 0.0, hitTick, danger));
	}

	private void addTnt(PrimedTnt tnt, LocalPlayer player) {
		double distance = tnt.distanceTo(player);
		if (distance > 8.0) return;
		if (tnt.getFuse() > 30) return;
		double danger = 1.5 - MathUtil.clamp(distance / 8.0, 0.0, 1.0);
		threats.add(new Threat(tnt, Kind.EXPLOSION, distance, 0.0, tnt.getFuse(), danger));
	}

	private static boolean facing(Entity entity, LocalPlayer player) {
		Vec3 look = entity.getLookAngle();
		Vec3 to = player.position().subtract(entity.position());
		double len = Math.max(0.001, to.length());
		return (look.x * to.x + look.y * to.y + look.z * to.z) / len > 0.45;
	}

	private static boolean isMace(LivingEntity entity) {
		String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(entity.getMainHandItem().getItem()).getPath();
		return path.equals("mace") || path.endsWith("_mace");
	}

	private static boolean isSpear(LivingEntity entity) {
		String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(entity.getMainHandItem().getItem()).getPath();
		return path.equals("spear") || path.endsWith("_spear");
	}

	public List<Threat> all() {
		return threats;
	}

	public Threat biggest() {
		return threats.isEmpty() ? null : threats.get(0);
	}

	public boolean imminent() {
		for (Threat threat : threats) {
			if (threat.imminent()) return true;
		}
		return false;
	}

	public double maxDanger() {
		return threats.isEmpty() ? 0.0 : threats.get(0).danger;
	}

	public int count() {
		return threats.size();
	}
}
