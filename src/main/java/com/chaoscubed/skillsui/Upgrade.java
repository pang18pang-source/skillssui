package com.chaoscubed.skillsui;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.List;

/**
 * A single node in a skill's upgrade chain. Everything about it is data-driven:
 * - title/description/icon/parent come from data/skillsui/advancement/&lt;skillId&gt;/&lt;id&gt;.json
 * - cost/attribute/amount/operation come from data/skillsui/skill_upgrade/&lt;skillId&gt;/&lt;id&gt;.json
 * "Must buy the previous one first" is enforced using the advancement's own "parent" field,
 * not any ordering here - so a new skill needs zero Java changes, just those two JSON files.
 *
 * attribute is null for XP-boost nodes (JSON "attribute": "skillsui:xp_boost") since XP gain
 * isn't a real vanilla attribute - those instead carry a non-zero xpBoostPercent, applied by
 * PlayerXpBoostMixin instead of an AttributeModifier.
 *
 * requiredCriterion is null for normal nodes; when set (a "hidden quest" node), it names a
 * criterion on the matching advancement that must be completed through real gameplay before
 * the node can be purchased, on top of the usual parent-chain/cost checks. When requiredCriterion
 * is met, revealedTitle/revealedDescription (if set) replace the advancement's own mystery
 * title/hint on that same node.
 *
 * breedBonusPercent is non-zero for "double breed" nodes (JSON "attribute": "skillsui:double_breed")
 * since chance-of-extra-offspring isn't a real vanilla attribute either - applied by
 * AnimalBreedMixin instead of an AttributeModifier. tripleBreedBonusPercent is the same idea
 * for a second, independent roll (JSON "attribute": "skillsui:triple_breed") that only matters
 * once the double-breed roll already succeeded, giving a chance at a 3rd baby.
 *
 * greenThumbBonusPercent is non-zero for "green thumb" nodes (JSON "attribute": "skillsui:green_thumb")
 * - a chance for a fully-grown crop to drop an extra harvest, applied via a PlayerBlockBreakEvents
 * listener in SkillsMod instead of an AttributeModifier.
 *
 * oreChances is non-empty for "hidden vein" nodes (JSON "attribute": "skillsui:hidden_vein") -
 * each entry is an independent chance for a specific ore item to pop out when breaking a
 * stone-type block, applied via the same PlayerBlockBreakEvents listener as green thumb.
 * oreScope picks which stone family that applies to ("overworld" - the default - or "nether"),
 * so a nether-specific node's chances don't roll when mining overworld stone and vice versa.
 * Multiple owned nodes in the same scope stack (each rolled independently), which is how
 * a "more common" upgrade tier increases the overall odds without replacing the base tier.
 *
 * netherGoldLuckPercent is non-zero for "lucky in the nether" nodes
 * (JSON "attribute": "skillsui:nether_gold_luck") - a chance for Nether Gold Ore specifically
 * to drop a bonus gold ingot, applied via the same PlayerBlockBreakEvents listener in SkillsMod.
 *
 * growthSpeedPercent is non-zero for "faster breeding" nodes (JSON "attribute": "skillsui:fast_growth")
 * - shrinks how long a baby animal takes to grow up by this percent, applied by AnimalBreedMixin.
 * Multiple owned nodes stack (each shrinks what's left after the previous one).
 *
 * breedCooldownPercent is non-zero for "faster breeding cooldown" nodes
 * (JSON "attribute": "skillsui:breed_cooldown") - shrinks the vanilla 5-minute post-breeding
 * cooldown (setAge(6000) on both parents) by this percent, applied by AnimalBreedMixin.
 * Multiple owned nodes stack the same way as growthSpeedPercent.
 *
 * efficientEnchantPercent is non-zero for "efficient enchanter" nodes
 * (JSON "attribute": "skillsui:efficient_enchant") - a chance to not consume lapis lazuli
 * when enchanting, applied by EfficientEnchanterMixin.
 *
 * revealedFrame is optional and only meaningful alongside requiredCriterion/revealedTitle:
 * when set (a vanilla AdvancementType name - "task", "goal", or "challenge"), the client swaps
 * the node's frame shape/border to it once requiredCriterion is met, on top of the title/
 * description swap - e.g. a mystery node styled as a "challenge" (diamond frame) while locked,
 * settling into a normal "task" frame once solved.
 *
 * tradeDiscountPercent is non-zero for "trade scholar" nodes (JSON "attribute": "skillsui:trade_scholar")
 * - shrinks villager trade prices by this percent of the base cost, applied by TradeScholarMixin
 * the same way vanilla's own reputation/Hero-of-the-Village discounts work.
 *
 * passiveXpPerMinute is non-zero for "passive income" nodes (JSON "attribute": "skillsui:passive_xp")
 * - grants this many raw XP points once a minute regardless of what the player is doing,
 * applied by a ServerTickEvents listener in SkillsMod. Deliberately in points (not levels),
 * since it's meant to be a small trickle, not something that visibly levels you up on its own.
 *
 * maxTier is 1 for every normal single-purchase node. When set above 1 (any pseudo-attribute
 * can use this, not just passive_xp), the node becomes a "multi-purchase" node: clicking it
 * repeatedly buys one tier at a time (tracked as named criteria "tier1".."tierN" on the same
 * advancement, so vanilla's own X/Y progress display shows tier count for free), each tier
 * costing cost + costPerTier*(tierIndex-1), and the node's bonus effect (e.g. passiveXpPerMinute)
 * scales by however many tiers are currently owned. See SkillsMod's tier-purchase handling.
 */
public record Upgrade(String skillId, String id, int cost, Holder<Attribute> attribute, double amount,
					   AttributeModifier.Operation operation, double xpBoostPercent, String requiredCriterion,
					   String revealedTitle, String revealedDescription, double breedBonusPercent,
					   double tripleBreedBonusPercent, double greenThumbBonusPercent, List<OreChance> oreChances,
					   String oreScope, double netherGoldLuckPercent, double growthSpeedPercent,
					   double breedCooldownPercent, double efficientEnchantPercent, String revealedFrame,
					   double tradeDiscountPercent, double passiveXpPerMinute, int maxTier, int costPerTier) {

	public boolean isMultiTier() {
		return this.maxTier > 1;
	}

	public record OreChance(String item, double percent) {
	}

	public Identifier advancementId() {
		return Identifier.fromNamespaceAndPath("skillsui", this.skillId + "/" + this.id);
	}

	public Identifier modifierId() {
		return Identifier.fromNamespaceAndPath("skillsui", "upgrade_" + this.skillId + "_" + this.id);
	}

	public static final List<Upgrade> ALL_UPGRADES = UpgradeLoader.loadAll();
}
