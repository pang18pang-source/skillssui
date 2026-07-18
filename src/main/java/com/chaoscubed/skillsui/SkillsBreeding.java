package com.chaoscubed.skillsui;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

public class SkillsBreeding {
	public static double totalDoubleBreedChance(ServerPlayer player) {
		double total = 0.0;
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (upgrade.breedBonusPercent() == 0.0) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				total += upgrade.breedBonusPercent() / 100.0;
			}
		}
		return total;
	}

	public static double totalTripleBreedChance(ServerPlayer player) {
		double total = 0.0;
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (upgrade.tripleBreedBonusPercent() == 0.0) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				total += upgrade.tripleBreedBonusPercent() / 100.0;
			}
		}
		return total;
	}

	/** Fraction (0-1) shaved off a baby's remaining growth time; multiple owned tiers stack
	 * multiplicatively (each shrinks what's left after the previous one), so it approaches but
	 * never reaches instant growth. */
	public static double totalGrowthSpeedFraction(ServerPlayer player) {
		double remaining = 1.0;
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (upgrade.growthSpeedPercent() == 0.0) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				remaining *= (1.0 - upgrade.growthSpeedPercent() / 100.0);
			}
		}
		return 1.0 - remaining;
	}

	/** Fraction (0-1) shaved off the vanilla 5-minute post-breeding cooldown; stacks the same
	 * multiplicative way as totalGrowthSpeedFraction. */
	public static double totalCooldownReductionFraction(ServerPlayer player) {
		double remaining = 1.0;
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (upgrade.breedCooldownPercent() == 0.0) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				remaining *= (1.0 - upgrade.breedCooldownPercent() / 100.0);
			}
		}
		return 1.0 - remaining;
	}
}
