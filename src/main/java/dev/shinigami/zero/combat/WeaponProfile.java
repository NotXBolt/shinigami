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
		/** Fast, lower damage, 12-tick vanilla cooldown; prefer precise strafe and crit timing. */
		SWORD(12, 1.0f, 0.5f, 2.65, 0.78),
		/** Slower 20-tick vanilla cooldown, higher damage/shield-break pressure; space for a clean full swing. */
		AXE(20, 1.5f, 0.75f, 2.85, 0.62),
		OTHER(12, 1.0f, 0.5f, 2.5, 0.7);

		public final int cooldownTicks;
		public final float damageHint;
		public final float shieldBreakHint;
		public final double preferredRange;
		public final double aimHeight;

		Kind(int cooldownTicks, float damageHint, float shieldBreakHint, double preferredRange, double aimHeight) {
			this.cooldownTicks = cooldownTicks;
			this.damageHint = damageHint;
			this.shieldBreakHint = shieldBreakHint;
			this.preferredRange = preferredRange;
			this.aimHeight = aimHeight;
		}
	}

	public final Kind kind;
	public final double preferredRange;
	public final double aimHeight;
	public final int cooldownTicks;
	public final float damageHint;
	public final float shieldBreakHint;

	private WeaponProfile(Kind kind) {
		this.kind = kind;
		this.preferredRange = kind.preferredRange;
		this.aimHeight = kind.aimHeight;
		this.cooldownTicks = kind.cooldownTicks;
		this.damageHint = kind.damageHint;
		this.shieldBreakHint = kind.shieldBreakHint;
	}

	public static WeaponProfile of(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return new WeaponProfile(Kind.OTHER);
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (stack.getItem() instanceof AxeItem || path.endsWith("_axe")) return new WeaponProfile(Kind.AXE);
		if (path.endsWith("_sword")) return new WeaponProfile(Kind.SWORD);
		return new WeaponProfile(Kind.OTHER);
	}

	public boolean canAttack() {
		return kind == Kind.SWORD || kind == Kind.AXE;
	}

	/** Style is opponent memory; weapon type shifts range/aim/shield preference. */
	public StylePolicy adjustPolicy(StylePolicy style) {
		StylePolicy base = style == null ? StylePolicy.DEFAULT : style;
		double range = Math.clamp((base.preferredRange() + preferredRange) * 0.5, 2.2, 2.95);
		float shield = kind == Kind.AXE ? base.shieldRate() + 0.10f : base.shieldRate();
		return new StylePolicy(range, base.aggression(), base.strafeBias(), base.comboLength(),
			shield < 0.0f ? 0.0f : Math.min(1.0f, shield), base.styleId());
	}

	public String label() {
		return switch (kind) {
			case SWORD -> "sword";
			case AXE -> "axe";
			case OTHER -> "other";
		};
	}
}
