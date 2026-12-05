package dev.shinigami.zero.sim;

import java.util.Random;

/** A bounded 1v1 model of positioning, windup reading, reach and cooldown. */
public final class SimDuel {
	public record Result(double healthA, double healthB, int ticks) {
		public int winner() {
			if (healthA <= 0.0 && healthB <= 0.0) return 0;
			if (healthA <= 0.0) return 2;
			if (healthB <= 0.0) return 1;
			return healthA > healthB ? 1 : healthB > healthA ? 2 : 0;
		}
	}

	private SimDuel() {
	}

	public static Result run(SimPolicy a, SimPolicy b, Random random) {
		double healthA = 20.0;
		double healthB = 20.0;
		double distance = 4.0;
		int cooldownA = 0;
		int cooldownB = 0;
		int windupA = 0;
		int windupB = 0;
		boolean dodgeA = false;
		boolean dodgeB = false;

		for (int tick = 0; tick < 1200; tick++) {
			if (healthA <= 0.0 || healthB <= 0.0) {
				return new Result(Math.max(0.0, healthA), Math.max(0.0, healthB), tick);
			}
			distance = move(distance, a, b, windupA, windupB, random);
			cooldownA = Math.max(0, cooldownA - 1);
			cooldownB = Math.max(0, cooldownB - 1);

			if (windupA > 0) {
				windupA--;
				if (windupA == 0) {
					if (!dodgeB) {
						double damage = 6.0 + random.nextDouble() * 3.0;
						if (healthB < 10.0 && random.nextDouble() < b.shield()) {
							damage *= 0.5;
							healthB -= 0.5;
						}
						healthB -= damage;
						distance += 0.45;
					}
					cooldownA = 12;
				}
			} else if (distance <= 3.0 && cooldownA == 0 && random.nextDouble() < a.aggression()) {
				windupA = 4;
				dodgeB = random.nextDouble() < b.dodge() * 0.55;
			}

			if (windupB > 0) {
				windupB--;
				if (windupB == 0) {
					if (!dodgeA) {
						double damage = 6.0 + random.nextDouble() * 3.0;
						if (healthA < 10.0 && random.nextDouble() < a.shield()) {
							damage *= 0.5;
							healthA -= 0.5;
						}
						healthA -= damage;
						distance += 0.45;
					}
					cooldownB = 12;
				}
			} else if (distance <= 3.0 && cooldownB == 0 && random.nextDouble() < b.aggression()) {
				windupB = 4;
				dodgeA = random.nextDouble() < a.dodge() * 0.55;
			}
		}
		return new Result(healthA, healthB, 1200);
	}

	private static double move(double distance, SimPolicy a, SimPolicy b, int windupA, int windupB, Random random) {
		double wanted = (a.range() + b.range()) * 0.5;
		double step = 0.10;
		if (windupA > 0 || windupB > 0) {
			double dodge = a.dodge() > random.nextDouble() ? 1.0 : 0.25;
			return distance + step * dodge;
		}
		if (distance > wanted + 0.25) return Math.max(0.8, distance - step * (a.aggression() + 0.5));
		if (distance < wanted - 0.35) return distance + step;
		return distance + (random.nextDouble() - 0.5) * 0.08;
	}
}
