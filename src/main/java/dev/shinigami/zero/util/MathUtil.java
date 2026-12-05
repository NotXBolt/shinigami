package dev.shinigami.zero.util;

/** Small math helpers used by the tick pipeline. No allocations. */
public final class MathUtil {
	private MathUtil() {
	}

	public static float clamp(float value, float min, float max) {
		return value < min ? min : Math.min(value, max);
	}

	public static double clamp(double value, double min, double max) {
		return value < min ? min : Math.min(value, max);
	}

	public static int clamp(int value, int min, int max) {
		return value < min ? min : Math.min(value, max);
	}

	/** Signed shortest difference a - b, in [-180, 180]. */
	public static float angleDiff(float a, float b) {
		float d = (a - b) % 360.0f;
		if (d >= 180.0f) d -= 360.0f;
		if (d < -180.0f) d += 360.0f;
		return d;
	}

	public static float approach(float current, float target, float maxStep) {
		float d = target - current;
		if (d > maxStep) return current + maxStep;
		if (d < -maxStep) return current - maxStep;
		return target;
	}

	public static float approachAngle(float current, float target, float maxStep) {
		return current + clamp(angleDiff(target, current), -maxStep, maxStep);
	}

	public static float normalized(float value, float center, float halfRange) {
		if (halfRange <= 0.0f) return 0.0f;
		return clamp((value - center) / halfRange, -1.0f, 1.0f);
	}
}
