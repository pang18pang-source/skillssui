package com.chaoscubed.skillsui;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

public class SkillsCombat {
	public static boolean isPanicOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"panic".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isBerserkerOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"berserker".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	/** Bonus added on top of vanilla's base 1.5x crit multiplier - amount * tiers owned, 0.0 if
	 * Axeman isn't owned at all (including when not present in ALL_UPGRADES). */
	public static float axemanCritBonus(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"axeman".equals(upgrade.id())) continue;
			return (float) (upgrade.amount() * SkillsLearning.ownedTierCount(player, upgrade));
		}
		return 0.0F;
	}

	/** True once a hidden-quest node's actual purchase flag ("impossible") is done - not
	 * isDone(), which would flip true the moment requiredCriterion fires, before purchase. */
	private static boolean isHiddenQuestBought(ServerPlayer player, Upgrade upgrade) {
		AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
		if (holder == null) {
			return false;
		}
		var owned = player.getAdvancements().getOrStartProgress(holder).getCriterion("impossible");
		return owned != null && owned.isDone();
	}

	/** Fractional bonus to bow/crossbow damage - Archer's amount * tiers owned (0.15 = +15%/tier),
	 * plus Arbalist's flat bonus on top once that hidden node is solved and bought. */
	public static double bowDamageBonus(ServerPlayer player) {
		double total = 0.0;
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if ("bow_mastery".equals(upgrade.id())) {
				total += upgrade.amount() * SkillsLearning.ownedTierCount(player, upgrade);
			} else if ("arbalist".equals(upgrade.id()) && isHiddenQuestBought(player, upgrade)) {
				total += upgrade.amount();
			}
		}
		return total;
	}

	/** Fractional bonus (0.15 = +15%) to bow draw / crossbow charge speed from Quick Draw -
	 * amount * tiers owned, 0.0 if not owned at all. */
	public static double bowSpeedBonus(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"power_shot".equals(upgrade.id())) continue;
			return upgrade.amount() * SkillsLearning.ownedTierCount(player, upgrade);
		}
		return 0.0;
	}

	/** Flat pierce bonus Arbalist grants on top of Piercing Shot - not driven by its JSON
	 * "amount" (that's spent on the bow-damage bonus instead), just a fixed capstone reward. */
	private static final int ARBALIST_PIERCE_BONUS = 5;

	/** Extra targets pierced - Piercing Shot's amount * tiers owned, plus Arbalist's flat +5 on
	 * top once that hidden node is solved and bought. */
	public static int piercingShotBonus(ServerPlayer player) {
		int total = 0;
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if ("piercing_shot".equals(upgrade.id())) {
				total += Math.round(upgrade.amount() * SkillsLearning.ownedTierCount(player, upgrade));
			} else if ("arbalist".equals(upgrade.id()) && isHiddenQuestBought(player, upgrade)) {
				total += ARBALIST_PIERCE_BONUS;
			}
		}
		return total;
	}
}
