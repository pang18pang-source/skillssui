package com.chaoscubed.skillsui;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

public class SkillsLearning {
	public static boolean isSecondWindOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"second_wind".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isFreeAnvilOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"free_anvil".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isBuyMaxOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"buy_max".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isQuickBuyOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"quick_buy".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isUndoPurchaseOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"undo_purchase".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isUndoPurchaseUpgraded(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"undo_purchase_plus".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isUndoPurchaseHistoryOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"undo_purchase_history".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isGrindstoneRefundOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"grindstone_refund".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static double totalEfficientEnchantChance(ServerPlayer player) {
		double total = 0.0;
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (upgrade.efficientEnchantPercent() == 0.0) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				total += upgrade.efficientEnchantPercent() / 100.0;
			}
		}
		return total;
	}

	/** How many of a multi-tier node's sequential "tier1".."tierN" criteria are done. Stops at
	 * the first missing tier since tiers are always bought in order. */
	public static int ownedTierCount(ServerPlayer player, Upgrade upgrade) {
		AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
		if (holder == null) {
			return 0;
		}
		var progress = player.getAdvancements().getOrStartProgress(holder);
		int count = 0;
		for (int tier = 1; tier <= upgrade.maxTier(); tier++) {
			var criterion = progress.getCriterion("tier" + tier);
			if (criterion == null || !criterion.isDone()) {
				break;
			}
			count++;
		}
		return count;
	}

}
