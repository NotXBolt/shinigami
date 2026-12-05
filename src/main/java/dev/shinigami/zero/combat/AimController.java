package dev.shinigami.zero.combat;

import dev.shinigami.zero.util.MathUtil;
import dev.shinigami.zero.world.Visibility;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Visible player rotation only. No silent aim, no rotation spoofing. */
public final class AimController {
	private static final float MAX_YAW_STEP = 45.0f;
	private static final float MAX_PITCH_STEP = 32.0f;

	public boolean aim(LocalPlayer player, LivingEntity target, WeaponProfile weapon, boolean allowed) {
		if (!allowed || target == null) return false;
		if (!Visibility.canSee(player, target)) return false;
		AABB box = target.getBoundingBox();
		Vec3 velocity = target.getDeltaMovement();
		double x = box.getCenter().x + velocity.x * 0.35;
		double y = box.minY + box.getYsize() * weapon.aimHeight + velocity.y * 0.20;
		double z = box.getCenter().z + velocity.z * 0.35;
		Vec3 eye = player.getEyePosition();
		double dx = x - eye.x;
		double dy = y - eye.y;
		double dz = z - eye.z;
		float wantYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
		float wantPitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.max(0.001, Math.hypot(dx, dz)))));
		wantPitch = MathUtil.clamp(wantPitch, -90.0f, 90.0f);
		float yaw = MathUtil.approachAngle(player.getYRot(), wantYaw, MAX_YAW_STEP);
		float pitch = MathUtil.approach(player.getXRot(), wantPitch, MAX_PITCH_STEP);
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.setYHeadRot(yaw);
		return true;
	}

	public boolean aligned(LocalPlayer player, LivingEntity target, WeaponProfile weapon) {
		if (target == null) return false;
		try {
			var hit = target.getBoundingBox().getCenter();
			Vec3 eye = player.getEyePosition();
			double dx = hit.x - eye.x;
			double dz = hit.z - eye.z;
			float want = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
			return Math.abs(MathUtil.angleDiff(player.getYRot(), want)) < 35.0f;
		} catch (Exception ignored) {
			return false;
		}
	}
}
