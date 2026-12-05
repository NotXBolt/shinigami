package dev.shinigami.zero;

import com.google.gson.JsonObject;
import dev.shinigami.zero.data.Config;
import dev.shinigami.zero.data.PlayerProfile;
import dev.shinigami.zero.data.Style;
import dev.shinigami.zero.data.StyleLibrary;
import dev.shinigami.zero.data.StylePolicy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Assert-based self-check for the pure-data half. Run with -ea. */
public final class SelfCheck {
	private SelfCheck() {
	}

	public static void main(String[] args) throws Exception {
		styleRoundTrip();
		styleMatching();
		profileRoundTrip();
		configCopy();
		styleLibraryFlow();
		System.out.println("SelfCheck OK");
	}

	private static void styleRoundTrip() {
		float[] features = features(0.55f);
		Style style = new Style("s-test", features, Style.ATTACK);
		style.confirmed = true;
		style.sightings = 4;
		JsonObject json = style.toJson();
		Style copy = Style.fromJson(json);
		assert copy != null;
		assert "s-test".equals(copy.id);
		assert copy.sightings == 4;
		assert copy.confirmed;
		assert Math.abs(copy.features[0] - features[0]) < 0.0001f;
		assert copy.actions[Style.ATTACK] == 1;
	}

	private static void styleMatching() {
		Style style = new Style("s", features(0.5f), Style.APPROACH);
		assert style.distance(features(0.5f)) < 0.0001f;
		assert style.distance(features(0.95f)) > StyleLibrary.MATCH_THRESHOLD;
		assert style.dominantActionName().equals("approach") || style.dominantAction() == Style.APPROACH;
	}

	private static void profileRoundTrip() {
		PlayerProfile profile = new PlayerProfile(UUID.randomUUID(), "Sinner");
		profile.encounters = 3;
		profile.wins = 2;
		profile.recordSwing(14);
		profile.linkStyle("s-test");
		JsonObject json = profile.toJson();
		PlayerProfile copy = PlayerProfile.fromJson(json);
		assert copy != null;
		assert copy.name.equals("Sinner");
		assert copy.encounters == 3;
		assert copy.wins == 2;
		assert copy.styles.contains("s-test");
		assert copy.predictedInterval() > 0.0f;
	}

	private static void configCopy() {
		Config source = new Config();
		source.learnMode = "auto";
		source.weapon = "axe";
		source.dodge = false;
		Config target = new Config();
		target.copyFrom(source);
		assert "auto".equals(target.learnMode);
		assert "axe".equals(target.weapon);
		assert !target.dodge;
	}

	private static void styleLibraryFlow() throws Exception {
		Path dir = Files.createTempDirectory("shini0-selfcheck");
		StyleLibrary library = new StyleLibrary(dir);
		PlayerProfile profile = new PlayerProfile(UUID.randomUUID(), "Sinner");
		Style stored = library.observeAttack(profile, features(0.4f), Style.ATTACK, "auto");
		assert stored != null;
		assert stored.confirmed;
		assert library.all().size() == 1;
		assert library.storedCount(profile) == 1;

		StyleLibrary reloaded = new StyleLibrary(dir);
		reloaded.load();
		assert reloaded.all().size() == 1;
		assert reloaded.byId(stored.id) != null;

		PlayerProfile second = new PlayerProfile(UUID.randomUUID(), "Other");
		Style pending = library.observeAttack(second, features(0.9f), Style.STRAFE_LEFT, "ask");
		assert pending != null;
		assert library.pending() != null;
		assert library.all().size() == 1;
		assert library.discardPending();
		assert library.pending() == null;
		StylePolicy policy = StylePolicy.from(stored);
		assert policy.preferredRange() >= 2.2 && policy.preferredRange() <= 2.95;
	}

	private static float[] features(float base) {
		float[] f = new float[Style.FEATURES];
		for (int i = 0; i < f.length; i++) f[i] = base + i * 0.01f;
		return f;
	}
}
