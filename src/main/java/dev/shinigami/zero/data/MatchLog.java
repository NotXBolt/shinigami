package dev.shinigami.zero.data;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;

/** Append-only fight log. Buffered; flushed by DataStore, never on every tick. */
public final class MatchLog {
	private final Path dir;
	private final Gson gson = new Gson();
	private BufferedWriter writer;
	private LocalDate day;

	public MatchLog(Path dir) {
		this.dir = dir;
	}

	public void append(JsonObject entry) {
		try {
			LocalDate today = LocalDate.now();
			if (writer == null || !today.equals(day)) open(today);
			writer.write(gson.toJson(entry));
			writer.newLine();
		} catch (Exception ignored) {
			// A missing log must not affect combat.
		}
	}

	private void open(LocalDate today) throws Exception {
		close();
		Files.createDirectories(dir);
		day = today;
		writer = Files.newBufferedWriter(
			dir.resolve(today + ".jsonl"),
			StandardCharsets.UTF_8,
			StandardOpenOption.CREATE,
			StandardOpenOption.APPEND
		);
	}

	public void flush() {
		try {
			if (writer != null) writer.flush();
		} catch (Exception ignored) {
		}
	}

	public void close() {
		try {
			if (writer != null) writer.close();
		} catch (Exception ignored) {
		} finally {
			writer = null;
		}
	}
}
