package dev.shinigami.zero.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Per-player model, persisted outside the mod so it survives reinstalls. */
public final class PlayerProfile {
	public final UUID uuid;
	public String name = "";
	public int encounters;
	public int wins;
	public int losses;
	public int attacks;
	public int hits;
	public int observations;
	public float avgHitInterval;
	public int intervalSamples;
	public List<String> styles = new ArrayList<>();
	public String lastStyle = "";
	public long lastSeen;

	public PlayerProfile(UUID uuid, String name) {
		this.uuid = uuid;
		this.name = name;
	}

	public void touch(String currentName) {
		if (currentName != null && !currentName.isBlank()) name = currentName;
		lastSeen = System.currentTimeMillis();
	}

	public void recordSwing(int intervalTicks) {
		if (intervalTicks <= 0 || intervalTicks > 200) return;
		if (intervalSamples == 0) avgHitInterval = intervalTicks;
		else avgHitInterval = avgHitInterval * 0.7f + intervalTicks * 0.3f;
		intervalSamples++;
	}

	public void linkStyle(String id) {
		if (id == null || id.isBlank()) return;
		if (!styles.contains(id)) styles.add(id);
		lastStyle = id;
	}

	public float predictedInterval() {
		return avgHitInterval > 0.0f ? avgHitInterval : 14.0f;
	}

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("uuid", uuid.toString());
		o.addProperty("name", name);
		o.addProperty("encounters", encounters);
		o.addProperty("wins", wins);
		o.addProperty("losses", losses);
		o.addProperty("attacks", attacks);
		o.addProperty("hits", hits);
		o.addProperty("observations", observations);
		o.addProperty("avgHitInterval", avgHitInterval);
		o.addProperty("intervalSamples", intervalSamples);
		o.addProperty("lastStyle", lastStyle);
		o.addProperty("lastSeen", lastSeen);
		JsonArray links = new JsonArray();
		for (String id : styles) links.add(id);
		o.add("styles", links);
		return o;
	}

	public static PlayerProfile fromJson(JsonObject o) {
		try {
			UUID id = UUID.fromString(o.get("uuid").getAsString());
			PlayerProfile p = new PlayerProfile(id, o.has("name") ? o.get("name").getAsString() : "");
			p.encounters = getInt(o, "encounters");
			p.wins = getInt(o, "wins");
			p.losses = getInt(o, "losses");
			p.attacks = getInt(o, "attacks");
			p.hits = getInt(o, "hits");
			p.observations = getInt(o, "observations");
			p.avgHitInterval = o.has("avgHitInterval") ? o.get("avgHitInterval").getAsFloat() : 0.0f;
			p.intervalSamples = getInt(o, "intervalSamples");
			p.lastStyle = o.has("lastStyle") ? o.get("lastStyle").getAsString() : "";
			p.lastSeen = o.has("lastSeen") ? o.get("lastSeen").getAsLong() : 0L;
			if (o.has("styles")) {
				for (var e : o.getAsJsonArray("styles")) p.styles.add(e.getAsString());
			}
			return p;
		} catch (Exception bad) {
			return null;
		}
	}

	private static int getInt(JsonObject o, String key) {
		return o.has(key) ? o.get(key).getAsInt() : 0;
	}
}
