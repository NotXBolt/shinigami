package dev.shinigami.zero.combat;

import dev.shinigami.zero.client.Hotbar;
import dev.shinigami.zero.data.Config;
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

	public void tick(Minecraft mc, LocalPlayer player, LivingEntity target, List<ThreatModel.Threat> threats, Config config) {
		if (mc.gameMode == null) return;
		if (player == null) return;
		weaponMode = config.weapon;
		if (use != Use.NONE && !player.isUsingItem()) use = Use.NONE;
		if (use == Use.EAT && !config.autoEat) {
			stop(mc, player);
			return;
		}
		if (use == Use.SHIELD && !config.autoShield) {
			stop(mc, player);
			return;
		}
		if (use != Use.NONE) {
			useTicks++;
			if (use == Use.EAT && (player.getFoodData().getFoodLevel() >= 20 || nearest(threats) < 6.0)) {
				stop(mc, player);
			} else if (use == Use.SHIELD && nearest(threats) > 5.0 && useTicks > 5) {
				stop(mc, player);
			}
			return;
		}
		if (player.isUsingItem()) return;

		double nearest = nearest(threats);
		if (config.autoEat && player.getHealth() < 14.0f && player.getFoodData().needsFood()
			&& nearest > 6.0 && (target == null || player.distanceTo(target) > 8.0)) {
			if (Hotbar.useFood(mc, player)) {
				use = Use.EAT;
				useTicks = 0;
			}
			return;
		}

		boolean hasShield = player.getOffhandItem().getItem() == Items.SHIELD;
		boolean shieldWanted = config.autoShield && hasShield && nearest < 4.2;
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
