package dev.shinigami.zero.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shinigami.zero.util.MathUtil;

/**
 * A compact attack-pattern prototype: the 10-tick windup, not the whole fight.
 * Movement updates a matched style; only a genuinely new attack windup creates one.
 */
public final class Style {
	public static final int FEATURES = 12;
	public static final int ACTIONS = 10;
	public static final int CONFIRM_AFTER = 2;
	public static final int MAX_PER_PLAYER = 12;

	public static final int HOLD = 0;
	public static final int APPROACH = 1;
	public static final int RETREAT = 2;
	public static final int STRAFE_LEFT = 3;
	public static final int STRAFE_RIGHT = 4;
	public static final int JUMP = 5;
	public static final int SHIELD = 6;
	public static final int EAT = 7;
	public static final int ATTACK = 8;
	public static final int SPRINT_APPROACH = 9;

	public static final String[] ACTION_NAMES = {
		"hold", "approach", "retreat", "strafe-left", "strafe-right",
		"jump", "shield", "eat", "attack", "sprint-approach"
	};

	private static final float[] WEIGHTS = {
		1.6f, 1.4f, 1.1f, 0.8f, 0.7f, 1.2f,
		1.0f, 0.9f, 0.8f, 0.8f, 1.3f, 1.0f
	};

	public String id;
	public String name = "";
	public float[] features = new float[FEATURES];
	public int[] actions = new int[ACTIONS];
	public int sightings;
	public boolean confirmed;
	/** Closed loop: how often this prototype was applied and followed by a good outcome. */
	public int applied;
	public int goodOutcomes;
	public long firstSeen;
	public long lastSeen;

	public Style(String id) {
		this.id = id;
		this.firstSeen = System.currentTimeMillis();
		this.lastSeen = firstSeen;
	}

	public Style(String id, float[] features, int action) {
		this(id);
		System.arraycopy(features, 0, this.features, 0, Math.min(features.length, FEATURES));
		actions[Math.floorMod(action, ACTIONS)] = 1;
	}

	public String displayName() {
		if (name != null && !name.isBlank()) return name;
		return dominantActionName();
	}

	public String dominantActionName() {
		int best = HOLD;
		for (int i = 1; i < ACTIONS; i++) {
			if (actions[i] > actions[best]) best = i;
		}
		return ACTION_NAMES[best];
	}

	public int dominantAction() {
		int best = HOLD;
		for (int i = 1; i < ACTIONS; i++) {
			if (actions[i] > actions[best]) best = i;
		}
		return best;
	}

	public float confidence() {
		float c = Math.min(1.0f, sightings / 4.0f);
		float base = confirmed ? c : c * 0.6f;
		return base * (0.8f + 0.2f * reliability());
	}

	/** Neutral 0.5 until the style has been applied; then measured outcome rate. */
	public float reliability() {
		if (applied <= 0) return 0.5f;
		return Math.min(1.0f, goodOutcomes / (float) applied);
	}

	public void recordOutcome(boolean good) {
		applied++;
		if (good) goodOutcomes++;
	}

	/** Weighted normalized distance. 0 = identical, 1 = far apart. */
	public float distance(float[] other) {
		float sum = 0.0f;
		float weight = 0.0f;
		for (int i = 0; i < FEATURES; i++) {
			float d = features[i] - other[i];
			sum += d * d * WEIGHTS[i];
			weight += WEIGHTS[i];
		}
		return (float) Math.sqrt(sum / weight);
	}

	public void blend(float[] other, float alpha) {
		for (int i = 0; i < FEATURES; i++) {
			features[i] += (other[i] - features[i]) * alpha;
		}
	}

	public void addAction(int action) {
		actions[Math.floorMod(action, ACTIONS)]++;
	}

	public boolean canStore() {
		return confirmed || sightings >= CONFIRM_AFTER;
	}

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("schema", 1);
		o.addProperty("id", id);
		o.addProperty("name", name);
		o.addProperty("sightings", sightings);
		o.addProperty("confirmed", confirmed);
		o.addProperty("applied", applied);
		o.addProperty("goodOutcomes", goodOutcomes);
		o.addProperty("firstSeen", firstSeen);
		o.addProperty("lastSeen", lastSeen);
		JsonArray f = new JsonArray();
		for (float v : features) f.add(v);
		JsonArray a = new JsonArray();
		for (int v : actions) a.add(v);
		o.add("features", f);
		o.add("actions", a);
		return o;
	}

	public static Style fromJson(JsonObject o) {
		try {
			Style s = new Style(o.get("id").getAsString());
			s.name = o.has("name") ? o.get("name").getAsString() : "";
			s.sightings = o.has("sightings") ? o.get("sightings").getAsInt() : 1;
			s.confirmed = o.has("confirmed") && o.get("confirmed").getAsBoolean();
			s.applied = o.has("applied") ? o.get("applied").getAsInt() : 0;
			s.goodOutcomes = o.has("goodOutcomes") ? o.get("goodOutcomes").getAsInt() : 0;
			s.firstSeen = o.has("firstSeen") ? o.get("firstSeen").getAsLong() : System.currentTimeMillis();
			s.lastSeen = o.has("lastSeen") ? o.get("lastSeen").getAsLong() : s.firstSeen;
			if (o.has("features")) {
				JsonArray f = o.getAsJsonArray("features");
				for (int i = 0; i < Math.min(FEATURES, f.size()); i++) {
					s.features[i] = MathUtil.clamp(f.get(i).getAsFloat(), -1.0f, 1.0f);
				}
			}
			if (o.has("actions")) {
				JsonArray a = o.getAsJsonArray("actions");
				for (int i = 0; i < Math.min(ACTIONS, a.size()); i++) {
					s.actions[i] = Math.max(0, a.get(i).getAsInt());
				}
			}
			return s;
		} catch (Exception bad) {
			return null;
		}
	}
}
