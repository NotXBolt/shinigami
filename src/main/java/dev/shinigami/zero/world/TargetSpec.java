package dev.shinigami.zero.world;

import net.minecraft.world.entity.EntityType;

/** What the player told the guard to hunt. Never a random entity. */
public sealed interface TargetSpec permits TargetSpec.PlayerTarget, TargetSpec.MobTarget,
	TargetSpec.NearestTarget, TargetSpec.DefendTarget {

	String label();

	record PlayerTarget(String name) implements TargetSpec {
		@Override
		public String label() {
			return "player " + name;
		}
	}

	record MobTarget(String typeName, EntityType<?> type) implements TargetSpec {
		@Override
		public String label() {
			return "mob " + typeName;
		}
	}

	record NearestTarget() implements TargetSpec {
		@Override
		public String label() {
			return "nearest threat";
		}
	}

	record DefendTarget() implements TargetSpec {
		@Override
		public String label() {
			return "defend";
		}
	}
}
