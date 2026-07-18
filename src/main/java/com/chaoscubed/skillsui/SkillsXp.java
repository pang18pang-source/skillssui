package com.chaoscubed.skillsui;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

/** Sums up XP-boost percent from every owned "Learning"-style upgrade. */
public class SkillsXp {
	public static double totalBonus(ServerPlayer player) {
		double total = 0.0;
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (upgrade.xpBoostPercent() == 0.0) {
				continue;
			}
			if (upgrade.isMultiTier()) {
				total += upgrade.xpBoostPercent() / 100.0 * SkillsLearning.ownedTierCount(player, upgrade);
				continue;
			}
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				total += upgrade.xpBoostPercent() / 100.0;
			}
		}
		return total;
	}
}
