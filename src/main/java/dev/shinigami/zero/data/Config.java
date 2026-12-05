package dev.shinigami.zero.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** User settings. The armed state is deliberately not persisted. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public boolean hud = true;
	public boolean dodge = true;
	public boolean autoShield = true;
	public boolean autoEat = true;
	public String weapon = "auto";
	public String learnMode = "ask";
	public int manualOverrideMs = 1500;

	public static Config load(Path file) {
		Config config = new Config();
		if (!Files.isRegularFile(file)) return config;
		try {
			JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			if (root.has("hud")) config.hud = root.get("hud").getAsBoolean();
			if (root.has("dodge")) config.dodge = root.get("dodge").getAsBoolean();
			if (root.has("autoShield")) config.autoShield = root.get("autoShield").getAsBoolean();
			if (root.has("autoEat")) config.autoEat = root.get("autoEat").getAsBoolean();
			if (root.has("weapon")) config.weapon = root.get("weapon").getAsString();
			if (root.has("learnMode")) config.learnMode = root.get("learnMode").getAsString();
			if (root.has("manualOverrideMs")) config.manualOverrideMs = root.get("manualOverrideMs").getAsInt();
		} catch (Exception ignored) {
			// Broken config falls back to safe defaults.
		}
		config.manualOverrideMs = Math.max(250, Math.min(5000, config.manualOverrideMs));
		return config;
	}

	public void save(Path file) {
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(this), StandardCharsets.UTF_8);
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (IOException atomicFailed) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (Exception ignored) {
			// Settings are not worth crashing a session over.
		}
	}

	public void copyFrom(Config other) {
		if (other == null) return;
		hud = other.hud;
		dodge = other.dodge;
		autoShield = other.autoShield;
		autoEat = other.autoEat;
		weapon = other.weapon;
		learnMode = other.learnMode;
		manualOverrideMs = other.manualOverrideMs;
	}
}
