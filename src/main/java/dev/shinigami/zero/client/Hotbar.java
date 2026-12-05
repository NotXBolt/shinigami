package dev.shinigami.zero.client;

import dev.shinigami.zero.combat.WeaponProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

/** Normal hotbar selection, sent as the same packet vanilla sends. */
public final class Hotbar {
	private Hotbar() {
	}

	public static boolean select(LocalPlayer player, int slot) {
		if (slot < 0 || slot > 8) return false;
		if (player.getInventory().getSelectedSlot() == slot) return true;
		player.getInventory().setSelectedSlot(slot);
		if (player.connection != null) {
			player.connection.send(new ServerboundSetCarriedItemPacket(slot));
		}
		return true;
	}

	public static void selectWeapon(Minecraft mc, LocalPlayer player, String mode) {
		WeaponProfile current = WeaponProfile.of(player.getMainHandItem());
		if (current.canAttack() && !"sword".equals(mode) && !"axe".equals(mode)) return;
		WeaponProfile.Kind wanted = switch (mode) {
			case "sword" -> WeaponProfile.Kind.SWORD;
			case "axe" -> WeaponProfile.Kind.AXE;
			default -> current.canAttack() ? current.kind : WeaponProfile.Kind.SWORD;
		};
		if (WeaponProfile.of(player.getMainHandItem()).kind == wanted) return;
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (WeaponProfile.of(stack).kind == wanted) {
				select(player, slot);
				return;
			}
		}
	}

	public static int findFood(LocalPlayer player) {
		int best = -1;
		int bestNutrition = -1;
		for (int slot = 0; slot < 9; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.isEmpty()) continue;
			FoodProperties food = stack.get(DataComponents.FOOD);
			if (food == null) continue;
			if (food.nutrition() > bestNutrition) {
				bestNutrition = food.nutrition();
				best = slot;
			}
		}
		return best;
	}

	public static boolean useFood(Minecraft mc, LocalPlayer player) {
		int slot = findFood(player);
		if (slot < 0) return false;
		if (!select(player, slot)) return false;
		mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
		return true;
	}
}
