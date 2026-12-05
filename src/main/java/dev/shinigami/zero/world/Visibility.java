package dev.shinigami.zero.world;

import dev.shinigami.zero.util.MathUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Line-of-sight is a target gate, not a perception limit. Entities are detected in a
 * 64-block scan; only entities with a clear ray to a hitbox sample may be acquired.
 */
public final class Visibility {
	private Visibility() {
	}

	public static boolean canSee(Player viewer, Entity target) {
		if (viewer == null || target == null || target.level() != viewer.level()) return false;
		if (viewer.hasLineOfSight(target)) return true;
		Vec3 eye = viewer.getEyePosition();
		AABB box = target.getBoundingBox();
		if (box.distanceToSqr(eye) > 64.0 * 64.0) return false;
		// Eye, chest and feet: a low mob can be visible even when its eye line is blocked.
		if (sample(viewer, eye, box, box.minY + box.getYsize() * 0.85)) return true;
		if (sample(viewer, eye, box, box.minY + box.getYsize() * 0.50)) return true;
		return sample(viewer, eye, box, box.minY + 0.20);
	}

	private static boolean sample(Player viewer, Vec3 eye, AABB box, double y) {
		Vec3 point = new Vec3(
			MathUtil.clamp(eye.x, box.minX, box.maxX),
			MathUtil.clamp(y, box.minY, box.maxY),
			MathUtil.clamp(eye.z, box.minZ, box.maxZ)
		);
		HitResult hit = viewer.level().clip(new ClipContext(eye, point,
			ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
		return hit.getType() == HitResult.Type.MISS;
	}

	public static boolean validTarget(LivingEntity target, Player viewer) {
		return target != null && target != viewer && target.isAlive() && !target.isRemoved()
			&& target.level() == viewer.level();
	}
}
