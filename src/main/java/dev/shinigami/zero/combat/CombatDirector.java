package dev.shinigami.zero.combat;

import dev.shinigami.zero.world.Visibility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

/** Sends attacks only through the vanilla interaction gate and vanilla cooldown. */
public final class CombatDirector {
	private int lastAttackTick;
	private int attacks;
	private int hits;
	private int pendingHitUntil;
	private LivingEntity pendingTarget;
	private String gate = "idle";

	public boolean tryAttack(Minecraft mc, LocalPlayer player, LivingEntity target, WeaponProfile weapon,
							 int tick, boolean aligned) {
		gate = "idle";
		if (target == null) return false;
		if (mc.gameMode == null || mc.screen != null) {
			gate = mc.gameMode == null ? "no gamemode" : "screen";
			return false;
		}
		if (!target.isAlive() || target == player) {
			gate = "dead";
			return false;
		}
		if (target instanceof Player other && (other.isCreative() || other.isSpectator())) {
			gate = "invulnerable";
			return false;
		}
		if (!weapon.canAttack()) {
			gate = "no sword/axe";
			return false;
		}
		if (!Visibility.canSee(player, target)) {
			gate = "no line of sight";
			return false;
		}
		// Eating blocks the swing. A shield in the offhand does not: vanilla players
		// attack while their shield is up, and the guard must do the same.
		if (player.isUsingItem() && !(player.getUseItem().getItem() instanceof ShieldItem)) {
			gate = "using item";
			return false;
		}
		ItemStack held = player.getMainHandItem();
		double vanillaRange = Math.min(WeaponProfile.HARD_ATTACK_RANGE, player.entityInteractionRange());
		if (!player.isWithinAttackRange(held, target.getBoundingBox(), 0.0)
			|| target.getBoundingBox().distanceToSqr(player.getEyePosition()) > vanillaRange * vanillaRange) {
			gate = "out of reach";
			return false;
		}
		if (player.getAttackStrengthScale(0.5f) < WeaponProfile.FULL_DAMAGE) {
			gate = "cooldown";
			return false;
		}
		if (!aligned) {
			gate = "turning";
			return false;
		}
		// Count the previous swing as a hit if the target reacted to us.
		if (pendingTarget == target && tick <= pendingHitUntil
			&& (target.hurtTime > 0 || target.getLastHurtByMob() == player)) {
			hits++;
			pendingTarget = null;
		}
		mc.gameMode.attack(player, target);
		player.swing(InteractionHand.MAIN_HAND);
		lastAttackTick = tick;
		attacks++;
		pendingTarget = target;
		pendingHitUntil = tick + 4;
		gate = "attack";
		return true;
	}

	public int lastAttackTick() {
		return lastAttackTick;
	}

	public int attacks() {
		return attacks;
	}

	public int hits() {
		return hits;
	}

	public String gate() {
		return gate;
	}
}
