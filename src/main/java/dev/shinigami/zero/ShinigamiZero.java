package dev.shinigami.zero;

import dev.shinigami.zero.client.ChatCommands;
import dev.shinigami.zero.client.HudOverlay;
import dev.shinigami.zero.client.ShinigamiScreen;
import dev.shinigami.zero.core.CombatEngine;
import dev.shinigami.zero.core.InputState;
import dev.shinigami.zero.persona.Persona;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.Objects;

/** Client entry point. The mod is off on join; R or .on wakes it. */
public final class ShinigamiZero implements ClientModInitializer {
	private static final KeyMapping.Category CATEGORY =
		KeyMapping.Category.register(Identifier.fromNamespaceAndPath("shinigami0", "main"));

	private static CombatEngine engine;
	private static KeyMapping armKey;
	private static KeyMapping guiKey;
	private static KeyMapping possessKey;
	private static KeyMapping panicKey;
	private static KeyMapping hudKey;
	private static boolean openGui;

	@Override
	public void onInitializeClient() {
		armKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.shinigami0.toggle", GLFW.GLFW_KEY_R, CATEGORY));
		guiKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.shinigami0.gui", GLFW.GLFW_KEY_G, CATEGORY));
		possessKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.shinigami0.possess", GLFW.GLFW_KEY_P, CATEGORY));
		panicKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.shinigami0.panic", GLFW.GLFW_KEY_V, CATEGORY));
		hudKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.shinigami0.hud", GLFW.GLFW_KEY_H, CATEGORY));

		ClientTickEvents.START_CLIENT_TICK.register(ShinigamiZero::onTick);
		ClientSendMessageEvents.ALLOW_CHAT.register(message ->
			!ChatCommands.handle(Minecraft.getInstance(), message));
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("shinigami0", "hud"), new HudOverlay());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (engine != null) engine.close();
			engine = null;
		});
	}

	private static void onTick(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			openGui = false;
			return;
		}
		if (openGui && mc.screen == null) {
			openGui = false;
			mc.setScreen(new ShinigamiScreen());
			return;
		}
		CombatEngine e = engine(mc);
		while (armKey.consumeClick()) {
			e.toggleArmed();
			Persona.sayLocal(mc.player, e.armed() ? Persona.UNLEASHED : Persona.WATCH);
		}
		while (guiKey.consumeClick()) mc.setScreen(new ShinigamiScreen());
		while (possessKey.consumeClick()) {
			String error = e.acceptPossession(mc);
			if (error != null) Persona.sayLocal(mc.player, error);
		}
		while (panicKey.consumeClick()) {
			e.panic();
			Persona.sayLocal(mc.player, Persona.RELEASED);
		}
		while (hudKey.consumeClick()) {
			e.config().hud = !e.config().hud;
			e.data().saveConfig();
		}
		e.tick(mc);
	}

	public static CombatEngine engine(Minecraft mc) {
		if (engine == null) engine = CombatEngine.create(Objects.requireNonNull(mc, "minecraft"));
		return engine;
	}

	public static CombatEngine engineOrNull() {
		return engine;
	}

	public static InputState aiInput() {
		CombatEngine e = engine;
		if (e == null) return null;
		return e.arbiter().aiMayDrive(System.currentTimeMillis()) ? e.arbiter().aiInput() : null;
	}

	public static void requestGui() {
		openGui = true;
	}
}
