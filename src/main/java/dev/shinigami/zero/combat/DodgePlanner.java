package dev.shinigami.zero.combat;

import dev.shinigami.zero.core.InputState;
import dev.shinigami.zero.data.Config;
import dev.shinigami.zero.data.StylePolicy;
import dev.shinigami.zero.util.MathUtil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Reach-aware movement: leave the opponent's actual attack volume, then counter. */
public final class DodgePlanner {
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
				double urgency = threat.imminent() ? 1.7 : 1.0;
				double weight = urgency * (1.0 - MathUtil.clamp((threat.distance - reach) / 5.0, 0.0, 1.0));
				if (weight <= 0.0) continue;
				danger += weight;
				desiredX += ax * weight;
				desiredZ += az * weight;
				// Step off the attack line, not just backwards into a corner.
				desiredX += -az * strafeSign * weight * 0.9;
				desiredZ += ax * strafeSign * weight * 0.9;
				reason = threat.kind + " " + threat.entity.getName().getString();
			}
		}

		boolean chasing = false;
		if (target != null && chasePoint != null) {
			double distance = player.distanceTo(target);
			if (danger < 0.05) {
				double preferred = Math.min(2.95, policy.preferredRange());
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
					// In range: circle instead of standing still.
					double dx = target.getX() - px;
					double dz = target.getZ() - pz;
					double len = Math.max(0.001, Math.hypot(dx, dz));
					desiredX += (-dz / len) * strafeSign * 0.65;
					desiredZ += (dx / len) * strafeSign * 0.65;
					reason = "pressure";
				}
			} else if (danger > 0.2 && target.isAlive() && player.distanceTo(target) < policy.preferredRange()) {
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

		out.sprint = (chasing || danger > 0.4) && player.getFoodData().getFoodLevel() > 6;
		out.jump = config.dodge && danger > 1.2 && player.onGround() && !player.isUsingItem()
			&& Math.floorMod(tick, 9) == 0;
	}
}
