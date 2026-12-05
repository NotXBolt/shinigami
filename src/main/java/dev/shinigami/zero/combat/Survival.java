package dev.shinigami.zero.combat;

import dev.shinigami.zero.client.Hotbar;
import dev.shinigami.zero.data.Config;
import dev.shinigami.zero.data.StylePolicy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;

import java.util.List;

/** Eat and shield only when it is safe; never while a hit is already landing. */
public final class Survival {
	public enum Use {
		NONE, EAT, SHIELD
	}

	private Use use = Use.NONE;
	private int useTicks;
	private String weaponMode = "auto";

	public void tick(Minecraft mc, LocalPlayer player, LivingEntity target, List<ThreatModel.Threat> threats,
					 Config config, StylePolicy policy) {
		if (mc.gameMode == null) return;
		if (player == null) return;
		weaponMode = config.weapon;
		if (use != Use.NONE && !player.isUsingItem()) use = Use.NONE;

		double nearest = nearest(threats);
		boolean hasShield = player.getOffhandItem().getItem() == Items.SHIELD;
		// Shield when it matters. Drop it when safe so sprinting/crits aren't blocked.
		boolean shieldWanted = config.autoShield && hasShield && nearest < 4.2
			&& (player.getHealth() < 18.0f || imminent(threats) || policy != null && policy.shieldRate() >= 0.55f);

		if (use == Use.EAT && !config.autoEat) {
			stop(mc, player);
			return;
		}
		if (use == Use.SHIELD && !shieldWanted) {
			stop(mc, player);
			return;
		}
		if (use != Use.NONE) {
			useTicks++;
			if (use == Use.EAT && (player.getFoodData().getFoodLevel() >= 20 || nearest < 6.0)) {
				stop(mc, player);
			} else if (use == Use.SHIELD && !shieldWanted) {
				stop(mc, player);
			}
			return;
		}
		if (player.isUsingItem()) return;

		if (config.autoEat && player.getHealth() < 14.0f && player.getFoodData().needsFood()
			&& nearest > 6.0 && (target == null || player.distanceTo(target) > 8.0)) {
			if (Hotbar.useFood(mc, player)) {
				use = Use.EAT;
				useTicks = 0;
			}
			return;
		}

		if (shieldWanted) {
			mc.gameMode.useItem(player, InteractionHand.OFF_HAND);
			use = Use.SHIELD;
			useTicks = 0;
		}
	}

	private void stop(Minecraft mc, LocalPlayer player) {
		if (player.isUsingItem()) mc.gameMode.releaseUsingItem(player);
		use = Use.NONE;
		useTicks = 0;
		Hotbar.selectWeapon(mc, player, weaponMode);
	}

	private static double nearest(List<ThreatModel.Threat> threats) {
		double best = Double.MAX_VALUE;
		for (ThreatModel.Threat threat : threats) {
			if (threat.distance < best) best = threat.distance;
		}
		return best;
	}

	private static boolean imminent(List<ThreatModel.Threat> threats) {
		for (ThreatModel.Threat threat : threats) {
			if (threat.imminent() && threat.distance <= Math.max(3.0, threat.reach + 0.5)) return true;
		}
		return false;
	}

	public boolean busy() {
		return use != Use.NONE;
	}

	public Use use() {
		return use;
	}

	public void reset() {
		use = Use.NONE;
		useTicks = 0;
	}
}
