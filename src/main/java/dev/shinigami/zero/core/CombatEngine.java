package dev.shinigami.zero.core;

import com.google.gson.JsonObject;
import dev.shinigami.zero.client.Hotbar;
import dev.shinigami.zero.combat.AimController;
import dev.shinigami.zero.combat.CombatDirector;
import dev.shinigami.zero.combat.DodgePlanner;
import dev.shinigami.zero.combat.Survival;
import dev.shinigami.zero.combat.ThreatModel;
import dev.shinigami.zero.combat.WeaponProfile;
import dev.shinigami.zero.data.Config;
import dev.shinigami.zero.data.DataStore;
import dev.shinigami.zero.data.PlayerProfile;
import dev.shinigami.zero.data.Style;
import dev.shinigami.zero.data.StylePolicy;
import dev.shinigami.zero.learn.Observer;
import dev.shinigami.zero.persona.Persona;
import dev.shinigami.zero.world.TargetLock;
import dev.shinigami.zero.world.TargetPolicy;
import dev.shinigami.zero.world.TargetSpec;
import dev.shinigami.zero.world.Visibility;
import dev.shinigami.zero.world.WorldSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One fixed-order pipeline per client tick. */
public final class CombatEngine {
	private final ControlArbiter arbiter = new ControlArbiter();
	private final WorldSnapshot snapshot = new WorldSnapshot();
	private final TargetLock lock = new TargetLock();
	private final Observer observer;
	private final Observer defenseObserver;
	/** One observer per visible player so every player contributes styles/profiles. */
	private final Map<UUID, Observer> allPlayerObservers = new HashMap<>();
	private final ThreatModel threats = new ThreatModel();
	private final DodgePlanner dodge = new DodgePlanner();
	private final AimController aim = new AimController();
	private final CombatDirector combat = new CombatDirector();
	private final Survival survival = new Survival();
	private final Persona persona = new Persona();

	private DataStore data;
	private Config config;
	private boolean armed;
	private boolean possessed;
	private Object lastLevel;
	private int tick;
	private int encounterStart;
	private String encounterName = "";
	private String lastKillSeen = "";
	private StylePolicy copiedPolicy;
	private StylePolicy activePolicy = StylePolicy.DEFAULT;
	private Style observedStyle;
	private LivingEntity lastTarget;
	private boolean encounterWasPlayer;
	private PlayerProfile encounterProfile;
	private String recognizedStyleId = "";
	private boolean targetWasHurt;
	private boolean escaped;
	private boolean hid;
	private int fleeTicks;
	private int hideTicks;
	private double lastTargetDistance;
	private boolean deathCounted;
	private int profileHitsSeen;

	private CombatEngine(DataStore data) {
		this.observer = new Observer(data);
		this.defenseObserver = new Observer(data);
		this.data = data;
		this.config = data.config;
	}

	public static CombatEngine create(Minecraft mc) {
		return new CombatEngine(DataStore.open(mc));
	}

	private void ensureData(Minecraft mc) {
		if (data == null) {
			data = DataStore.open(mc);
			config = data.config;
		}
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (mc.gameDirectory == null) return;
		ensureData(mc);
		if (config == null) config = data.config;
		tick++;
		if (player == null || mc.level == null) {
			arbiter.release();
			return;
		}
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			armed = false;
			possessed = false;
			lock.clear();
			observer.reset();
			defenseObserver.reset();
			allPlayerObservers.clear();
			persona.reset();
			survival.reset();
			arbiter.release();
			copiedPolicy = null;
			lastTarget = null;
			encounterName = "";
			lastKillSeen = "";
			observedStyle = null;
			encounterProfile = null;
			deathCounted = false;
		}

		long now = System.currentTimeMillis();
		arbiter.updatePhysical(mc, now, config.manualOverrideMs);
		boolean idle = mc.screen != null;
		persona.tick(player, armed, !idle && lock.target() instanceof Player && arbiter.aiMayDrive(now));
		drainNotices(player);
		data.tick();

		if (idle) {
			arbiter.release();
			return;
		}
		if (!armed) {
			arbiter.release();
			return;
		}
		if (arbiter.isManual(now)) {
			arbiter.release();
			return;
		}

		snapshot.scan(mc);
		threats.update(snapshot, player);
		guardDanger(player, now);
		lock.tick(snapshot, player, tick);
		// Consume a kill before the next target can reset the encounter window.
		checkKill(player);
		enterEncounter(player);
		if (player.isDeadOrDying()) countLoss();

		// Learn from every visible nearby player, not just the commanded target.
		observeAllPlayers(player);

		LivingEntity target = lock.target();
		if (target != null) {
			if (target instanceof Player opponent) {
				observedStyle = Visibility.canSee(player, opponent) && player.distanceTo(opponent) <= 10.0
					? observe(player, opponent) : null;
			} else {
				observedStyle = observeThreat(player);
			}
			activePolicy = effectivePolicy();
			WeaponProfile before = WeaponProfile.of(player.getMainHandItem());
			if (survival.use() != Survival.Use.EAT
				&& (!player.isUsingItem() || player.getUsedItemHand() == InteractionHand.OFF_HAND)) {
				Hotbar.selectWeapon(mc, player, config.weapon);
			}
			WeaponProfile weapon = WeaponProfile.of(player.getMainHandItem());
			if (weapon.kind == WeaponProfile.Kind.OTHER) weapon = before;
			activePolicy = weapon.adjustPolicy(activePolicy);
			dodge.plan(player, target, lock.status().equals("CHASING") ? lock.lastPos() : target.position(),
				threats.all(), activePolicy, config, tick, arbiter.aiInput());
			aim.aim(player, target, weapon, true);
			boolean aligned = aim.aligned(player, target, weapon);
			survival.tick(mc, player, target, threats.all(), config, activePolicy);
			combat.tryAttack(mc, player, target, WeaponProfile.of(player.getMainHandItem()), tick, aligned);
			updateProfileHits();
			reactToTarget(player, target);
		} else {
			observedStyle = observeThreat(player);
			dodge.plan(player, null, null, threats.all(), activePolicy, config, tick, arbiter.aiInput());
			survival.tick(mc, player, null, threats.all(), config, activePolicy);
		}
		arbiter.activate();
	}

	private void updateProfileHits() {
		int hitNow = combat.hits();
		if (hitNow > profileHitsSeen && encounterProfile != null) {
			encounterProfile.hits += hitNow - profileHitsSeen;
			data.saveProfile(encounterProfile);
		}
		profileHitsSeen = hitNow;
	}

	/** Called once per tick; per-player observers avoid resetting each other. */
	private void observeAllPlayers(LocalPlayer player) {
		for (Entity entity : snapshot.all()) {
			if (!(entity instanceof Player other) || other == player) continue;
			if (other == lock.target()) continue; // commanded target uses `observer`, avoid double counting
			if (player.distanceTo(other) > 12.0 || !Visibility.canSee(player, other)) continue;
			Observer observer = allPlayerObservers.computeIfAbsent(other.getUUID(), id -> new Observer(data));
			observer.observe(player, other, config.learnMode);
		}
	}

	/** Copied style wins; otherwise the live observed opponent style is applied immediately. */
	private StylePolicy effectivePolicy() {
		StylePolicy base;
		if (copiedPolicy != null) base = copiedPolicy;
		else if (observedStyle != null) base = StylePolicy.from(observedStyle);
		else base = StylePolicy.DEFAULT;
		return TargetPolicy.of(lock.spec()).adjust(base);
	}

	private void guardDanger(LocalPlayer player, long now) {
		boolean controlling = lock.target() instanceof Player && arbiter.aiMayDrive(now);
		for (ThreatModel.Threat threat : threats.all()) {
			if (!(threat.entity instanceof Player attacker)) continue;
			if (threat.kind == ThreatModel.Kind.PROJECTILE || threat.kind == ThreatModel.Kind.EXPLOSION) continue;
			if (!attacker.swinging) continue;
			if (threat.distance > threat.reach + 1.75) continue;
			if (!Visibility.canSee(player, attacker)) continue;
			persona.danger(player, attacker, controlling);
			return;
		}
	}

	private Style observe(LocalPlayer player, Player target) {
		Style style = observer.observe(player, target, config.learnMode);
		recognize(player, style);
		return style;
	}

	private Style observeThreat(LocalPlayer player) {
		Player study = nearestPlayerThreat(player);
		if (study == null) {
			observer.reset();
			defenseObserver.reset();
			return null;
		}
		Style style = defenseObserver.observe(player, study, config.learnMode);
		recognize(player, style);
		return style;
	}

	private Player nearestPlayerThreat(LocalPlayer player) {
		for (ThreatModel.Threat threat : threats.all()) {
			if (!(threat.entity instanceof Player other)) continue;
			if (threat.distance > 10.0) continue;
			if (!Visibility.canSee(player, other)) continue;
			return other;
		}
		return null;
	}

	private void recognize(LocalPlayer player, Style style) {
		if (style == null || !style.confirmed) return;
		if (style.id.equals(recognizedStyleId)) return;
		recognizedStyleId = style.id;
		persona.recognize(player);
	}

	private void enterEncounter(LocalPlayer player) {
		LivingEntity target = lock.target();
		if (target == null) {
			lastTarget = null;
			return;
		}
		if (target == lastTarget) return;
		lastTarget = target;
		encounterStart = tick;
		lastKillSeen = "";
		observedStyle = null;
		recognizedStyleId = "";
		deathCounted = false;
		targetWasHurt = false;
		escaped = false;
		hid = false;
		fleeTicks = 0;
		hideTicks = 0;
		lastTargetDistance = player.distanceTo(target);
		encounterName = target.getName().getString();
		encounterWasPlayer = target instanceof Player;
		encounterProfile = encounterWasPlayer ? data.profile((Player) target) : null;
		profileHitsSeen = combat.hits();
		if (encounterWasPlayer
			&& (lock.spec() instanceof TargetSpec.PlayerTarget || lock.spec() instanceof TargetSpec.NearestTarget)) {
			persona.taunt(player, encounterName);
		}
	}

	private void reactToTarget(LocalPlayer player, LivingEntity target) {
		if (!encounterWasPlayer || !(target instanceof Player other)) return;
		double distance = player.distanceTo(other);
		if (other.hurtTime > 0 || other.getHealth() < other.getMaxHealth()) targetWasHurt = true;

		if (!escaped && targetWasHurt && distance > 10.0 && distance > lastTargetDistance + 0.03) {
			fleeTicks++;
			if (fleeTicks > 20) {
				escaped = true;
				persona.escape(player);
			}
		} else if (distance <= 10.0) {
			fleeTicks = 0;
		}

		boolean hiding = distance > 3.5 && (other.isBlocking() || other.isUsingItem());
		if (!hid && hiding) {
			hideTicks++;
			if (hideTicks > 15) {
				hid = true;
				persona.hide(player);
			}
		} else if (!hiding) {
			hideTicks = 0;
		}
		lastTargetDistance = distance;
	}

	private void drainNotices(LocalPlayer player) {
		String notice = data.pollNotice();
		if (notice != null) Persona.sayLocal(player, notice);
	}

	private void checkKill(LocalPlayer player) {
		String kill = lock.lastKill();
		if (kill.isEmpty() || kill.equals(lastKillSeen)) return;
		lastKillSeen = kill;
		if (encounterWasPlayer) persona.cleared(player);
		if (possessed) possessed = false;
		PlayerProfile profile = encounterProfile;
		if (profile != null) {
			profile.wins++;
			data.saveProfile(profile);
		}
		JsonObject entry = new JsonObject();
		entry.addProperty("time", Instant.now().toString());
		entry.addProperty("target", kill);
		entry.addProperty("player", encounterWasPlayer);
		entry.addProperty("result", "kill");
		entry.addProperty("ticks", Math.max(1, tick - encounterStart));
		entry.addProperty("style", observedStyle == null ? "" : observedStyle.id);
		data.log(entry);
		if (observedStyle != null) {
			data.styles.recordOutcome(observedStyle.id, true);
			data.recordIntent(entry);
		} else {
			data.recordIntent(entry);
		}
		lock.clearKill();
		encounterProfile = null;
		encounterWasPlayer = false;
		lastTarget = null;
	}

	private void countLoss() {
		if (deathCounted || encounterProfile == null) return;
		deathCounted = true;
		encounterProfile.losses++;
		data.saveProfile(encounterProfile);
		if (observedStyle != null) data.styles.recordOutcome(observedStyle.id, false);
		JsonObject entry = new JsonObject();
		entry.addProperty("time", Instant.now().toString());
		entry.addProperty("target", encounterName);
		entry.addProperty("player", encounterWasPlayer);
		entry.addProperty("result", "loss");
		entry.addProperty("ticks", Math.max(1, tick - encounterStart));
		entry.addProperty("style", observedStyle == null ? "" : observedStyle.id);
		data.recordIntent(entry);
	}

	public void setSpec(TargetSpec spec) {
		if (spec == null) {
			lock.clear();
			return;
		}
		lock.setSpec(spec);
		armed = true;
		possessed = false;
		encounterName = "";
		encounterStart = tick;
		lastTarget = null;
	}

	public String acceptPossession(Minecraft mc) {
		ensureData(mc);
		LocalPlayer player = mc.player;
		if (player == null) return "No player.";
		String name = persona.accept(player);
		if (name == null) return Persona.NO_OFFER;
		lock.setSpec(new TargetSpec.PlayerTarget(name));
		armed = true;
		possessed = true;
		encounterName = name;
		encounterStart = tick;
		lastTarget = null;
		return null;
	}

	public void toggleArmed() {
		setArmed(!armed);
	}

	public void setArmed(boolean value) {
		armed = value;
		if (value) {
			// Arming with no order means: guard me.
			if (lock.spec() == null) lock.setSpec(new TargetSpec.DefendTarget());
			return;
		}
		arbiter.release();
		possessed = false;
		lock.clear();
		persona.clearPending();
		survival.reset();
		lastTarget = null;
	}

	public void panic() {
		armed = false;
		possessed = false;
		lock.clear();
		copiedPolicy = null;
		persona.clearPending();
		survival.reset();
		arbiter.release();
		lastTarget = null;
	}

	public void stop() {
		armed = false;
		possessed = false;
		lock.clear();
		copiedPolicy = null;
		survival.reset();
		arbiter.release();
		lastTarget = null;
	}

	public String copyStyle(PlayerProfile profile) {
		if (profile == null || data == null) return Persona.NO_STYLES;
		Style style = data.styles.copyFor(profile);
		if (style == null) return Persona.NO_STYLES;
		copiedPolicy = StylePolicy.from(style);
		return Persona.COPIED;
	}

	public void clearCopiedStyle() {
		copiedPolicy = null;
	}

	public void close() {
		if (data != null) data.close();
	}

	public boolean armed() {
		return armed;
	}

	public boolean possessed() {
		return possessed;
	}

	public ControlArbiter arbiter() {
		return arbiter;
	}

	public TargetLock lock() {
		return lock;
	}

	public WorldSnapshot snapshot() {
		return snapshot;
	}

	public ThreatModel threats() {
		return threats;
	}

	public Observer observer() {
		return observer;
	}

	public CombatDirector combat() {
		return combat;
	}

	public Survival survival() {
		return survival;
	}

	public Persona persona() {
		return persona;
	}

	public DataStore data() {
		return data;
	}

	public Config config() {
		return config;
	}

	public StylePolicy activePolicy() {
		return activePolicy;
	}

	public Style observedStyle() {
		return observedStyle;
	}

	public String dodgeReason() {
		return dodge.reason;
	}

	public String statusLine() {
		if (data == null) return "loading";
		LocalPlayer player = Minecraft.getInstance().player;
		String target = lock.hasTarget()
			? lock.target().getName().getString()
				+ (player == null ? "" : " " + Math.round(lock.distanceTo(player)) + "m")
			: lock.spec() == null ? "none" : lock.spec().label();
		return (armed ? "ARMED" : "OFF")
			+ (possessed ? " POSSESSED" : "")
			+ " | " + target
			+ " | " + lock.status()
			+ " | " + combat.gate();
	}
}
