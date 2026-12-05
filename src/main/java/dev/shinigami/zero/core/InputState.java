package dev.shinigami.zero.core;

import net.minecraft.world.entity.player.Input;

/** The only movement state the AI is allowed to publish. */
public final class InputState {
	public boolean forward;
	public boolean backward;
	public boolean left;
	public boolean right;
	public boolean jump;
	public boolean sneak;
	public boolean sprint;

	public void clear() {
		forward = false;
		backward = false;
		left = false;
		right = false;
		jump = false;
		sneak = false;
		sprint = false;
	}

	public boolean any() {
		return forward || backward || left || right || jump || sneak || sprint;
	}

	public Input toInput() {
		return new Input(forward, backward, left, right, jump, sneak, sprint);
	}
}
