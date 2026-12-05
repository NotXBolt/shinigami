package dev.shinigami.zero.data;

/**
 * A style is a policy, not a script. Only legal, observable preferences are copied.
 * `reliability` is the closed-loop outcome measured by the style library, not just raw sightings.
 */
public record StylePolicy(double preferredRange, float aggression, float strafeBias,
						  int comboLength, float shieldRate, String styleId) {
	public static final StylePolicy DEFAULT = new StylePolicy(2.7, 0.5f, 0.0f, 3, 0.3f, "");

	public static StylePolicy from(Style style) {
		if (style == null) return DEFAULT;
		float[] f = style.features;
		float reliability = style.reliability();
		double range = clamp(1.8 + f[0] * 1.2, 2.2, 2.95);
		float aggression = clamp(0.25f + f[10] * 0.75f + (reliability - 0.5f) * 0.15f, 0.0f, 1.0f);
		float strafe = clamp(f[2], -1.0f, 1.0f);
		int combo = (int) clamp(2.0f + f[11] * 3.0f + (reliability > 0.5f ? 1.0f : 0.0f), 1.0f, 5.0f);
		float shield = clamp(f[5] + (reliability < 0.5f ? 0.1f : 0.0f), 0.0f, 1.0f);
		return new StylePolicy(range, aggression, strafe, combo, shield, style.id);
	}

	private static float clamp(float v, float min, float max) {
		return v < min ? min : Math.min(v, max);
	}

	private static double clamp(double v, double min, double max) {
		return v < min ? min : Math.min(v, max);
	}
}
