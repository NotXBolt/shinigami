package dev.shinigami.zero.client;

import dev.shinigami.zero.ShinigamiZero;
import dev.shinigami.zero.core.CombatEngine;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

/** Small, readable state block. No world-space renderer in v1. */
public final class HudOverlay implements HudElement {
	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		CombatEngine engine = ShinigamiZero.engineOrNull();
		if (engine == null || mc.player == null || mc.options.hideGui || !engine.config().hud) return;

		int x = 4;
		int y = 4;
		int width = 274;
		String title = "SHINIGAMI ZERO  " + (engine.armed() ? "ARMED" : "ASLEEP");
		LivingEntity target = engine.lock().target();
		String targetLine;
		if (target != null) {
			targetLine = "Target: " + target.getName().getString()
				+ "  " + Math.round(engine.lock().distanceTo(mc.player)) + "m"
				+ "  |  " + engine.lock().status();
		} else {
			String spec = engine.lock().spec() == null ? "none  |  .kill player <name>" : engine.lock().spec().label();
			targetLine = "Target: " + spec + "  |  " + engine.lock().status();
		}
		String stateLine = "dodge: " + engine.dodgeReason()
			+ "  |  threats " + engine.threats().count()
			+ "  |  " + engine.combat().gate();
		if (engine.arbiter().isManual(System.currentTimeMillis())) {
			stateLine = "MANUAL " + engine.arbiter().manualRemainingMs(System.currentTimeMillis())
				+ "ms  |  " + stateLine;
		}

		graphics.fill(x - 2, y - 2, x + width, y + 35, 0x99000000);
		graphics.text(mc.font, title, x, y, 0xFFD166);
		graphics.text(mc.font, targetLine, x, y + 11, 0xFFFFFFFF);
		graphics.text(mc.font, stateLine, x, y + 22, 0xFFAAAAAA);
	}

	public static Identifier id() {
		return Identifier.fromNamespaceAndPath("shinigami0", "hud");
	}
}
