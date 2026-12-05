package dev.shinigami.zero.client;

import dev.shinigami.zero.ShinigamiZero;
import dev.shinigami.zero.core.CombatEngine;
import dev.shinigami.zero.data.PlayerProfile;
import dev.shinigami.zero.data.Style;
import dev.shinigami.zero.persona.Persona;
import dev.shinigami.zero.world.TargetSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Dot commands, Baritone style: .kill, .possess, .gui. Nothing is sent to the server. */
public final class ChatCommands {
	private static final String[] WEAPONS = {"auto", "sword", "axe"};
	private static final String[] LEARN = {"ask", "auto", "off"};
	public static final String PRACTICE_NAME = "ShinigamiDummy";

	private ChatCommands() {
	}

	/** @return true when the message was a Shinigami command and must not reach the server */
	public static boolean handle(Minecraft mc, String raw) {
		if (raw == null || mc == null || mc.player == null) return false;
		String trimmed = raw.trim();
		if (trimmed.length() < 1 || trimmed.charAt(0) != '.') return false;
		String body = trimmed.substring(1).trim();
		if (body.isEmpty()) {
			help(mc.player);
			return true;
		}
		String[] args = body.split("\\s+");
		String command = args[0].toLowerCase(Locale.ROOT);
		CombatEngine engine = ShinigamiZero.engine(mc);
		LocalPlayer player = mc.player;

		switch (command) {
			case "on", "arm" -> {
				engine.setArmed(true);
				Persona.sayLocal(player, Persona.UNLEASHED);
			}
			case "off", "disarm" -> {
				engine.setArmed(false);
				Persona.sayLocal(player, Persona.WATCH);
			}
			case "kill" -> kill(mc, engine, player, args);
			case "practice" -> {
				String name = args.length >= 2 ? args[1] : PRACTICE_NAME;
				engine.setSpec(new TargetSpec.PlayerTarget(name));
				engine.config().learnMode = "auto";
				engine.data().saveConfig();
				Persona.sayLocal(player, "Practice target locked: " + name + ". Learning on.");
			}
			case "defend" -> {
				engine.setSpec(new TargetSpec.DefendTarget());
				Persona.sayLocal(player, Persona.DEFEND);
			}
			case "stop" -> {
				engine.stop();
				Persona.sayLocal(player, Persona.HUNT_DONE);
			}
			case "panic" -> {
				engine.panic();
				Persona.sayLocal(player, Persona.RELEASED);
			}
			case "possess" -> {
				String error = engine.acceptPossession(mc);
				if (error != null) Persona.sayLocal(player, error);
			}
			case "status" -> status(engine, player);
			case "hud" -> toggle(engine, player, args, "hud");
			case "dodge" -> toggle(engine, player, args, "dodge");
			case "shield" -> toggle(engine, player, args, "shield");
			case "eat" -> toggle(engine, player, args, "eat");
			case "weapon" -> weapon(engine, player, args);
			case "learn" -> learn(engine, player, args);
			case "style" -> style(engine, player, args);
			case "copy" -> copy(engine, player, args);
			case "export" -> {
				Path path = engine.data().exportPack();
				if (path == null) info(player, "Export failed.");
				else info(player, Persona.RECORD_SEALED + " " + path.getFileName());
			}
			case "import" -> {
				if (args.length < 2) {
					info(player, "Usage: .import <file>");
					return true;
				}
				info(player, engine.data().importPack(args[1]));
			}
			case "reload" -> {
				engine.data().reload();
				Persona.sayLocal(player, Persona.RELOADED);
			}
			case "gui" -> ShinigamiZero.requestGui();
			case "help" -> help(player);
			default -> Persona.sayLocal(player, Persona.UNKNOWN);
		}
		return true;
	}

	private static void kill(Minecraft mc, CombatEngine engine, LocalPlayer player, String[] args) {
		if (args.length < 2) {
			info(player, "Usage: .kill player <name> | .kill mob <type> | .kill nearest");
			return;
		}
		switch (args[1].toLowerCase(Locale.ROOT)) {
			case "player" -> {
				if (args.length < 3) {
					info(player, "Usage: .kill player <name>");
					return;
				}
				String name = args[2];
				engine.setSpec(new TargetSpec.PlayerTarget(name));
				engine.persona().taunt(player, name);
			}
			case "mob" -> {
				if (args.length < 3) {
					info(player, "Usage: .kill mob <type>");
					return;
				}
				String rawType = args[2].toLowerCase(Locale.ROOT);
				Identifier id = Identifier.tryParse(rawType.contains(":") ? rawType : "minecraft:" + rawType);
				EntityType<?> type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
				if (type == null) {
					info(player, "Unknown mob type: " + rawType);
					return;
				}
				engine.setSpec(new TargetSpec.MobTarget(rawType, type));
				Persona.sayLocal(player, Persona.TARGET_MOB);
			}
			case "nearest" -> {
				engine.setSpec(new TargetSpec.NearestTarget());
				Persona.sayLocal(player, Persona.TARGET_NEAREST);
			}
			default -> info(player, "Usage: .kill player <name> | .kill mob <type> | .kill nearest");
		}
	}

	private static void status(CombatEngine engine, LocalPlayer player) {
		info(player, engine.statusLine());
		long manual = engine.arbiter().manualRemainingMs(System.currentTimeMillis());
		info(player, "threats " + engine.threats().count()
			+ " | dodge " + engine.dodgeReason()
			+ " | attacks " + engine.combat().attacks() + "/" + engine.combat().hits()
			+ (manual > 0 ? " | manual " + manual + "ms" : "")
			+ (engine.persona().hasPending() ? " | offer " + engine.persona().pendingName() : ""));
		if (engine.observedStyle() != null) {
			Style style = engine.observedStyle();
			info(player, "style " + style.displayName() + " | seen " + style.sightings
				+ " | " + Math.round(style.confidence() * 100.0f) + "%");
		}
	}

	private static void toggle(CombatEngine engine, LocalPlayer player, String[] args, String what) {
		boolean value;
		if (args.length >= 2) {
			value = "on".equalsIgnoreCase(args[1]);
			if (!value && !"off".equalsIgnoreCase(args[1])) {
				info(player, "Usage: ." + what + " on|off");
				return;
			}
		} else {
			value = !read(engine, what);
		}
		write(engine, what, value);
		engine.data().saveConfig();
		info(player, what + " " + (value ? "on" : "off"));
	}

	private static boolean read(CombatEngine engine, String what) {
		return switch (what) {
			case "hud" -> engine.config().hud;
			case "dodge" -> engine.config().dodge;
			case "shield" -> engine.config().autoShield;
			default -> engine.config().autoEat;
		};
	}

	private static void write(CombatEngine engine, String what, boolean value) {
		switch (what) {
			case "hud" -> engine.config().hud = value;
			case "dodge" -> engine.config().dodge = value;
			case "shield" -> engine.config().autoShield = value;
			default -> engine.config().autoEat = value;
		}
	}

	private static void weapon(CombatEngine engine, LocalPlayer player, String[] args) {
		if (args.length < 2) {
			info(player, "weapon " + engine.config().weapon);
			return;
		}
		String value = args[1].toLowerCase(Locale.ROOT);
		for (String allowed : WEAPONS) {
			if (allowed.equals(value)) {
				engine.config().weapon = value;
				engine.data().saveConfig();
				info(player, "weapon " + value);
				return;
			}
		}
		info(player, "Usage: .weapon auto|sword|axe");
	}

	private static void learn(CombatEngine engine, LocalPlayer player, String[] args) {
		if (args.length < 2) {
			PlayerProfile profile = lockedProfile(engine);
			int stored = profile == null ? engine.data().styles.list().size() : engine.data().styles.storedCount(profile);
			info(player, "learn " + engine.config().learnMode + " | styles " + stored
				+ (engine.data().styles.pendingSummary().isEmpty() ? "" : " | pending " + engine.data().styles.pendingSummary()));
			return;
		}
		String value = args[1].toLowerCase(Locale.ROOT);
		switch (value) {
			case "ask", "auto", "off" -> {
				engine.config().learnMode = value;
				engine.data().saveConfig();
				Persona.sayLocal(player, switch (value) {
					case "auto" -> Persona.LEARN_AUTO;
					case "off" -> Persona.LEARN_OFF;
					default -> Persona.LEARN_ASK;
				});
			}
			case "confirm" -> {
				if (engine.data().styles.pending() == null) {
					Persona.sayLocal(player, Persona.NO_PENDING);
					return;
				}
				Style style = engine.data().confirmPending();
				Persona.sayLocal(player, style == null ? Persona.NOT_WRITTEN : Persona.WRITTEN);
			}
			case "discard" -> {
				if (!engine.data().discardPending()) {
					Persona.sayLocal(player, Persona.NO_PENDING);
					return;
				}
				Persona.sayLocal(player, Persona.FORGOTTEN);
			}
			default -> info(player, "Usage: .learn ask|auto|off|confirm|discard");
		}
	}

	private static void style(CombatEngine engine, LocalPlayer player, String[] args) {
		if (args.length < 2 || "list".equalsIgnoreCase(args[1])) {
			PlayerProfile profile = lockedProfile(engine);
			List<Style> list = profile == null ? engine.data().styles.all() : engine.data().styles.stylesOf(profile);
			if (list.isEmpty()) {
				info(player, "No styles yet.");
				return;
			}
			for (Style style : list) {
				info(player, style.id + "  " + style.displayName() + "  seen " + style.sightings
					+ (style.confirmed ? "  confirmed" : "  unconfirmed"));
			}
			return;
		}
		String action = args[1].toLowerCase(Locale.ROOT);
		if (args.length < 3) {
			info(player, "Usage: .style list|show|name|delete <id>");
			return;
		}
		String id = args[2];
		Style style = engine.data().styles.byId(id);
		if (style == null) {
			info(player, "Unknown style: " + id);
			return;
		}
		switch (action) {
			case "show" -> info(player, id + " | " + style.displayName() + " | seen " + style.sightings
				+ " | " + Math.round(style.confidence() * 100.0f) + "% | action " + style.dominantActionName());
			case "name" -> {
				if (args.length < 4) {
					info(player, "Usage: .style name <id> <name>");
					return;
				}
				StringBuilder name = new StringBuilder(args[3]);
				for (int i = 4; i < args.length; i++) name.append(' ').append(args[i]);
				engine.data().styles.rename(id, name.toString());
				info(player, "Style " + id + " named " + name + ".");
			}
			case "delete" -> {
				engine.data().styles.delete(id);
				info(player, "Style " + id + " deleted.");
			}
			default -> info(player, "Usage: .style list|show|name|delete <id>");
		}
	}

	private static void copy(CombatEngine engine, LocalPlayer player, String[] args) {
		PlayerProfile profile = null;
		LivingEntity target = engine.lock().target();
		if (target instanceof Player other) {
			profile = engine.data().profile(other);
		} else if (args.length >= 2) {
			profile = engine.data().findProfileByName(args[1]);
		}
		if (profile == null) {
			info(player, "I do not know that name.");
			return;
		}
		Persona.sayLocal(player, engine.copyStyle(profile));
	}

	private static PlayerProfile lockedProfile(CombatEngine engine) {
		LivingEntity target = engine.lock().target();
		return target instanceof Player other ? engine.data().profile(other) : null;
	}

	private static void help(LocalPlayer player) {
		info(player, "Shinigami Zero");
		info(player, ".on / .off | .kill player <name> | .kill mob <type> | .kill nearest");
		info(player, ".defend | .stop | .possess | .panic | .status");
		info(player, ".hud | .dodge | .shield | .eat | .weapon auto|sword|axe");
		info(player, ".learn ask|auto|off|confirm|discard | .style list|show|name|delete");
		info(player, ".copy <player> | .export | .import <file> | .reload | .gui");
	}

	private static void info(LocalPlayer player, String text) {
		if (player == null) return;
		Persona.sayLocal(player, text);
	}

	/** Exposed for the GUI so both interfaces cycle the same values. */
	public static String next(String[] values, String current) {
		for (int i = 0; i < values.length; i++) {
			if (values[i].equalsIgnoreCase(current)) return values[(i + 1) % values.length];
		}
		return values[0];
	}
}
