package dev.shinigami.zero.combat;

import dev.shinigami.zero.core.InputState;
import dev.shinigami.zero.data.Config;
import dev.shinigami.zero.data.StylePolicy;
import dev.shinigami.zero.util.MathUtil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Reach-aware, terrain-aware movement: leave the opponent's actual attack volume,
 * then strafe. Safe-step scoring prefers strafing, never backwards-only, and
 * rejects water/lava, walls, and off-ground suicide steps.
 */
public final class DodgePlanner {
	private static final double STEP = 0.65;
	private static final double[][] DIRS = new double[8][];
	static {
		for (int i = 0; i < 8; i++) {
			double a = Math.toRadians(i * 45.0);
			DIRS[i] = new double[]{Math.cos(a), Math.sin(a)};
		}
	}

	public String reason = "idle";

	public void plan(LocalPlayer player, LivingEntity target, Vec3 chasePoint, List<ThreatModel.Threat> threats,
					 StylePolicy policy, Config config, int tick, InputState out) {
		out.clear();
		reason = "idle";
		double px = player.getX();
		double pz = player.getZ();
		double desiredX = 0.0;
		double desiredZ = 0.0;
		double danger = 0.0;
		double strafeSign = policy.strafeBias() < -0.15f ? -1.0
			: policy.strafeBias() > 0.15f ? 1.0
			: (Math.floorMod(tick / 20, 2) == 0 ? 1.0 : -1.0);

		if (config.dodge) {
			for (ThreatModel.Threat threat : threats) {
				if (threat.distance > 10.0) continue;
				// The locked opponent is only a threat while actually swinging.
				// Otherwise the guard would flee from the very thing it was told to kill.
				if (threat.entity == target && threat.kind != ThreatModel.Kind.MACE
					&& !(threat.entity instanceof LivingEntity living && living.swinging)) continue;
				double reach = Math.max(2.0, threat.reach);
				if (threat.distance > reach + 3.5) continue;
				Vec3 from = threat.entity.position();
				double ax = px - from.x;
				double az = pz - from.z;
				double len = Math.hypot(ax, az);
				if (len < 0.25) {
					ax = -Math.sin(Math.toRadians(player.getYRot()));
					az = Math.cos(Math.toRadians(player.getYRot()));
					len = 1.0;
				}
				ax /= len;
				az /= len;
				double urgency = threat.imminent() ? 1.9 : 1.0;
				double weight = urgency * (1.0 - MathUtil.clamp((threat.distance - reach) / 5.0, 0.0, 1.0));
				if (weight <= 0.0) continue;
				danger += weight;
				desiredX += ax * weight;
				desiredZ += az * weight;
				// Step off the attack line, not just backwards into a corner.
				desiredX += -az * strafeSign * weight * 1.15;
				desiredZ += ax * strafeSign * weight * 1.15;
				reason = threat.kind + " " + threat.entity.getName().getString();
			}
		}

		boolean chasing = false;
		if (target != null && chasePoint != null) {
			double distance = player.distanceTo(target);
			double preferred = Math.min(2.95, policy.preferredRange());
			if (danger < 0.05) {
				if (distance > preferred + 0.25 || !target.isAlive()) {
					Vec3 toward = chasePoint.subtract(player.position());
					double len = Math.hypot(toward.x, toward.z);
					if (len > 0.001) {
						desiredX += toward.x / len;
						desiredZ += toward.z / len;
						reason = "chase";
						chasing = true;
					}
				} else {
					// In range: circle instead of standing still. Learned aggression raises pressure.
					double dx = target.getX() - px;
					double dz = target.getZ() - pz;
					double len = Math.max(0.001, Math.hypot(dx, dz));
					double pressure = 0.55 + 0.45 * policy.aggression();
					desiredX += (-dz / len) * strafeSign * pressure;
					desiredZ += (dx / len) * strafeSign * pressure;
					reason = "pressure";
				}
			} else if (danger > 0.2 && target.isAlive() && distance < preferred) {
				// If we are already in range during a dodge, keep some pressure toward the target.
				Vec3 toward = target.position().subtract(player.position());
				double len = Math.max(0.001, Math.hypot(toward.x, toward.z));
				desiredX += toward.x / len * 0.25;
				desiredZ += toward.z / len * 0.25;
			}
		}

		if (Math.hypot(desiredX, desiredZ) < 0.01) {
			if (!threats.isEmpty() && config.dodge) {
				desiredX = -Math.sin(Math.toRadians(player.getYRot()));
				desiredZ = Math.cos(Math.toRadians(player.getYRot()));
				reason = "back off";
			} else {
				return;
			}
		}

		double[] safe = safeDirection(player, desiredX, desiredZ);
		if (safe == null) {
			reason = "no safe step";
			return;
		}
		desiredX = safe[0];
		desiredZ = safe[1];

		double yaw = Math.toRadians(player.getYRot());
		double forwardX = -Math.sin(yaw);
		double forwardZ = Math.cos(yaw);
		double leftX = Math.cos(yaw);
		double leftZ = Math.sin(yaw);
		double forward = desiredX * forwardX + desiredZ * forwardZ;
		double left = desiredX * leftX + desiredZ * leftZ;
		double len = Math.max(0.001, Math.hypot(desiredX, desiredZ));
		forward /= len;
		left /= len;

		if (forward > 0.22) out.forward = true;
		else if (forward < -0.22) out.backward = true;
		if (left > 0.22) out.left = true;
		else if (left < -0.22) out.right = true;

		// Sprint while closing distance; stop sprinting in range so crits/knockback are clean.
		out.sprint = chasing && player.getFoodData().getFoodLevel() > 6 && !player.isBlocking();
		out.jump = config.dodge && player.onGround() && !player.isUsingItem()
			&& ((danger > 1.2 && Math.floorMod(tick, 9) == 0));
	}

	/** Picks a safe 8-way direction; prefers alignment and strafe over walking backwards. */
	private static double[] safeDirection(LocalPlayer player, double desiredX, double desiredZ) {
		double len = Math.max(0.001, Math.hypot(desiredX, desiredZ));
		double px = desiredX / len;
		double pz = desiredZ / len;
		double bestScore = -Double.MAX_VALUE;
		double[] best = null;
		for (double[] dir : DIRS) {
			if (!safeStep(player, dir[0], dir[1])) continue;
			double score = px * dir[0] + pz * dir[1];
			// Slight preference for strafe over pure reverse when scores are close.
			if (Math.abs(score) < 0.01 && (dir[0] != 0.0 || dir[1] != 0.0)) score += 0.001;
			if (score > bestScore) {
				bestScore = score;
				best = dir;
			}
		}
		return best;
	}

	private static boolean safeStep(LocalPlayer player, double dx, double dz) {
		Level level = player.level();
		double sx = player.getX() + dx * STEP;
		double sz = player.getZ() + dz * STEP;
		AABB moved = player.getBoundingBox().move(dx * STEP, 0.0, dz * STEP);
		if (!level.noCollision(player, moved)) return false;
		BlockPos feet = BlockPos.containing(sx, player.getY() + 0.05, sz);
		if (liquid(level.getBlockState(feet)) || liquid(level.getBlockState(feet.above()))) return false;
		if (level.getBlockState(feet.below()).getFluidState().is(FluidTags.LAVA)) return false;
		// Don't step into water just because nothing blocks horizontally.
		if (!player.isInWater() && level.getBlockState(feet).getFluidState().is(FluidTags.WATER)) return false;
		return true;
	}

	private static boolean liquid(BlockState state) {
		return state != null && !state.getFluidState().isEmpty();
	}
}
