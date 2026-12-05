package dev.shinigami.zero.sim;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** Run thousands of duels; no world loading, no Minecraft classes. Writes reports outside the mod. */
public final class SimMain {
	private SimMain() {
	}

	public static void main(String[] args) throws IOException {
		int duels = args.length > 0 ? Integer.parseInt(args[0]) : 10_000;
		int iterations = args.length > 2 ? Integer.parseInt(args[2]) : 1;
		if (duels <= 0) throw new IllegalArgumentException("duels must be positive");

		List<String> json = new ArrayList<>();
		List<String> trainingLog = new ArrayList<>();
		json.add("[");
		append(json, trainingLog, "sword vs axe", SimPolicy.SWORD, SimPolicy.AXE, duels, iterations);
		json.add(",");
		append(json, trainingLog, "sword vs turtle", SimPolicy.SWORD, SimPolicy.TURTLE, duels, iterations);
		json.add(",");
		append(json, trainingLog, "axe vs turtle", SimPolicy.AXE, SimPolicy.TURTLE, duels, iterations);
		json.add("]");

		Path root = Path.of(args.length > 1 ? args[1] : "shini0");
		Path out = root.resolve("intent").resolve("sim-report.json");
		Files.createDirectories(out.getParent());
		Files.writeString(out, String.join("\n", json), StandardCharsets.UTF_8);
		Path log = out.getParent().resolve("sim-training.jsonl");
		Files.writeString(log, String.join("\n", trainingLog) + "\n", StandardCharsets.UTF_8,
			StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		System.out.println("wrote " + out.toAbsolutePath() + " and appended " + log.toAbsolutePath());
	}

	private static void append(List<String> json, List<String> trainingLog, String label,
							   SimPolicy a, SimPolicy b, int duels, int iterations) {
		SimTraining.Report report = SimTraining.train(label, a, b, duels, iterations);
		System.out.println(SimTraining.reportLine(report));
		String line = report.toJson();
		json.add(line);
		trainingLog.add(line);
	}
}
