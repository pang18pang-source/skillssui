package com.chaoscubed.skillsui;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Loads every data/skillsui/skill_upgrade/&lt;skillId&gt;/&lt;id&gt;.json bundled with the mod into
 * Upgrade instances. This is what makes adding a new skill purely a matter of JSON: drop
 * matching files here (cost/attribute/amount/operation) and under
 * data/skillsui/advancement/&lt;skillId&gt;/ (title/description/icon/parent chain) - no Java needed.
 */
public class UpgradeLoader {
	private static final Logger LOGGER = LoggerFactory.getLogger("SkillsUi");
	private static final Gson GSON = new Gson();

	public static List<Upgrade> loadAll() {
		List<Upgrade> result = new ArrayList<>();
		// In dev environments a mod's resources can be split across several root paths
		// (one per source set), so every root has to be checked, not just the first.
		for (Path root : FabricLoader.getInstance().getModContainer("skillsui").orElseThrow().getRootPaths()) {
			loadFrom(root.resolve("data/skillsui/skill_upgrade"), result);
		}
		return result;
	}

	private static void loadFrom(Path dir, List<Upgrade> result) {
		if (!Files.isDirectory(dir)) {
			return;
		}

		try (Stream<Path> paths = Files.walk(dir)) {
			for (Path file : paths.filter(p -> p.toString().endsWith(".json")).toList()) {
				try {
					UpgradeJson data = GSON.fromJson(Files.readString(file), UpgradeJson.class);
					String skillId = dir.relativize(file).getName(0).toString();
					String fileName = file.getFileName().toString();
					String id = fileName.substring(0, fileName.length() - ".json".length());

					if ("skillsui:xp_boost".equals(data.attribute())) {
						// Not a real attribute - "amount" here means a percent, applied by
						// PlayerXpBoostMixin instead of an AttributeModifier. When multi-tier,
						// SkillsXp sums amount * ownedTierCount instead of a flat per-node value.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								data.amount(), data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(), 0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, data.maxTier() > 0 ? data.maxTier() : 1, data.costPerTier()));
						continue;
					}

					if ("skillsui:double_breed".equals(data.attribute())) {
						// Not a real attribute - "breedBonusPercent" is a chance (0-100),
						// applied by AnimalBreedMixin instead of an AttributeModifier.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(), data.breedBonusPercent(), 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:triple_breed".equals(data.attribute())) {
						// Not a real attribute - "tripleBreedBonusPercent" is a second,
						// independent chance (0-100), applied by AnimalBreedMixin.
						// "breedBonusPercent" here is optional: it stacks onto the double-breed
						// chance too (e.g. this tier bumping 30% up to 40% on top of its own
						// 10% triple-chance roll), since totalDoubleBreedChance sums every
						// owned node's breedBonusPercent regardless of which pseudo-attribute it came from.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								data.breedBonusPercent(), data.tripleBreedBonusPercent(), 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:hidden_vein".equals(data.attribute())) {
						// Not a real attribute - "oreChances" is a list of independent
						// (item, percent) rolls, applied via the same PlayerBlockBreakEvents
						// listener in SkillsMod when breaking a stone-type block.
						List<Upgrade.OreChance> oreChances = data.oreChances() != null ? data.oreChances() : List.of();
						String oreScope = data.oreScope() != null ? data.oreScope() : "overworld";
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
							0.0, 0.0, 0.0, oreChances, oreScope, 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:second_wind".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in
						// SecondWindMixin. Keeping XP through death isn't expressible as an
						// AttributeModifier since it has to override vanilla's respawn copy logic.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:passive_income_speed".equals(data.attribute())) {
						// Not a real attribute - pure multi-tier ownership, checked by id in
						// SkillsLearning#passiveIncomeIntervalTicks. Each tier shrinks how often
						// the passive-income tick fires (2 seconds/tier, 60s down to 20s at max)
						// rather than changing how much XP each tick grants.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, data.maxTier() > 0 ? data.maxTier() : 1, data.costPerTier()));
						continue;
					}

					if ("skillsui:quick_buy".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked in
						// SkillsMod#tryPurchaseTier. Once owned, the client can send an explicit
						// tier count in PurchaseUpgradePayload (set by scrolling over a
						// multi-tier node) instead of Buy Max always buying every affordable tier.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:vein_miner".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in
						// SkillsMining#isVeinMinerOwned from a PlayerBlockBreakEvents.AFTER
						// listener in SkillsMod that flood-fills the connected ore vein.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:auto_smelt".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in
						// SkillsMining#isAutoSmeltOwned from a LootTableEvents.MODIFY_DROPS
						// listener in SkillsMod that swaps raw ore drops for their smelted form.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:tree_search".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked client-side (via
						// UpgradeOwnedPayload sync) by SkillAdvancementsScreen to gate whether
						// the search bar even shows up.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:undo_purchase_history".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in
						// SkillsMod to widen Undo Purchase's history from 1 entry to 3.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:undo_purchase_upgrade".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in
						// SkillsMod#tryUndoLastPurchase to bump the refund from 50% to 90%.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:undo_purchase".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked in
						// SkillsMod#tryUndoLastPurchase. Once owned, right-clicking the node you
						// most recently bought refunds 50% of its XP cost and reverts it.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:buy_max".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked in
						// SkillsMod#tryPurchaseTier. Once owned, clicking any multi-tier node
						// buys every affordable tier in one go instead of just the next one.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:free_anvil".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in
						// FreeAnvilMixin. Zeroing the anvil's XP level cost isn't expressible
						// as an AttributeModifier since it overrides a synced menu DataSlot.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:netherite_fortune".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in
						// SkillsMod's ancient debris listener. Vanilla Fortune doesn't apply
						// to ancient debris at all; owning this node is what turns it on.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:nether_gold_luck".equals(data.attribute())) {
						// Not a real attribute - "netherGoldLuckPercent" is a chance (0-100)
						// for Nether Gold Ore specifically to drop a bonus gold ingot, applied
						// via the same PlayerBlockBreakEvents listener in SkillsMod.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
							0.0, 0.0, 0.0, List.of(), "overworld", data.netherGoldLuckPercent(), 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:panic".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in SkillsMod's
						// AFTER_DAMAGE listener. A burst of Speed on taking damage isn't
						// expressible as an AttributeModifier since it's a reactive timed effect,
						// not a constant.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:berserker".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in the same
						// AFTER_DAMAGE listener as Panic, granting Strength instead of Speed.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:bow_speed".equals(data.attribute())) {
						// Not a real attribute - bow draw/crossbow charge speed isn't
						// attribute-driven in vanilla, so this is a pure multi-tier ownership
						// flag read by id in BowMasterySpeedMixin/CrossbowMasterySpeedMixin.
						// "amount" is the per-tier fractional speed bonus (0.15 = +15%/tier).
						result.add(new Upgrade(skillId, id, data.cost(), null, data.amount(), AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, data.maxTier() > 0 ? data.maxTier() : 1, data.costPerTier()));
						continue;
					}

					if ("skillsui:piercing_shot".equals(data.attribute())) {
						// Not a real attribute - arrow pierce level isn't attribute-driven in
						// vanilla, so this is a pure multi-tier ownership flag read by id in
						// PiercingShotMixin. "amount" is the per-tier pierce-level bonus (whole
						// numbers, e.g. 1.0 = +1 target pierced per tier).
						result.add(new Upgrade(skillId, id, data.cost(), null, data.amount(), AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, data.maxTier() > 0 ? data.maxTier() : 1, data.costPerTier()));
						continue;
					}

					if ("skillsui:bow_damage".equals(data.attribute())) {
						// Not a real attribute - bow/crossbow damage isn't attribute-driven in
						// vanilla, so this is a pure multi-tier ownership flag read by id in
						// BowMasteryDamageMixin. "amount" is the per-tier fractional damage bonus.
						result.add(new Upgrade(skillId, id, data.cost(), null, data.amount(), AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, data.maxTier() > 0 ? data.maxTier() : 1, data.costPerTier()));
						continue;
					}

					if ("skillsui:axeman".equals(data.attribute())) {
						// Not a real attribute - crit damage isn't attribute-driven in vanilla
						// (it's a hardcoded 1.5x multiplier inside Player#attack), so this is a
						// pure multi-tier ownership flag read by id in AxemanMixin. "amount" is
						// still passed through as the per-tier crit-multiplier bonus - safe to
						// store in the same field real-attribute upgrades use, since that field
						// is otherwise only ever read when attribute() is non-null.
						result.add(new Upgrade(skillId, id, data.cost(), null, data.amount(), AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, data.maxTier() > 0 ? data.maxTier() : 1, data.costPerTier()));
						continue;
					}

					if ("skillsui:fast_growth".equals(data.attribute())) {
						// Not a real attribute - "growthSpeedPercent" shrinks baby animals'
						// remaining growth time, applied by AnimalBreedMixin.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
							0.0, 0.0, 0.0, List.of(), "overworld", 0.0, data.growthSpeedPercent(), 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:breed_cooldown".equals(data.attribute())) {
						// Not a real attribute - "breedCooldownPercent" shrinks the vanilla
						// 5-minute post-breeding cooldown, applied by AnimalBreedMixin.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
							0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, data.breedCooldownPercent(), 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:efficient_enchant".equals(data.attribute())) {
						// Not a real attribute - "efficientEnchantPercent" is a chance (0-100)
						// to not consume lapis lazuli, applied by EfficientEnchanterMixin.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, data.efficientEnchantPercent(), data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:enchant_insight".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, synced to the client via
						// UpgradeOwnedPayload and checked by EnchantInsightMixin (client-only).
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:grindstone_refund".equals(data.attribute())) {
						// Not a real attribute - pure ownership flag, checked by id in
						// GrindstoneRefundMixin. Vanilla grindstone gives zero XP for
						// disenchanting; this refunds the full level value of what was removed.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, 1, 0));
						continue;
					}

					if ("skillsui:trade_scholar".equals(data.attribute())) {
						// Not a real attribute - "tradeDiscountPercent" shrinks villager trade
						// prices, applied by TradeScholarMixin.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), data.tradeDiscountPercent(), 0.0, 1, 0));
						continue;
					}

					if ("skillsui:passive_xp".equals(data.attribute())) {
						// Not a real attribute - "passiveXpPerMinute" is a small flat XP-point
						// trickle granted regardless of activity, applied via a ServerTickEvents
						// listener in SkillsMod.
						result.add(new Upgrade(skillId, id, data.cost(), null, 0.0, AttributeModifier.Operation.ADD_VALUE,
								0.0, data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(),
								0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, data.passiveXpPerMinute(), data.maxTier() > 0 ? data.maxTier() : 1, data.costPerTier()));
						continue;
					}

					Attribute attributeValue = BuiltInRegistries.ATTRIBUTE.getValue(Identifier.parse(data.attribute()));
					if (attributeValue == null) {
						LOGGER.error("Unknown attribute '{}' in {}, skipping", data.attribute(), file);
						continue;
					}
					Holder<Attribute> attribute = BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attributeValue);
					AttributeModifier.Operation operation = AttributeModifier.Operation.valueOf(data.operation().toUpperCase(Locale.ROOT));

					// When multi-tier, "amount" is the per-tier increment - tryPurchaseTier/
					// grantAll recompute the single permanent AttributeModifier as
					// amount * ownedTierCount on every tier purchase rather than adding a new
					// modifier per tier, so resetAll's single removeModifier(modifierId()) call
					// still cleanly undoes the whole stack.
					result.add(new Upgrade(skillId, id, data.cost(), attribute, data.amount(), operation, 0.0,
							data.requiredCriterion(), data.revealedTitle(), data.revealedDescription(), 0.0, 0.0, 0.0, List.of(), "overworld", 0.0, 0.0, 0.0, 0.0, data.revealedFrame(), 0.0, 0.0, data.maxTier() > 0 ? data.maxTier() : 1, data.costPerTier()));
				} catch (Exception e) {
					LOGGER.error("Failed to load skill upgrade {}", file, e);
				}
			}
		} catch (IOException e) {
			LOGGER.error("Failed to scan skill_upgrade directory {}", dir, e);
		}
	}
}
