package dev.shinigami.zero.mixin;

import dev.shinigami.zero.ShinigamiZero;
import dev.shinigami.zero.core.InputState;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the physical snapshot only while the guard is actually driving. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void shinigami$applyAiInput(CallbackInfo ci) {
		InputState state = ShinigamiZero.aiInput();
		if (state == null) return;
		ClientInputAccessor input = (ClientInputAccessor) (Object) this;
		input.shinigami$setKeyPresses(state.toInput());
		float forward = (state.forward ? 1.0f : 0.0f) - (state.backward ? 1.0f : 0.0f);
		float strafe = (state.left ? 1.0f : 0.0f) - (state.right ? 1.0f : 0.0f);
		input.shinigami$setMoveVector(new Vec2(strafe, forward).normalized());
	}
}
