package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsBreeding;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.jspecify.annotations.Nullable;

@Mixin(Animal.class)
public class AnimalBreedMixin {
	@Nullable
	private static ServerPlayer breedingPlayer(Animal self, Animal mate) {
		ServerPlayer player = self.getLoveCause();
		return player != null ? player : mate.getLoveCause();
	}

	private static void applyGrowthSpeed(AgeableMob child, ServerPlayer player) {
		double fraction = SkillsBreeding.totalGrowthSpeedFraction(player);
		if (fraction <= 0.0) {
			return;
		}
		child.setAge((int) Math.round(child.getAge() * (1.0 - fraction)));
	}

	@Inject(method = "finalizeSpawnChildFromBreeding", at = @At("TAIL"))
	private void skillsui$fasterGrowthAndCooldown(ServerLevel level, Animal mate, AgeableMob child, CallbackInfo ci) {
		Animal self = (Animal) (Object) this;
		ServerPlayer player = breedingPlayer(self, mate);
		if (player == null) {
			return;
		}
		applyGrowthSpeed(child, player);

		// Vanilla just set both parents' age to 6000 (the 5-minute post-breeding cooldown,
		// see Animal#finalizeSpawnChildFromBreeding) right before this injection runs -
		// shrink it the same way growth speed shrinks a baby's remaining age.
		double cooldownFraction = SkillsBreeding.totalCooldownReductionFraction(player);
		if (cooldownFraction > 0.0) {
			self.setAge((int) Math.round(self.getAge() * (1.0 - cooldownFraction)));
			mate.setAge((int) Math.round(mate.getAge() * (1.0 - cooldownFraction)));
		}
	}

	@Inject(method = "spawnChildFromBreeding", at = @At("TAIL"))
	private void skillsui$maybeSpawnExtraChild(ServerLevel level, Animal mate, CallbackInfo ci) {
		Animal self = (Animal) (Object) this;
		ServerPlayer player = breedingPlayer(self, mate);
		if (player == null) {
			return;
		}

		double doubleChance = SkillsBreeding.totalDoubleBreedChance(player);
		if (doubleChance <= 0.0 || level.getRandom().nextDouble() >= doubleChance) {
			return;
		}

		AgeableMob secondChild = self.getBreedOffspring(level, mate);
		if (secondChild == null) {
			return;
		}
		secondChild.setBaby(true);
		secondChild.setPos(self.getX(), self.getY(), self.getZ());
		applyGrowthSpeed(secondChild, player);
		level.addFreshEntityWithPassengers(secondChild);

		// A 3rd baby is only ever possible once the 2nd one already happened, so this roll
		// is independent of and subsequent to the double-breed roll above.
		double tripleChance = SkillsBreeding.totalTripleBreedChance(player);
		if (tripleChance <= 0.0 || level.getRandom().nextDouble() >= tripleChance) {
			return;
		}

		AgeableMob thirdChild = self.getBreedOffspring(level, mate);
		if (thirdChild == null) {
			return;
		}
		thirdChild.setBaby(true);
		thirdChild.setPos(self.getX(), self.getY(), self.getZ());
		applyGrowthSpeed(thirdChild, player);
		level.addFreshEntityWithPassengers(thirdChild);
	}
}
