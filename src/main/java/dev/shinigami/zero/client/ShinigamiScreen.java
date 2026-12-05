package dev.shinigami.zero.client;

import dev.shinigami.zero.ShinigamiZero;
import dev.shinigami.zero.core.CombatEngine;
import dev.shinigami.zero.persona.Persona;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** One compact screen. Every button changes real state. */
public final class ShinigamiScreen extends Screen {
	private static final String[] WEAPONS = {"auto", "sword", "axe"};
	private static final String[] LEARN = {"ask", "auto", "off"};

	public ShinigamiScreen() {
		super(Component.literal("Shinigami Zero"));
	}

	@Override
	protected void init() {
		CombatEngine engine = ShinigamiZero.engine(minecraft);
		int left = width / 2 - 105;
		int right = width / 2 + 5;
		int y = 72;
		int step = 22;

		add(left, y, engine.armed() ? "Disarm" : "Arm", () -> engine.setArmed(!engine.armed()));
		add(right, y, "Possess", () -> {
			String error = engine.acceptPossession(minecraft);
			if (error != null) Persona.sayLocal(minecraft.player, error);
		});

		y += step;
		add(left, y, "Dodge: " + onOff(engine.config().dodge), () -> {
			engine.config().dodge = !engine.config().dodge;
			engine.data().saveConfig();
		});
		add(right, y, "HUD: " + onOff(engine.config().hud), () -> {
			engine.config().hud = !engine.config().hud;
			engine.data().saveConfig();
		});

		y += step;
		add(left, y, "Shield: " + onOff(engine.config().autoShield), () -> {
			engine.config().autoShield = !engine.config().autoShield;
			engine.data().saveConfig();
		});
		add(right, y, "Eat: " + onOff(engine.config().autoEat), () -> {
			engine.config().autoEat = !engine.config().autoEat;
			engine.data().saveConfig();
		});

		y += step;
		add(left, y, "Weapon: " + engine.config().weapon, () -> {
			engine.config().weapon = ChatCommands.next(WEAPONS, engine.config().weapon);
			engine.data().saveConfig();
		});
		add(right, y, "Learn: " + engine.config().learnMode, () -> {
			engine.config().learnMode = ChatCommands.next(LEARN, engine.config().learnMode);
			engine.data().saveConfig();
		});

		y += step;
		add(left, y, "Copy target", () -> {
			LivingEntity target = engine.lock().target();
			if (target instanceof Player other) {
				Persona.sayLocal(minecraft.player, engine.copyStyle(engine.data().profile(other)));
			} else {
				Persona.sayLocal(minecraft.player, Persona.NO_STYLES);
			}
		});
		add(right, y, "Stop", () -> {
			engine.stop();
			Persona.sayLocal(minecraft.player, Persona.HUNT_DONE);
		});

		y += step;
		add(left, y, "Panic", () -> {
			engine.panic();
			Persona.sayLocal(minecraft.player, Persona.RELEASED);
		});
		add(right, y, "Close", this::onClose);
	}

	private void add(int x, int y, String label, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(label), b -> {
			action.run();
			rebuildWidgets();
		}).bounds(x, y, 100, 20).build());
	}

	private static String onOff(boolean value) {
		return value ? "ON" : "OFF";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		CombatEngine engine = ShinigamiZero.engine(minecraft);
		int cx = width / 2;
		graphics.fill(cx - 130, 16, cx + 130, 66, 0xAA000000);
		graphics.centeredText(font, Component.literal("SHINIGAMI ZERO"), cx, 22, 0xFFD166);
		graphics.centeredText(font, Component.literal(engine.statusLine()), cx, 36, 0xFFFFFFFF);
		graphics.centeredText(font, Component.literal(".kill player <name>  |  .possess  |  .help"), cx, 50, 0xFF999999);
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
