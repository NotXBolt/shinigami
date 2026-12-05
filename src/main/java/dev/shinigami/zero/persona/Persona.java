package dev.shinigami.zero.persona;

import net.minecraft.ChatFormatting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The voice is the player's own chat: the guard speaks through the body it guards.
 * Public lines go out as normal chat. Thoughts stay local, grey and italic.
 */
public final class Persona {
	public static final String OFFER = "LET ME TAKE CONTROL.";
	public static final String OFFER_AGAIN = "I WILL NOT ASK AGAIN.";
	public static final String SWITCH = "Switch.";
	public static final String RAGE_HIT = "YOU INSIGNIFICANT FUCK!";
	public static final String RAGE_DEATH = "IS THIS WHAT I LOST TO?!";
	public static final String CLEARED = "Thus ends thy sin.";
	public static final String ESCAPE = "RUN. I HAVE YOUR SCENT.";
	public static final String HIDE = "HIDE, THEN. IT WILL NOT SAVE THEE.";

	public static final String AWAKE = "I am awake. Name the sinner.";
	public static final String WATCH = "I shall watch. Say the word.";
	public static final String HUNT_DONE = "The hunt is done.";
	public static final String RELEASED = "I release thee. Breathe.";
	public static final String NO_SHADOWS = "I do not strike at shadows.";
	public static final String NO_OFFER = "No sinner has earned my judgment.";
	public static final String TARGET_PLAYER = "The sinner is named. Find them.";
	public static final String TARGET_MOB = "The beast will suffice.";
	public static final String TARGET_NEAREST = "Let the nearest wretch come.";
	public static final String DEFEND = "I answer only what strikes thee.";
	public static final String NO_STYLES = "I have nothing of theirs worth wearing.";
	public static final String COPIED = "Their rhythm is mine.";
	public static final String NEW_SIN = "A new sin takes shape. .learn confirm to remember it.";
	public static final String WRITTEN = "It is written.";
	public static final String FORGOTTEN = "Then it is forgotten.";
	public static final String RECOGNIZE = "I remember this dance.";
	public static final String RECORD_SEALED = "Thy record is sealed.";
	public static final String OLD_SINS = "The old sins return.";
	public static final String RELOADED = "I have not forgotten.";
	public static final String UNKNOWN = "I do not know that word. .help";
	public static final String NO_PENDING = "No new sin waits.";
	public static final String NOT_WRITTEN = "Then it is not written.";
	public static final String OFFER_HINT = "Say .possess.";
	public static final String RESPAWN = "Rise. I am not finished with thee.";
	public static final String LEARN_ASK = "I will ask before I remember.";
	public static final String LEARN_AUTO = "I will remember without asking.";
	public static final String LEARN_OFF = "I will not remember new sins.";

	private static final long OFFER_COOLDOWN_MS = 60_000L;
	private static final long PENDING_MS = 30_000L;
	private static final long RAGE_COOLDOWN_MS = 60_000L;
	private static final long DEATH_COOLDOWN_MS = 30_000L;
	private static final long CLEARED_COOLDOWN_MS = 6_000L;
	private static final long PUBLIC_GAP_MS = 1_500L;
	private static final float HEAVY_HIT = 6.0f;
	private static final float LOW_HEALTH = 8.0f;

	private final Map<UUID, Long> lastOffer = new HashMap<>();
	private final Map<UUID, Long> lastRage = new HashMap<>();
	private final Map<String, Long> lastTaunt = new HashMap<>();
	private final Set<UUID> warned = new HashSet<>();
	private UUID pendingId;
	private String pendingName = "";
	private long pendingUntil;
	private int lastHurtTick = -1;
	private float lastHealth = -1.0f;
	private boolean wasDead;
	private boolean deathAnnounced;
	private long lastDeathAt;
	private long lastClearedAt;
	private long lastPublicAt;

	public void tick(LocalPlayer player, boolean armed, boolean controlling) {
		if (player == null) return;
		if (!armed) {
			clearPending();
			lastHealth = player.getHealth();
			lastHurtTick = player.getLastHurtByMobTimestamp();
			wasDead = false;
			deathAnnounced = false;
			return;
		}
		if (player.isDeadOrDying()) {
			wasDead = true;
			if (!deathAnnounced) {
				deathAnnounced = true;
				long now = System.currentTimeMillis();
				if (now - lastDeathAt >= DEATH_COOLDOWN_MS) {
					lastDeathAt = now;
					sayPublic(player, RAGE_DEATH, true);
				}
			}
			lastHealth = player.getHealth();
			return;
		}
		if (wasDead) {
			wasDead = false;
			sayLocal(player, RESPAWN);
		}
		deathAnnounced = false;
		if (pendingId != null && System.currentTimeMillis() > pendingUntil) {
			clearPending();
		}

		LivingEntity attacker = player.getLastHurtByMob();
		int hurtTick = player.getLastHurtByMobTimestamp();
		if (hurtTick != lastHurtTick) {
			lastHurtTick = hurtTick;
			if (attacker instanceof Player other && other != player) {
				float damage = lastHealth < 0.0f ? 0.0f : lastHealth - player.getHealth();
				if (controlling) {
					if (damage >= HEAVY_HIT || player.getHealth() <= LOW_HEALTH) {
						rage(player, other);
					}
				} else {
					offer(player, other);
				}
			}
		}
		lastHealth = player.getHealth();
	}

	/** Called on a visible attack windup, before the hit lands. */
	public void danger(LocalPlayer player, Player attacker, boolean controlling) {
		if (player == null || attacker == null || controlling) return;
		offer(player, attacker);
	}

	private void offer(LocalPlayer player, Player attacker) {
		long now = System.currentTimeMillis();
		Long previous = lastOffer.get(attacker.getUUID());
		boolean fresh = previous == null || now - previous >= OFFER_COOLDOWN_MS;
		if (fresh) {
			pendingId = attacker.getUUID();
			pendingName = attacker.getName().getString();
			pendingUntil = now + PENDING_MS;
			lastOffer.put(attacker.getUUID(), now);
			warned.remove(attacker.getUUID());
			sayPublic(player, OFFER, true);
			offerHint(player);
			return;
		}
		if (!hasPending()) return;
		pendingUntil = now + PENDING_MS;
		if (warned.add(attacker.getUUID())) {
			sayPublic(player, OFFER_AGAIN, true);
			offerHint(player);
		}
	}

	private void offerHint(LocalPlayer player) {
		sayLocal(player, OFFER_HINT);
	}

	private void rage(LocalPlayer player, Player attacker) {
		long now = System.currentTimeMillis();
		Long previous = lastRage.get(attacker.getUUID());
		if (previous != null && now - previous < RAGE_COOLDOWN_MS) return;
		lastRage.put(attacker.getUUID(), now);
		sayPublic(player, RAGE_HIT, true);
	}

	public boolean hasPending() {
		return pendingId != null && System.currentTimeMillis() <= pendingUntil;
	}

	public String pendingName() {
		return pendingName;
	}

	public UUID pendingId() {
		return pendingId;
	}

	/** Returns the attacker name if the offer was accepted. */
	public String accept(LocalPlayer player) {
		if (!hasPending()) {
			clearPending();
			return null;
		}
		String name = pendingName;
		clearPending();
		sayPublic(player, SWITCH, true);
		return name;
	}

	public void taunt(LocalPlayer player, String name) {
		if (player == null || name == null || name.isBlank()) return;
		long now = System.currentTimeMillis();
		String key = name.toLowerCase(java.util.Locale.ROOT);
		Long previous = lastTaunt.get(key);
		if (previous != null && now - previous < OFFER_COOLDOWN_MS) return;
		lastTaunt.put(key, now);
		sayPublic(player, name + ". Thy sins are numbered.", false);
	}

	public void escape(LocalPlayer player) {
		sayPublic(player, ESCAPE, false);
	}

	public void hide(LocalPlayer player) {
		sayPublic(player, HIDE, false);
	}

	public void cleared(LocalPlayer player) {
		long now = System.currentTimeMillis();
		if (now - lastClearedAt < CLEARED_COOLDOWN_MS) return;
		lastClearedAt = now;
		sayPublic(player, CLEARED, false);
	}

	public void recognize(LocalPlayer player) {
		sayLocal(player, RECOGNIZE);
	}

	public static void sayLocal(LocalPlayer player, String text) {
		if (player == null) return;
		player.sendSystemMessage(Component.literal(text)
			.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
	}

	private void sayPublic(LocalPlayer player, String text, boolean critical) {
		if (player == null) return;
		long now = System.currentTimeMillis();
		if (!critical && now - lastPublicAt < PUBLIC_GAP_MS) return;
		lastPublicAt = now;
		try {
			if (player.connection != null) {
				player.connection.sendChat(text);
				return;
			}
		} catch (Exception ignored) {
			// Chat disabled or rate-limited: still show it to the player.
		}
		sayLocal(player, text);
	}

	public void clearPending() {
		pendingId = null;
		pendingName = "";
		pendingUntil = 0;
	}

	public void reset() {
		clearPending();
		lastHurtTick = -1;
		lastHealth = -1.0f;
		wasDead = false;
		deathAnnounced = false;
		lastDeathAt = 0;
		lastClearedAt = 0;
		lastPublicAt = 0;
		lastOffer.clear();
		lastRage.clear();
		lastTaunt.clear();
		warned.clear();
	}
}
