package com.chaoscubed.skillsui;

/**
 * Raw shape of a data/skillsui/skill_upgrade/&lt;skillId&gt;/&lt;id&gt;.json file.
 * requiredCriterion is optional: if set, it names a criterion key (defined on the matching
 * advancement JSON, alongside "impossible") that must be completed through real gameplay
 * before the node becomes purchasable at all - for "hidden quest" style nodes.
 * revealedTitle/revealedDescription are optional: if set, the screen swaps the node's
 * displayed title/description to these once requiredCriterion is met, replacing whatever
 * mystery title/hint the advancement JSON shows beforehand - all on the same node.
 */
record UpgradeJson(int cost, String attribute, double amount, String operation, String requiredCriterion,
					String revealedTitle, String revealedDescription, double breedBonusPercent, double tripleBreedBonusPercent,
					double greenThumbBonusPercent, java.util.List<Upgrade.OreChance> oreChances, String oreScope,
					double netherGoldLuckPercent, double growthSpeedPercent, double breedCooldownPercent,
					double efficientEnchantPercent, String revealedFrame, double tradeDiscountPercent,
					double passiveXpPerMinute, int maxTier, int costPerTier) {
}
