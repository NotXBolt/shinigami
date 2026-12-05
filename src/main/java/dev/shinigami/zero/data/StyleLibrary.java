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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The fighting-style library. Movement refines a match; only a new attack windup
 * can create a proposal, and proposals are never written until confirmed or auto-learned.
 */
public final class StyleLibrary {
	public static final float MATCH_THRESHOLD = 0.30f;
	public static final int MAX_PENDING = 16;
	private static final long PROMPT_COOLDOWN_MS = 10_000L;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path dir;
	private final List<Style> styles = new ArrayList<>();
	private final Map<String, Style> byId = new LinkedHashMap<>();
	private final List<Proposal> pending = new ArrayList<>();
	private final ArrayDeque<String> notices = new ArrayDeque<>();
	private final Map<String, Boolean> dirty = new LinkedHashMap<>();
	private long lastPromptAt;

	private static final class Proposal {
		final UUID playerId;
		final String playerName;
		final Style style;
		int seen;
		long createdAt;

		Proposal(UUID playerId, String playerName, Style style) {
			this.playerId = playerId;
			this.playerName = playerName;
			this.style = style;
			this.seen = 1;
			this.createdAt = System.currentTimeMillis();
		}
	}

	public StyleLibrary(Path dir) {
		this.dir = dir;
	}

	public void load() {
		styles.clear();
		byId.clear();
		try {
			Files.createDirectories(dir);
			if (!Files.isDirectory(dir)) return;
			try (var stream = Files.list(dir)) {
				stream.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(this::loadFile);
			}
		} catch (Exception ignored) {
			// A bad directory must not take the client down.
		}
	}

	private void loadFile(Path file) {
		try {
			JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			Style style = Style.fromJson(root);
			if (style == null || style.id == null || style.id.isBlank()) return;
			if (byId.containsKey(style.id)) return;
			styles.add(style);
			byId.put(style.id, style);
		} catch (Exception ignored) {
			// Skip a corrupt style; keep the rest.
		}
	}

	public List<Style> all() {
		return styles;
	}

	public Style byId(String id) {
		return byId.get(id);
	}

	public Style nearest(float[] features) {
		Style best = null;
		float bestDistance = Float.MAX_VALUE;
		for (Style style : styles) {
			float d = style.distance(features);
			if (d < bestDistance) {
				bestDistance = d;
				best = style;
			}
		}
		return bestDistance <= MATCH_THRESHOLD ? best : null;
	}

	/**
	 * Called once per observed attack windup, never per movement tick.
	 *
	 * @param mode "ask" (default), "auto", or "off"
	 */
	public Style observeAttack(PlayerProfile profile, float[] windup, int action, String mode) {
		if (profile == null || windup == null) return null;
		Style match = nearest(windup);
		long now = System.currentTimeMillis();
		if (match != null) {
			match.blend(windup, 0.2f);
			match.addAction(action);
			match.sightings++;
			match.lastSeen = now;
			if (match.sightings >= Style.CONFIRM_AFTER) match.confirmed = true;
			profile.linkStyle(match.id);
			dirty.put(match.id, Boolean.TRUE);
			return match;
		}

		Proposal proposal = findPending(profile.uuid, windup);
		if (proposal != null) {
			proposal.seen++;
			proposal.style.blend(windup, 0.2f);
			proposal.style.addAction(action);
			proposal.style.sightings++;
			proposal.style.lastSeen = now;
			return proposal.style;
		}

		if ("off".equals(mode)) return null;
		if (storedCount(profile) >= Style.MAX_PER_PLAYER) {
			noticeOnce("Style limit reached for " + profile.name + ". .style delete <id> before learning another.", now);
			return null;
		}

		Style proposalStyle = new Style(nextId("p"), windup, action);
		proposalStyle.lastSeen = now;
		Proposal fresh = new Proposal(profile.uuid, profile.name, proposalStyle);
		pending.add(fresh);
		prunePending();

		if ("auto".equals(mode)) {
			confirm(profile, fresh, false);
			return fresh.style;
		}

		if (now - lastPromptAt >= PROMPT_COOLDOWN_MS) {
			lastPromptAt = now;
			notice("New attack pattern from " + profile.name + ". .learn confirm to save, .learn discard to drop.");
		}
		return proposalStyle;
	}

	private Proposal findPending(UUID player, float[] windup) {
		Proposal best = null;
		float bestDistance = Float.MAX_VALUE;
		for (Proposal p : pending) {
			if (!p.playerId.equals(player)) continue;
			float d = p.style.distance(windup);
			if (d < bestDistance) {
				bestDistance = d;
				best = p;
			}
		}
		return bestDistance <= MATCH_THRESHOLD ? best : null;
	}

	private void prunePending() {
		while (pending.size() > MAX_PENDING) {
			Proposal weakest = pending.get(0);
			for (Proposal p : pending) {
				if (p.seen < weakest.seen || (p.seen == weakest.seen && p.createdAt < weakest.createdAt)) weakest = p;
			}
			pending.remove(weakest);
		}
	}

	public int storedCount(PlayerProfile profile) {
		int count = 0;
		for (String id : profile.styles) {
			if (byId.containsKey(id)) count++;
		}
		return count;
	}

	public List<Style> stylesOf(PlayerProfile profile) {
		List<Style> list = new ArrayList<>();
		for (String id : profile.styles) {
			Style style = byId.get(id);
			if (style != null) list.add(style);
		}
		return list;
	}

	public Style copyFor(PlayerProfile profile) {
		Style best = null;
		float score = -1.0f;
		for (String id : profile.styles) {
			Style style = byId.get(id);
			if (style == null) continue;
			float s = style.confidence() + style.sightings * 0.01f;
			if (s > score) {
				score = s;
				best = style;
			}
		}
		return best;
	}

	public Proposal pending() {
		if (pending.isEmpty()) return null;
		return pending.get(pending.size() - 1);
	}

	public UUID pendingPlayerId() {
		Proposal p = pending();
		return p == null ? null : p.playerId;
	}

	public String pendingPlayerName() {
		Proposal p = pending();
		return p == null ? "" : p.playerName;
	}

	public List<Proposal> pendingAll() {
		return pending;
	}

	public String pendingSummary() {
		Proposal p = pending();
		if (p == null) return "";
		return p.playerName + " / " + p.style.dominantActionName() + " / seen " + p.seen;
	}

	public Style confirmPending(PlayerProfile profile) {
		Proposal p = pending();
		if (p == null) {
			notice("No pending attack pattern. .learn");
			return null;
		}
		return confirm(profile, p, true);
	}

	private Style confirm(PlayerProfile profile, Proposal proposal, boolean announce) {
		if (storedCount(profile) >= Style.MAX_PER_PLAYER) {
			notice("Style limit reached for " + profile.name + ". .style delete <id> first.");
			return null;
		}
		pending.remove(proposal);
		Style style = proposal.style;
		style.id = nextId("s");
		style.confirmed = true;
		style.sightings = Math.max(style.sightings, Style.CONFIRM_AFTER);
		styles.add(style);
		byId.put(style.id, style);
		profile.linkStyle(style.id);
		save(style);
		if (announce) notice("Saved style " + style.id + " (" + style.dominantActionName() + ").");
		return style;
	}

	public boolean discardPending() {
		Proposal p = pending();
		if (p == null) {
			notice("No pending attack pattern.");
			return false;
		}
		pending.remove(p);
		notice("Discarded attack pattern from " + p.playerName + ".");
		return true;
	}

	/** Records whether applying this style led to a good outcome. */
	public void recordOutcome(String id, boolean good) {
		if (id == null || id.isBlank()) return;
		Style style = byId.get(id);
		if (style == null) return;
		style.recordOutcome(good);
		dirty.put(style.id, Boolean.TRUE);
	}

	/** Used by training-pack import; indexes and persists the style immediately. */
	public boolean add(Style style) {
		if (style == null || style.id == null || style.id.isBlank() || byId.containsKey(style.id)) return false;
		styles.add(style);
		byId.put(style.id, style);
		save(style);
		return true;
	}

	public List<Style> list() {
		return styles;
	}

	public boolean rename(String id, String name) {
		Style style = byId.get(id);
		if (style == null) return false;
		style.name = name;
		dirty.put(style.id, Boolean.TRUE);
		save(style);
		return true;
	}

	public boolean delete(String id) {
		Style style = byId.remove(id);
		if (style == null) return false;
		styles.remove(style);
		dirty.remove(id);
		try {
			Files.deleteIfExists(fileFor(id));
		} catch (Exception ignored) {
			// The library already dropped it; a leftover file is harmless.
		}
		return true;
	}

	public void flush() {
		for (String id : dirty.keySet()) {
			Style style = byId.get(id);
			if (style != null) save(style);
		}
		dirty.clear();
	}

	private void save(Style style) {
		try {
			Files.createDirectories(dir);
			Path file = fileFor(style.id);
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(style.toJson()), StandardCharsets.UTF_8);
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (IOException failed) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (Exception ignored) {
			// Learning is best-effort; never crash the tick.
		}
	}

	private Path fileFor(String id) {
		String safe = id.replaceAll("[^a-zA-Z0-9_-]", "_");
		return dir.resolve(safe + ".json");
	}

	private String nextId(String prefix) {
		return prefix + Long.toString(System.nanoTime() & 0x7fffffffL, 36).toLowerCase(Locale.ROOT);
	}

	private void notice(String message) {
		if (notices.size() >= 8) notices.removeFirst();
		notices.addLast(message);
	}

	private void noticeOnce(String message, long now) {
		if (now - lastPromptAt < PROMPT_COOLDOWN_MS) return;
		lastPromptAt = now;
		notice(message);
	}

	public String pollNotice() {
		return notices.pollFirst();
	}

	/** Exposed for tests and the simulator. */
	static float distance(Style a, float[] features) {
		return a.distance(features);
	}
}
