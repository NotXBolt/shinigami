package dev.shinigami.zero.sim;

/** Pure-Java duel policy: no Minecraft types, so it runs anywhere. */
public record SimPolicy(double range, double aggression, double dodge, double shield, String name) {
	public static final SimPolicy SWORD = new SimPolicy(2.75, 0.72, 0.38, 0.30, "sword");
	public static final SimPolicy AXE = new SimPolicy(2.90, 0.62, 0.30, 0.20, "axe");
	public static final SimPolicy TURTLE = new SimPolicy(2.40, 0.35, 0.55, 0.65, "turtle");
}
