package dev.shinigami.zero.world;

import dev.shinigami.zero.data.StylePolicy;

/** Per-target-type policy. The commanded target is never silently changed; only preferences differ. */
public enum TargetPolicy {
	/** One exact player; chase last-seen, need LOS to hit, never switch. */
	PLAYER(2.72, 0.58f, 0.22f, 0.55f),
	/** Exact mob type; clear visible ones one at a time. */
	MOB(2.78, 0.64f, 0.35f, 0.30f),
	/** Nearest visible valid threat. */
	NEAREST(2.70, 0.62f, 0.30f, 0.35f),
	/** Passive; only fight what attacks. */
	DEFEND(2.85, 0.45f, 0.45f, 0.60f);

	public final double preferredRange;
	public final float aggression;
	public final float dodgeBias;
	public final float shieldRate;

	TargetPolicy(double preferredRange, float aggression, float dodgeBias, float shieldRate) {
		this.preferredRange = preferredRange;
		this.aggression = aggression;
		this.dodgeBias = dodgeBias;
		this.shieldRate = shieldRate;
	}

	public static TargetPolicy of(TargetSpec spec) {
		if (spec instanceof TargetSpec.PlayerTarget) return PLAYER;
		if (spec instanceof TargetSpec.MobTarget) return MOB;
		if (spec instanceof TargetSpec.NearestTarget) return NEAREST;
		if (spec instanceof TargetSpec.DefendTarget) return DEFEND;
		return NEAREST;
	}

	/** Keeps learned style but blends in per-target-type preferences. */
	public StylePolicy adjust(StylePolicy style) {
		StylePolicy base = style == null ? StylePolicy.DEFAULT : style;
		double range = Math.clamp((base.preferredRange() + preferredRange) * 0.5, 2.2, 2.95);
		float aggression = clamp((base.aggression() + this.aggression) * 0.5f, 0.0f, 1.0f);
		float strafe = clamp(base.strafeBias() + dodgeBias * 0.15f, -1.0f, 1.0f);
		float shield = clamp(base.shieldRate() + shieldRate * 0.15f, 0.0f, 1.0f);
		return new StylePolicy(range, aggression, strafe, base.comboLength(), shield, base.styleId());
	}

	private static float clamp(float v, float min, float max) {
		return v < min ? min : Math.min(v, max);
	}
}
