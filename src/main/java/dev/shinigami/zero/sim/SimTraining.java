package dev.shinigami.zero.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Headless closed-loop trainer. Win=+1, loss=-1, draw=0; iterate many times and keep the best measured policy. */
public final class SimTraining {
	private SimTraining() {
	}

	public record Report(String label, int duels, int wins, int losses, int draws, double avgTicks,
						 double reward, SimPolicy policy, int iterations) {
		public String toJson() {
			return "{"
				+ "\"label\":\"" + escape(label) + "\","
				+ "\"duels\":" + duels + ","
				+ "\"wins\":" + wins + ","
				+ "\"losses\":" + losses + ","
				+ "\"draws\":" + draws + ","
				+ "\"avgTicks\":" + avgTicks + ","
				+ "\"reward\":" + reward + ","
				+ "\"iterations\":" + iterations + ","
				+ "\"policy\":{\"range\":" + policy.range() + ",\"aggression\":" + policy.aggression()
				+ ",\"dodge\":" + policy.dodge() + ",\"shield\":" + policy.shield() + ",\"name\":\""
				+ escape(policy.name()) + "\"}}";
		}
	}

	/** One training block. */
	public static Report train(String label, SimPolicy a, SimPolicy b, int duels) {
		return train(label, a, b, duels, 1);
	}

	/** `iterations` training blocks; `iterations <= 0` means one block, use a huge number for countless training. */
	public static Report train(String label, SimPolicy a, SimPolicy b, int duels, int iterations) {
		if (duels <= 0) throw new IllegalArgumentException("duels must be positive");
		int blocks = Math.max(1, iterations);
		SimPolicy current = a;
		SimPolicy best = a;
		double bestReward = -Double.MAX_VALUE;
		int totalWins = 0;
		int totalLosses = 0;
		int totalDraws = 0;
		long totalTicks = 0;
		int totalDuels = 0;
		double totalReward = 0.0;

		for (int iteration = 0; iteration < blocks; iteration++) {
			List<SimPolicy> candidates = candidates(current);
			int perCandidate = Math.max(1, duels / candidates.size());
			SimPolicy iterationBest = current;
			double iterationBestReward = -Double.MAX_VALUE;
			for (SimPolicy candidate : candidates) {
				Random random = new Random(0x5A17_0BADL + iteration * 1_000_003L); // fair comparison inside a block
				int wins = 0;
				int losses = 0;
				int draws = 0;
				long ticks = 0;
				double healthMargin = 0.0;
				for (int i = 0; i < perCandidate; i++) {
					SimDuel.Result result = SimDuel.run(candidate, b, random);
					ticks += result.ticks();
					healthMargin += (result.healthA() - result.healthB()) / 20.0;
					switch (result.winner()) {
						case 1 -> wins++;
						case 2 -> losses++;
						default -> draws++;
					}
				}
				double reward = (wins - losses) / (double) perCandidate
					+ 0.20 * (healthMargin / perCandidate)
					- 0.0002 * (ticks / (double) perCandidate); // speed bonus, never outweighs a win
				totalWins += wins;
				totalLosses += losses;
				totalDraws += draws;
				totalTicks += ticks;
				totalDuels += perCandidate;
				if (reward > iterationBestReward) {
					iterationBestReward = reward;
					iterationBest = candidate;
				}
			}
			current = iterationBest; // this is the reward update
			totalReward += iterationBestReward;
			if (iterationBestReward > bestReward) {
				bestReward = iterationBestReward;
				best = iterationBest;
			}
		}

		return new Report(label, totalDuels, totalWins, totalLosses, totalDraws,
			totalTicks / (double) totalDuels, totalReward / blocks, best, blocks);
	}

	private static List<SimPolicy> candidates(SimPolicy base) {
		List<SimPolicy> out = new ArrayList<>();
		out.add(base);
		out.add(base.adjusted(0.0, 0.08, 0.05, 0.0, "+press"));
		out.add(base.adjusted(0.0, -0.08, 0.05, 0.0, "+space"));
		out.add(base.adjusted(0.0, 0.0, 0.10, 0.0, "+dodge"));
		out.add(base.adjusted(0.0, 0.0, -0.10, 0.0, "-dodge"));
		out.add(base.adjusted(0.0, 0.0, 0.0, 0.10, "+shield"));
		out.add(base.adjusted(0.0, 0.0, 0.0, -0.10, "-shield"));
		out.add(base.adjusted(-0.10, 0.05, 0.05, 0.0, "+close"));
		out.add(base.adjusted(0.10, -0.05, 0.05, 0.05, "+kite"));
		return out;
	}

	private static String escape(String s) {
		return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
	}

	/** Keeps generated reports outside the mod jar. */
	public static String reportLine(Report report) {
		return String.format(Locale.ROOT, "%s reward=%.4f win=%.1f%% iterations=%d policy=%s",
			report.label(), report.reward(), report.wins() * 100.0 / Math.max(1, report.duels()),
			report.iterations(), report.policy().name());
	}
}
