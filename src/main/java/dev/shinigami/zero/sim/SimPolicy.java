package dev.shinigami.zero.sim;

/** Pure-Java duel policy: no Minecraft types, so it runs anywhere. */
public record SimPolicy(double range, double aggression, double dodge, double shield, String name) {
	public static final SimPolicy SWORD = new SimPolicy(2.75, 0.72, 0.38, 0.30, "sword");
	public static final SimPolicy AXE = new SimPolicy(2.90, 0.62, 0.30, 0.20, "axe");
	public static final SimPolicy TURTLE = new SimPolicy(2.40, 0.35, 0.55, 0.65, "turtle");

	public SimPolicy adjusted(double dRange, double dAggression, double dDodge, double dShield, String suffix) {
		return new SimPolicy(clamp(range + dRange, 1.8, 3.0),
			clamp(aggression + dAggression, 0.0, 1.0),
			clamp(dodge + dDodge, 0.0, 1.0),
			clamp(shield + dShield, 0.0, 1.0),
			name + suffix);
	}

	private static double clamp(double v, double min, double max) {
		return v < min ? min : Math.min(v, max);
	}
}
