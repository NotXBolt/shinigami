package dev.shinigami.zero.sim;

import java.util.Locale;
import java.util.Random;

/** Run thousands of duels; no world loading, no Minecraft classes. */
public final class SimMain {
	private SimMain() {
	}

	public static void main(String[] args) {
		int duels = args.length > 0 ? Integer.parseInt(args[0]) : 10_000;
		if (duels <= 0) throw new IllegalArgumentException("duels must be positive");
		batch("sword vs axe", SimPolicy.SWORD, SimPolicy.AXE, duels);
		batch("sword vs turtle", SimPolicy.SWORD, SimPolicy.TURTLE, duels);
		batch("axe vs turtle", SimPolicy.AXE, SimPolicy.TURTLE, duels);
	}

	private static void batch(String label, SimPolicy a, SimPolicy b, int duels) {
		Random random = new Random(0x5A17_0BADL);
		int winsA = 0;
		int winsB = 0;
		int draws = 0;
		long ticks = 0;
		for (int i = 0; i < duels; i++) {
			SimDuel.Result result = SimDuel.run(a, b, random);
			ticks += result.ticks();
			switch (result.winner()) {
				case 1 -> winsA++;
				case 2 -> winsB++;
				default -> draws++;
			}
		}
		System.out.printf(Locale.ROOT, "%-16s %s %5.1f%%  %s %5.1f%%  draws %4.1f%%  avg %5.0f ticks%n",
			label,
			a.name(), winsA * 100.0 / duels,
			b.name(), winsB * 100.0 / duels,
			draws * 100.0 / duels,
			ticks / (double) duels);
	}
}
