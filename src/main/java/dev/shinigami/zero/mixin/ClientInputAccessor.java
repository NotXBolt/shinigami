package dev.shinigami.zero.mixin;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The only way the AI publishes movement: the same fields vanilla fills from the keyboard. */
@Mixin(ClientInput.class)
public interface ClientInputAccessor {
	@Accessor("keyPresses")
	void shinigami$setKeyPresses(Input input);

	@Accessor("moveVector")
	void shinigami$setMoveVector(Vec2 vector);
}
