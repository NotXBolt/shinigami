package dev.shinigami.zero.combat;

import dev.shinigami.zero.data.StylePolicy;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;

/** v1 owns sword and axe timing; reach is always the vanilla gate. */
public final class WeaponProfile {
	public static final double HARD_ATTACK_RANGE = 3.0;
	public static final float FULL_DAMAGE = 0.95f;

	public enum Kind {
		SWORD, AXE, OTHER
	}

	public final Kind kind;
	public final double preferredRange;
	public final double aimHeight;

	private WeaponProfile(Kind kind, double preferredRange, double aimHeight) {
		this.kind = kind;
		this.preferredRange = preferredRange;
		this.aimHeight = aimHeight;
	}

	public static WeaponProfile of(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return new WeaponProfile(Kind.OTHER, 2.5, 0.7);
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (stack.getItem() instanceof AxeItem || path.endsWith("_axe")) {
			return new WeaponProfile(Kind.AXE, 2.85, 0.62);
		}
		if (path.endsWith("_sword")) {
			return new WeaponProfile(Kind.SWORD, 2.65, 0.78);
		}
		return new WeaponProfile(Kind.OTHER, 2.5, 0.7);
	}

	public boolean canAttack() {
		return kind == Kind.SWORD || kind == Kind.AXE;
	}

	public String label() {
		return switch (kind) {
			case SWORD -> "sword";
			case AXE -> "axe";
			case OTHER -> "other";
		};
	}
}
