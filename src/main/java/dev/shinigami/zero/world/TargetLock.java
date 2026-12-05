package dev.shinigami.zero.world;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Keeps the instructed target, and only that target, until it dies or leaves. */
public final class TargetLock {
	private TargetSpec spec;
	private LivingEntity target;
	private UUID targetId;
	private Vec3 lastPos = Vec3.ZERO;
	private int lastSeenTick;
	private int lostTicks;
	private int killTick;
	private String status = "IDLE";
	private String lastKill = "";

	public void setSpec(TargetSpec spec) {
		this.spec = spec;
		this.target = null;
		this.targetId = null;
		this.lostTicks = 0;
		this.status = spec == null ? "IDLE" : "SEARCHING";
	}

	public void clear() {
		spec = null;
		target = null;
		targetId = null;
		lostTicks = 0;
		status = "IDLE";
	}

	public void tick(WorldSnapshot snapshot, LocalPlayer player, int tick) {
		if (spec == null) {
			target = null;
			status = "IDLE";
			return;
		}
		if (target != null) {
			if (!Visibility.validTarget(target, player)) {
				boolean dead = !target.isAlive();
				boolean removed = target.isRemoved();
				if (dead) {
					lastKill = target.getName().getString();
					killTick = tick;
					target = null;
					targetId = null;
					status = "KILL CONFIRMED";
					if (spec instanceof TargetSpec.PlayerTarget) spec = null;
				} else if (removed) {
					// Logout or despawn is not a kill, and must never be reported as one.
					target = null;
					targetId = null;
					status = "TARGET LEFT";
					if (spec instanceof TargetSpec.PlayerTarget) spec = null;
				} else {
					target = null;
					targetId = null;
					lostTicks++;
					status = "SEARCHING";
				}
			} else {
				if (Visibility.canSee(player, target)) {
					lastPos = target.position();
					lastSeenTick = tick;
					status = "LOCKED";
				} else {
					status = "CHASING";
				}
				lostTicks = 0;
			}
		}
		if (target == null && spec != null) {
			target = acquire(snapshot, player);
			if (target != null) {
				targetId = target.getUUID();
				lastPos = target.position();
				lastSeenTick = tick;
				lostTicks = 0;
				status = "LOCKED";
			} else if (lostTicks > 600) {
				status = "LOST";
			} else if (spec instanceof TargetSpec.PlayerTarget) {
				status = "NO LINE OF SIGHT";
			} else {
				status = "SEARCHING";
			}
		}
	}

	private LivingEntity acquire(WorldSnapshot snapshot, LocalPlayer player) {
		if (spec instanceof TargetSpec.PlayerTarget wanted) {
			LivingEntity found = snapshot.findPlayer(wanted.name());
			return found != null && Visibility.canSee(player, found) ? found : null;
		}
		if (spec instanceof TargetSpec.MobTarget wanted) {
			return snapshot.nearestOfType(wanted.type(), player);
		}
		if (spec instanceof TargetSpec.NearestTarget) {
			return snapshot.nearestVisibleThreat(player);
		}
		if (spec instanceof TargetSpec.DefendTarget) {
			return snapshot.nearestVisibleAttacker(player);
		}
		return null;
	}

	public TargetSpec spec() {
		return spec;
	}

	public LivingEntity target() {
		return target;
	}

	public UUID targetId() {
		return targetId;
	}

	public Vec3 lastPos() {
		return lastPos;
	}

	public int lastSeenTick() {
		return lastSeenTick;
	}

	public String status() {
		return status;
	}

	public String lastKill() {
		return lastKill;
	}

	/** Consumes a kill event so a later encounter cannot log it twice. */
	public void clearKill() {
		lastKill = "";
	}

	public int killTick() {
		return killTick;
	}

	public boolean hasTarget() {
		return target != null;
	}

	public double distanceTo(LocalPlayer player) {
		return target == null ? -1.0 : target.distanceTo(player);
	}
}
