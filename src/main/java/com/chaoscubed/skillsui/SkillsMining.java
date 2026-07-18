package com.chaoscubed.skillsui;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SkillsMining {
	// In-memory per-player opt-out for toggleable upgrades (e.g. Hidden Vein). Deliberately
	// not tracked via advancement criteria: adding a second criterion to the same node would
	// change how many criteria it has, which skews AdvancementProgress#getPercent() (the
	// widget's progress-bar fill) even though the node itself is fully unlocked either way.
	// The client instead learns this purely cosmetic state via VeinStatePayload.
	private static final Map<UUID, Set<String>> disabledUpgradeIds = new HashMap<>();

	public static boolean isVeinEnabled(ServerPlayer player, String upgradeId) {
		Set<String> disabled = disabledUpgradeIds.get(player.getUUID());
		return disabled == null || !disabled.contains(upgradeId);
	}

	public static boolean toggleVein(ServerPlayer player, String upgradeId) {
		Set<String> disabled = disabledUpgradeIds.computeIfAbsent(player.getUUID(), id -> new HashSet<>());
		boolean wasEnabled = !disabled.contains(upgradeId);
		if (wasEnabled) {
			disabled.add(upgradeId);
		} else {
			disabled.remove(upgradeId);
		}
		return !wasEnabled;
	}

	public static void resetVein(ServerPlayer player, String upgradeId) {
		Set<String> disabled = disabledUpgradeIds.get(player.getUUID());
		if (disabled != null) {
			disabled.remove(upgradeId);
		}
	}

	public static List<Upgrade.OreChance> ownedOreChances(ServerPlayer player, String scope) {
		List<Upgrade.OreChance> result = new ArrayList<>();
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (upgrade.oreChances().isEmpty() || !upgrade.oreScope().equals(scope)) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()
					&& isVeinEnabled(player, upgrade.id())) {
				result.addAll(upgrade.oreChances());
			}
		}
		return result;
	}

	public static boolean isVeinMinerOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"vein_miner".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static boolean isAutoSmeltOwned(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (!"auto_smelt".equals(upgrade.id())) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				return true;
			}
		}
		return false;
	}

	public static double totalNetherGoldLuckChance(ServerPlayer player) {
		double total = 0.0;
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (upgrade.netherGoldLuckPercent() == 0.0) continue;
			AdvancementHolder holder = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (holder != null && player.getAdvancements().getOrStartProgress(holder).isDone()) {
				total += upgrade.netherGoldLuckPercent() / 100.0;
			}
		}
		return total;
	}
}
