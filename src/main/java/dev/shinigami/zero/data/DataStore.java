package dev.shinigami.zero.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Owns the persistent root, config, profiles, styles and match log. */
public final class DataStore {
	public static final String ROOT_NAME = "shini0";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public final Path root;
	public final Config config;
	public final StyleLibrary styles;
	private final MatchLog matches;
	private final MatchLog intent;
	private final Map<UUID, PlayerProfile> profiles = new HashMap<>();
	private int flushTicks;

	public DataStore(Path root) {
		this.root = root;
		this.config = Config.load(root.resolve("config.json"));
		this.styles = new StyleLibrary(root.resolve("styles"));
		this.styles.load();
		this.matches = new MatchLog(root.resolve("matches"));
		this.intent = new MatchLog(root.resolve("intent"));
		ensureDirectories();
	}

	public static DataStore open(Minecraft mc) {
		Path preferred = Path.of("/sdcard", ROOT_NAME);
		Path root = preferred;
		try {
			Files.createDirectories(preferred);
			if (!Files.isWritable(preferred)) root = mc.gameDirectory.toPath().resolve(ROOT_NAME);
		} catch (Exception unavailable) {
			root = mc.gameDirectory.toPath().resolve(ROOT_NAME);
		}
		try {
			Files.createDirectories(root);
		} catch (Exception ignored) {
			// The game directory should always work; if not, keep running in memory.
		}
		return new DataStore(root);
	}

	private void ensureDirectories() {
		for (String child : List.of("profiles", "styles", "matches", "weapons", "notes", "exports", "intent")) {
			try {
				Files.createDirectories(root.resolve(child));
			} catch (Exception ignored) {
			}
		}
	}

	public PlayerProfile profile(Player player) {
		if (player == null) return null;
		PlayerProfile profile = profiles.get(player.getUUID());
		if (profile == null) {
			profile = loadProfile(player.getUUID());
			if (profile == null) profile = new PlayerProfile(player.getUUID(), player.getName().getString());
			profiles.put(player.getUUID(), profile);
		}
		profile.touch(player.getName().getString());
		return profile;
	}

	public PlayerProfile profile(UUID id) {
		return profiles.computeIfAbsent(id, this::loadProfile);
	}

	public PlayerProfile findProfileByName(String name) {
		for (PlayerProfile profile : profiles.values()) {
			if (profile.name.equalsIgnoreCase(name)) return profile;
		}
		Path dir = root.resolve("profiles");
		try (var stream = Files.list(dir)) {
			for (Path file : (Iterable<Path>) stream::iterator) {
				if (!file.getFileName().toString().endsWith(".json")) continue;
				PlayerProfile profile = readProfile(file);
				if (profile == null) continue;
				profiles.put(profile.uuid, profile);
				if (profile.name.equalsIgnoreCase(name)) return profile;
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	private PlayerProfile loadProfile(UUID id) {
		return readProfile(root.resolve("profiles").resolve(id + ".json"));
	}

	private PlayerProfile readProfile(Path file) {
		try {
			if (!Files.isRegularFile(file)) return null;
			JsonObject rootJson = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			return PlayerProfile.fromJson(rootJson);
		} catch (Exception ignored) {
			return null;
		}
	}

	public void saveProfile(PlayerProfile profile) {
		if (profile == null) return;
		try {
			Path file = root.resolve("profiles").resolve(profile.uuid + ".json");
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(profile.toJson()), StandardCharsets.UTF_8);
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (Exception failed) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (Exception ignored) {
		}
	}

	public void saveConfig() {
		config.save(root.resolve("config.json"));
	}

	/** Reloads settings and styles from disk without losing the live engine. */
	public void reload() {
		Config fresh = Config.load(root.resolve("config.json"));
		config.copyFrom(fresh);
		styles.load();
	}

	public void log(JsonObject entry) {
		matches.append(entry);
	}

	/** Append-only intent/outcome log, separate from match log. */
	public void recordIntent(JsonObject entry) {
		intent.append(entry);
		intent.flush();
	}

	/** Called once per client tick; all disk work is batched. */
	public void tick() {
		flushTicks++;
		if (flushTicks < 100) return;
		flushTicks = 0;
		styles.flush();
		matches.flush();
		for (PlayerProfile profile : profiles.values()) {
			if (profile.observations > 0) saveProfile(profile);
		}
	}

	public void close() {
		styles.flush();
		for (PlayerProfile profile : profiles.values()) saveProfile(profile);
		matches.close();
		intent.close();
	}

	public Style confirmPending(PlayerProfile profile) {
		return styles.confirmPending(profile);
	}

	public Style confirmPending() {
		java.util.UUID id = styles.pendingPlayerId();
		if (id == null) return null;
		PlayerProfile profile = profiles.get(id);
		if (profile == null) profile = findProfileByName(styles.pendingPlayerName());
		if (profile == null) profile = new PlayerProfile(id, styles.pendingPlayerName());
		profiles.put(id, profile);
		return styles.confirmPending(profile);
	}

	public boolean discardPending() {
		return styles.discardPending();
	}

	public String pollNotice() {
		return styles.pollNotice();
	}

	public List<String> styleLines(PlayerProfile profile) {
		List<String> lines = new ArrayList<>();
		for (Style style : styles.stylesOf(profile)) {
			lines.add(style.id + "  " + style.displayName() + "  seen " + style.sightings
				+ (style.confirmed ? "  confirmed" : "  unconfirmed"));
		}
		return lines;
	}

	public Path exportPack() {
		JsonObject pack = new JsonObject();
		pack.addProperty("schema", 1);
		pack.addProperty("exportedAt", Instant.now().toString());
		JsonArray styleArray = new JsonArray();
		for (Style style : styles.all()) styleArray.add(style.toJson());
		pack.add("styles", styleArray);
		JsonArray profileArray = new JsonArray();
		for (PlayerProfile profile : profiles.values()) profileArray.add(profile.toJson());
		pack.add("profiles", profileArray);
		try {
			Path out = root.resolve("exports").resolve("pack-" + System.currentTimeMillis() + ".json");
			Files.createDirectories(out.getParent());
			Files.writeString(out, GSON.toJson(pack), StandardCharsets.UTF_8);
			return out;
		} catch (Exception failed) {
			return null;
		}
	}

	public String importPack(String file) {
		try {
			Path path = root.resolve("exports").resolve(file).normalize();
			if (!path.startsWith(root.resolve("exports")) || !Files.isRegularFile(path)) return "Pack not found.";
			JsonObject pack = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
			int imported = 0;
			if (pack.has("styles")) {
				for (var element : pack.getAsJsonArray("styles")) {
					Style style = Style.fromJson(element.getAsJsonObject());
					if (style == null || !styles.add(style)) continue;
					imported++;
				}
			}
			if (pack.has("profiles")) {
				for (var element : pack.getAsJsonArray("profiles")) {
					PlayerProfile profile = PlayerProfile.fromJson(element.getAsJsonObject());
					if (profile == null || profiles.containsKey(profile.uuid)) continue;
					profiles.put(profile.uuid, profile);
					saveProfile(profile);
				}
			}
			return "Imported " + imported + " styles.";
		} catch (Exception failed) {
			return "Pack could not be read.";
		}
	}
}
