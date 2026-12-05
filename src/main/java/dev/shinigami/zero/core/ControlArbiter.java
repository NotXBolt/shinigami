package dev.shinigami.zero.core;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Decides whether the AI may drive the player this tick, and holds the movement it wants.
 * Physical keys always win: we never fake a KeyMapping, so isDown() is honest.
 */
public final class ControlArbiter {
	private final InputState aiInput = new InputState();
	private boolean override;
	private long manualUntil;
	private String manualReason = "";

	public void updatePhysical(Minecraft mc, long now, int manualMs) {
		if (mc.player == null || mc.options == null) {
			release();
			return;
		}
		KeyMapping reason = pressedPhysical(mc);
		if (reason != null) {
			manualUntil = now + manualMs;
			manualReason = reason.getTranslatedKeyMessage().getString();
			override = false;
			aiInput.clear();
		} else if (now >= manualUntil) {
			manualReason = "";
		}
	}

	private static KeyMapping pressedPhysical(Minecraft mc) {
		var o = mc.options;
		if (o.keyUp.isDown()) return o.keyUp;
		if (o.keyDown.isDown()) return o.keyDown;
		if (o.keyLeft.isDown()) return o.keyLeft;
		if (o.keyRight.isDown()) return o.keyRight;
		if (o.keyJump.isDown()) return o.keyJump;
		if (o.keyShift.isDown()) return o.keyShift;
		if (o.keySprint.isDown()) return o.keySprint;
		if (o.keyAttack.isDown()) return o.keyAttack;
		if (o.keyUse.isDown()) return o.keyUse;
		for (KeyMapping slot : o.keyHotbarSlots) {
			if (slot != null && slot.isDown()) return slot;
		}
		return null;
	}

	public boolean isManual(long now) {
		return now < manualUntil;
	}

	public long manualRemainingMs(long now) {
		return Math.max(0L, manualUntil - now);
	}

	public String manualReason() {
		return manualReason;
	}

	public InputState aiInput() {
		return aiInput;
	}

	public boolean aiMayDrive(long now) {
		return override && now >= manualUntil;
	}

	public void activate() {
		override = true;
	}

	public void release() {
		override = false;
		aiInput.clear();
	}
}
