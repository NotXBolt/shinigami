package dev.shinigami.zero.learn;

import dev.shinigami.zero.data.DataStore;
import dev.shinigami.zero.data.PlayerProfile;
import dev.shinigami.zero.data.Style;
import dev.shinigami.zero.util.MathUtil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Observes the locked player every tick and only asks the style library to learn
 * at the moment of an attack windup. Movement alone never creates a style.
 */
public final class Observer {
	private final DataStore data;
	private UUID targetId;
	private PlayerProfile profile;
	private Style style;
	private final float[] windup = new float[Style.FEATURES];
	private boolean primed;
	private double lastDistance = -1.0;
	private boolean lastSwinging;
	private int lastSwingTick = -1000;
	private int tick;
	private int action = Style.HOLD;
	private int windupTicks;
	private final int[] swingTicks = new int[8];
	private int swingIndex;
	private int combo;

	public Observer(DataStore data) {
		this.data = data;
	}

	public Style observe(LocalPlayer player, LivingEntity target, String learnMode) {
		if (!(target instanceof Player opponent)) {
			reset();
			return null;
		}
		tick++;
		if (targetId == null || !targetId.equals(opponent.getUUID())) {
			targetId = opponent.getUUID();
			profile = data.profile(opponent);
			profile.encounters++;
			style = null;
			clearObservation();
			lastSwinging = opponent.swinging;
		}
		if (profile == null) profile = data.profile(opponent);

		double distance = player.distanceTo(opponent);
		float[] current = features(player, opponent, distance);
		if (!primed) {
			System.arraycopy(current, 0, windup, 0, Style.FEATURES);
			primed = true;
		} else {
			blend(windup, current, 0.35f);
		}
		if (windupTicks < 10) windupTicks++;

		// One swing is one observation. A held or multi-tick swing must not create
		// duplicate styles or inflate sightings.
		boolean swingStarted = opponent.swinging && !lastSwinging;
		lastSwinging = opponent.swinging;
		if (swingStarted) {
			action = action(current, distance, opponent);
			int interval = lastSwingTick < 0 ? 0 : tick - lastSwingTick;
			if (interval > 0) profile.recordSwing(interval);
			lastSwingTick = tick;
			profile.attacks++;
			recordCombo();
			style = data.styles.observeAttack(profile, windup, action, learnMode);
			// The next windup starts now; old pre-swing movement must not bleed into it.
			System.arraycopy(current, 0, windup, 0, Style.FEATURES);
			windupTicks = 1;
		}
		lastDistance = distance;
		profile.observations++;
		return style;
	}

	private float[] features(LocalPlayer player, Player target, double distance) {
		float[] f = new float[Style.FEATURES];
		f[0] = (float) MathUtil.clamp(distance / 4.0, 0.0, 1.0);
		double delta = lastDistance < 0.0 ? 0.0 : lastDistance - distance;
		f[1] = MathUtil.clamp((float) (delta * 4.0), -1.0f, 1.0f);

		Vec3 toTarget = target.position().subtract(player.position());
		double len = Math.max(0.001, Math.hypot(toTarget.x, toTarget.z));
		double rightX = -toTarget.z / len;
		double rightZ = toTarget.x / len;
		Vec3 vel = target.getDeltaMovement();
		double side = vel.x * rightX + vel.z * rightZ;
		f[2] = MathUtil.clamp((float) (side * 4.0), -1.0f, 1.0f);
		f[3] = target.onGround() ? 0.0f : (vel.y > 0.0 ? 1.0f : 0.4f);
		f[4] = target.isSprinting() ? 1.0f : 0.0f;
		f[5] = target.isBlocking() ? 1.0f : 0.0f;
		f[6] = target.isUsingItem() && !target.isBlocking() ? 1.0f : 0.0f;

		float interval = profile == null ? 14.0f : profile.predictedInterval();
		f[7] = MathUtil.clamp(1.0f - (interval - 4.0f) / 30.0f, 0.0f, 1.0f);
		f[8] = 1.0f - MathUtil.clamp(target.getHealth() / Math.max(1.0f, target.getMaxHealth()), 0.0f, 1.0f);

		Vec3 look = target.getLookAngle();
		Vec3 toward = player.position().subtract(target.position());
		double towardLen = Math.max(0.001, toward.length());
		double facing = (look.x * toward.x + look.y * toward.y + look.z * toward.z) / towardLen;
		f[9] = facing > 0.55 ? 1.0f : 0.0f;
		f[10] = MathUtil.clamp((Math.max(0.0f, f[1]) + f[7] + combo * 0.15f) / 1.5f, 0.0f, 1.0f);
		f[11] = MathUtil.clamp(combo / 4.0f, 0.0f, 1.0f);
		return f;
	}

	private int action(float[] f, double distance, Player target) {
		if (target.swinging && !lastSwinging) return Style.ATTACK;
		if (f[5] > 0.5f) return Style.SHIELD;
		if (f[6] > 0.5f) return Style.EAT;
		if (f[3] > 0.8f) return Style.JUMP;
		if (f[1] > 0.25f) return f[4] > 0.5f ? Style.SPRINT_APPROACH : Style.APPROACH;
		if (f[1] < -0.25f) return Style.RETREAT;
		if (f[2] > 0.20f) return Style.STRAFE_LEFT;
		if (f[2] < -0.20f) return Style.STRAFE_RIGHT;
		return Style.HOLD;
	}

	private void recordCombo() {
		swingTicks[swingIndex] = tick;
		swingIndex = (swingIndex + 1) % swingTicks.length;
		int count = 0;
		for (int swingTick : swingTicks) {
			if (tick - swingTick <= 30) count++;
		}
		combo = count;
	}

	private static void blend(float[] into, float[] from, float alpha) {
		for (int i = 0; i < Style.FEATURES; i++) {
			into[i] += (from[i] - into[i]) * alpha;
		}
	}

	private void clearObservation() {
		primed = false;
		lastDistance = -1.0;
		lastSwinging = false;
		lastSwingTick = -1000;
		combo = 0;
		windupTicks = 0;
		java.util.Arrays.fill(swingTicks, -1000);
	}

	public void reset() {
		targetId = null;
		profile = null;
		style = null;
		primed = false;
	}

	public Style style() {
		return style;
	}

	public PlayerProfile profile() {
		return profile;
	}

	public String actionName() {
		return Style.ACTION_NAMES[Math.floorMod(action, Style.ACTIONS)];
	}

	public int windupTicks() {
		return windupTicks;
	}

	public boolean hasProfile() {
		return profile != null;
	}
}
