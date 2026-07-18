package com.chaoscubed.skillsui;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class SkillsMod implements ModInitializer {
	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("SkillsUi");

	/** A single recorded purchase, for Undo Purchase - tier is 0 for a single-tier node's
	 * purchase, or the tier number just bought for a multi-tier one. */
	private record LastPurchase(String upgradeId, int tier, int costPaid) {
	}

	/** Ordered most-recent-first. Only ever holds up to MAX_PURCHASE_HISTORY entries, but how
	 * many of those are actually undoable depends on whether the player owns Purchase History -
	 * see currentHistoryDepth. */
	private static final Map<UUID, List<LastPurchase>> lastPurchases = new HashMap<>();
	private static final int MAX_PURCHASE_HISTORY = 3;

	/** Auto-Smelt's raw-ore-to-smelted-result table - hardcoded rather than queried from the
	 * furnace RecipeManager, since the only items actually worth swapping (raw ore drops,
	 * ancient debris) are a short, stable, vanilla-defined list, and hardcoding avoids pulling
	 * in the recipe-input API just for four lookups. */
	private static final Map<net.minecraft.world.item.Item, net.minecraft.world.item.Item> AUTO_SMELT_RESULTS = Map.of(
			net.minecraft.world.item.Items.RAW_IRON, net.minecraft.world.item.Items.IRON_INGOT,
			net.minecraft.world.item.Items.RAW_GOLD, net.minecraft.world.item.Items.GOLD_INGOT,
			net.minecraft.world.item.Items.RAW_COPPER, net.minecraft.world.item.Items.COPPER_INGOT,
			net.minecraft.world.item.Items.ANCIENT_DEBRIS, net.minecraft.world.item.Items.NETHERITE_SCRAP
	);

	/** Vein Miner's cap on extra blocks broken per vein - bounds both server load and how far a
	 * single click can strip-mine, in case an ore vein happens to be huge or oddly connected. */
	private static final int VEIN_MINER_MAX_BLOCKS = 64;

	private static int currentHistoryDepth(ServerPlayer player) {
		return SkillsLearning.isUndoPurchaseHistoryOwned(player) ? MAX_PURCHASE_HISTORY : 1;
	}

	@Override
	public void onInitialize() {
		LOGGER.info("Loaded {} skill upgrades: {}", Upgrade.ALL_UPGRADES.size(),
				Upgrade.ALL_UPGRADES.stream().map(Upgrade::id).toList());

		PayloadTypeRegistry.serverboundPlay().register(PurchaseUpgradePayload.TYPE, PurchaseUpgradePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(UndoLastPurchasePayload.TYPE, UndoLastPurchasePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(VeinStatePayload.TYPE, VeinStatePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(UpgradeOwnedPayload.TYPE, UpgradeOwnedPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LastPurchasePayload.TYPE, LastPurchasePayload.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(PurchaseUpgradePayload.TYPE,
				(payload, context) -> tryPurchase(context.player(), payload.upgradeId(), payload.requestedTiers()));
		ServerPlayNetworking.registerGlobalReceiver(UndoLastPurchasePayload.TYPE,
				(payload, context) -> tryUndoLastPurchase(context.player(), payload.upgradeId()));

		// Every root advancement under the "skillsui" namespace is a pure structural anchor -
		// marking it "done" silently (show_toast/announce_to_chat are false in its JSON) is
		// what makes vanilla's visibility algorithm treat the whole skill tree as visible
		// instead of hidden. Discovering roots this way (rather than a hardcoded skill list)
		// means a new skill just needs its own JSON files - no Java changes.
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
			ServerPlayer player = listener.getPlayer();
			for (AdvancementHolder holder : server.getAdvancements().getAllAdvancements()) {
				if (holder.id().getNamespace().equals("skillsui") && holder.value().parent().isEmpty()
						&& !player.getAdvancements().getOrStartProgress(holder).isDone()) {
					player.getAdvancements().award(holder, "impossible");
				}
			}
			// Push current toggle state for every toggleable upgrade so the GUI reads
			// correctly right away instead of assuming "enabled" until the player clicks it.
			for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
				if (!isToggleable(upgrade)) continue;
				ServerPlayNetworking.send(player, new VeinStatePayload(upgrade.id(), SkillsMining.isVeinEnabled(player, upgrade.id())));
			}
			// Sync ownership for purely client-side mechanics (e.g. Enchant Insight) that need
			// to know without reaching into private client-side advancement fields.
			for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
				AdvancementHolder holder = server.getAdvancements().get(upgrade.advancementId());
				if (holder == null) continue;
				var ownedProgress = player.getAdvancements().getOrStartProgress(holder).getCriterion("impossible");
				if (ownedProgress != null && ownedProgress.isDone()) {
					ServerPlayNetworking.send(player, new UpgradeOwnedPayload(upgrade.id(), true));
				}
			}
			// lastPurchases is in-memory only (not persisted), so a fresh join always has
			// nothing undoable - tell the client explicitly rather than leaving it holding
			// whatever it last saw from a previous session.
			ServerPlayNetworking.send(player, new LastPurchasePayload(List.of()));
		});

		// "Arbalist" (the hidden node chained after Piercing Shot): its "requirement" criterion
		// can't be expressed as a normal advancement trigger/predicate since it depends on the
		// player having earned an entirely different, unrelated vanilla advancement
		// ("Arbalistic" - kill 5 unique mobs with one crossbow shot), not any in-game state a
		// predicate can read. Polled once a second per online player instead of hooked reactively,
		// since there's no clean event for "an unrelated advancement was just granted".
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) {
				return;
			}
			Identifier arbalistic = Identifier.withDefaultNamespace("adventure/arbalistic");
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				AdvancementHolder arbalist = server.getAdvancements().get(Identifier.fromNamespaceAndPath("skillsui", "combat/arbalist"));
				if (arbalist == null) {
					continue;
				}
				var requirement = player.getAdvancements().getOrStartProgress(arbalist).getCriterion("requirement");
				if (requirement != null && requirement.isDone()) {
					continue;
				}
				AdvancementHolder arbalisticHolder = server.getAdvancements().get(arbalistic);
				if (arbalisticHolder != null && player.getAdvancements().getOrStartProgress(arbalisticHolder).isDone()) {
					player.getAdvancements().award(arbalist, "requirement");
				}
			}
		});

		// "Panic" / "Berserker": taking damage gives a burst of Speed / Strength respectively -
		// independent nodes, both owned at once just stack their effects. Fabric's own
		// AFTER_DAMAGE event already does exactly this ("an entity just took real damage"), no
		// mixin needed.
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> {
			if (blocked || damageTaken <= 0.0F || !(entity instanceof ServerPlayer player)) {
				return;
			}
			if (SkillsCombat.isPanicOwned(player)) {
				player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED, 100, 1));
			}
			if (SkillsCombat.isBerserkerOwned(player)) {
				player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.STRENGTH, 100, 0));
			}
		});

		// "Auto-Smelt": raw ore drops come out already smelted. Hooked at the loot-table level
		// (not PlayerBlockBreakEvents like the other mining perks) since those only fire after
		// drops have already spawned in the world - MODIFY_DROPS is the actual Fabric hook for
		// changing what a block's loot table produces before it's spawned. Scoped to block loot
		// tables only (BLOCK_STATE param present) so it can't reach into chest/entity loot that
		// happens to contain the same raw-ore items.
		net.fabricmc.fabric.api.loot.v3.LootTableEvents.MODIFY_DROPS.register((key, context, drops) -> {
			if (context.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_STATE) == null) {
				return;
			}
			if (!(context.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY) instanceof ServerPlayer player)
					|| !SkillsMining.isAutoSmeltOwned(player) || !SkillsMining.isVeinEnabled(player, "auto_smelt")) {
				return;
			}
			for (int i = 0; i < drops.size(); i++) {
				net.minecraft.world.item.ItemStack stack = drops.get(i);
				net.minecraft.world.item.Item smelted = AUTO_SMELT_RESULTS.get(stack.getItem());
				if (smelted != null) {
					drops.set(i, new net.minecraft.world.item.ItemStack(smelted, stack.getCount()));
				}
			}
		});

		// "Vein Miner": breaking one ore breaks the whole connected vein at once. Uses
		// ServerLevel#destroyBlock directly for the extra blocks rather than going back through
		// ServerPlayerGameMode (which is what PlayerBlockBreakEvents actually hooks) - that both
		// sidesteps re-triggering this same listener recursively for every block in the vein,
		// and still runs the block's normal loot-table drop generation, so Auto-Smelt's
		// MODIFY_DROPS hook above applies to every vein-mined block exactly like a normal one.
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
				return;
			}
			net.minecraft.world.level.block.Block targetBlock = state.getBlock();
			// No unified "ores" block tag exists in this version's BlockTags, so fall back to
			// the registry id itself - every vanilla ore block's path ends in "_ore" (or is
			// exactly "ancient_debris"), which is a stable enough signal without needing a tag.
			String blockPath = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(targetBlock).getPath();
			boolean isOre = blockPath.endsWith("_ore") || blockPath.equals("ancient_debris");
			if (!isOre || !SkillsMining.isVeinMinerOwned(serverPlayer) || !SkillsMining.isVeinEnabled(serverPlayer, "vein_miner")) {
				return;
			}
			java.util.ArrayDeque<net.minecraft.core.BlockPos> queue = new java.util.ArrayDeque<>();
			java.util.Set<net.minecraft.core.BlockPos> visited = new java.util.HashSet<>();
			queue.add(pos);
			visited.add(pos);
			int brokenCount = 0;
			while (!queue.isEmpty() && brokenCount < VEIN_MINER_MAX_BLOCKS) {
				net.minecraft.core.BlockPos current = queue.poll();
				if (!current.equals(pos)) {
					serverLevel.destroyBlock(current, true, serverPlayer);
					brokenCount++;
				}
				for (net.minecraft.core.BlockPos neighbor : net.minecraft.core.BlockPos.betweenClosed(current.offset(-1, -1, -1), current.offset(1, 1, 1))) {
					net.minecraft.core.BlockPos neighborPos = neighbor.immutable();
					if (visited.contains(neighborPos) || !serverLevel.getBlockState(neighborPos).is(targetBlock)) {
						continue;
					}
					visited.add(neighborPos);
					queue.add(neighborPos);
				}
			}
		});

		// "Hidden Vein" (overworld/deepslate) and "Nether Vein" (netherrack/basalt) are scoped
		// separately - a nether-specific node's chances only roll in the nether and vice versa,
		// so the two ore tables never mix.
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
				return;
			}
			String scope;
			if (state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
					|| state.is(net.minecraft.tags.BlockTags.STONE_ORE_REPLACEABLES)
					|| state.is(net.minecraft.tags.BlockTags.DEEPSLATE_ORE_REPLACEABLES)) {
				scope = "overworld";
			} else if (state.is(net.minecraft.tags.BlockTags.BASE_STONE_NETHER)) {
				scope = "nether";
			} else {
				return;
			}
			for (Upgrade.OreChance oreChance : SkillsMining.ownedOreChances(serverPlayer, scope)) {
				if (serverLevel.getRandom().nextDouble() >= oreChance.percent() / 100.0) {
					continue;
				}
				var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.parse(oreChance.item()));
				if (item != null) {
					Block.popResource(serverLevel, pos, new net.minecraft.world.item.ItemStack(item));
				}
			}
		});

		// "Netherite Fortunate": vanilla Fortune has zero effect on ancient debris drops -
		// owning this node makes it actually count, giving 1-3 total netherite scrap with
		// Fortune III (extra roll capped at 2 regardless of a higher enchant level, since III is
		// the max). Bonus is netherite scrap, not another ancient debris block - a bonus debris
		// block can be placed back down and mined again for more free rolls, which scrap (not
		// placeable) can't be.
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
				return;
			}
			if (!state.is(net.minecraft.world.level.block.Blocks.ANCIENT_DEBRIS)) {
				return;
			}
			Optional<Upgrade> netheriteFortunate = Upgrade.ALL_UPGRADES.stream()
					.filter(u -> "netherite_fortunate".equals(u.id())).findFirst();
			if (netheriteFortunate.isEmpty()) {
				return;
			}
			AdvancementHolder netheriteAdvancement = serverLevel.getServer().getAdvancements().get(netheriteFortunate.get().advancementId());
			if (netheriteAdvancement == null) {
				return;
			}
			// Check the "impossible" criterion specifically (purchase state), not overall
			// isDone() - this node has a "requirement" quest criterion OR'd in too, which
			// would otherwise flip isDone() true the instant the quest fires, before purchase.
			var netheriteOwned = serverPlayer.getAdvancements().getOrStartProgress(netheriteAdvancement).getCriterion("impossible");
			if (netheriteOwned == null || !netheriteOwned.isDone()) {
				return;
			}
			var fortune = serverLevel.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
					.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.FORTUNE);
			int fortuneLevel = serverPlayer.getMainHandItem().getEnchantments().getLevel(fortune);
			if (fortuneLevel <= 0) {
				return;
			}
			int extra = serverLevel.getRandom().nextInt(Math.min(fortuneLevel, 2) + 1);
			for (int i = 0; i < extra; i++) {
				Block.popResource(serverLevel, pos, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_SCRAP));
			}
		});

		// "Lucky in the Nether": Nether Gold Ore specifically has a chance to drop a bonus
		// gold ingot on top of its normal gold nugget drops.
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
				return;
			}
			if (!state.is(net.minecraft.world.level.block.Blocks.NETHER_GOLD_ORE)) {
				return;
			}
			double chance = SkillsMining.totalNetherGoldLuckChance(serverPlayer);
			if (chance <= 0.0 || serverLevel.getRandom().nextDouble() >= chance) {
				return;
			}
			Block.popResource(serverLevel, pos, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT));
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
				dispatcher.register(Commands.literal("skills")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("reset").executes(ctx -> {
							ServerPlayer player = ctx.getSource().getPlayerOrException();
							resetAll(player);
							ctx.getSource().sendSuccess(() -> Component.literal("Reset all skills for " + player.getName().getString()), true);
							return Command.SINGLE_SUCCESS;
						}))
						.then(Commands.literal("all").executes(ctx -> {
							ServerPlayer player = ctx.getSource().getPlayerOrException();
							grantAll(player);
							ctx.getSource().sendSuccess(() -> Component.literal("Granted all skills for " + player.getName().getString()), true);
							return Command.SINGLE_SUCCESS;
						}))
						.then(Commands.literal("vein").executes(ctx -> {
							ServerPlayer player = ctx.getSource().getPlayerOrException();
							for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
								if (upgrade.oreChances().isEmpty()) continue;
								AdvancementHolder advancement = player.level().getServer().getAdvancements().get(upgrade.advancementId());
								if (advancement == null) continue;
								var ownedProgress = player.getAdvancements().getOrStartProgress(advancement).getCriterion("impossible");
								if (ownedProgress == null || !ownedProgress.isDone()) continue;
								boolean nowEnabled = SkillsMining.toggleVein(player, upgrade.id());
								ServerPlayNetworking.send(player, new VeinStatePayload(upgrade.id(), nowEnabled));
							}
							return Command.SINGLE_SUCCESS;
						}))
				));
	}

	private static final java.util.Set<String> TOGGLEABLE_IDS = java.util.Set.of("buy_max", "auto_smelt", "vein_miner");

	/** A node "stays clickable once owned and toggles instead" for two reasons: ore-vein nodes
	 * (their own opt-out) and a fixed set of standalone perks (Buy Max, Auto-Smelt, Vein Miner)
	 * whose behavior a player might want to turn off without losing the node itself (or, for
	 * Buy Max, without losing Quick Buy built on top of it). */
	private static boolean isToggleable(Upgrade upgrade) {
		return !upgrade.oreChances().isEmpty() || TOGGLEABLE_IDS.contains(upgrade.id());
	}

	private static void tryPurchase(ServerPlayer player, String upgradeId, int requestedTiers) {
		Optional<Upgrade> maybeUpgrade = Upgrade.ALL_UPGRADES.stream().filter(u -> u.id().equals(upgradeId)).findFirst();
		if (maybeUpgrade.isEmpty()) {
			return;
		}
		Upgrade upgrade = maybeUpgrade.get();

		AdvancementHolder advancement = player.level().getServer().getAdvancements().get(upgrade.advancementId());
		if (advancement == null) {
			return;
		}

		if (upgrade.isMultiTier()) {
			tryPurchaseTier(player, upgrade, advancement, requestedTiers);
			return;
		}

		// The "impossible" criterion (only ever awarded by a successful purchase, see
		// grantUpgrade) is the single source of truth for what's owned. Checking it directly
		// rather than the advancement's overall isDone() matters for "hidden quest" nodes,
		// where isDone() flips true the moment their real "requirement" criterion completes -
		// well before the node is actually purchased.
		var ownedProgress = player.getAdvancements().getOrStartProgress(advancement).getCriterion("impossible");
		if (ownedProgress != null && ownedProgress.isDone()) {
			// Toggleable upgrades (e.g. Hidden Vein, Buy Max) stay clickable once owned -
			// re-clicking flips them on/off instead of being purchased again.
			if (isToggleable(upgrade)) {
				boolean nowEnabled = SkillsMining.toggleVein(player, upgrade.id());
				ServerPlayNetworking.send(player, new VeinStatePayload(upgrade.id(), nowEnabled));
			} else {
				playDeniedSound(player);
			}
			return;
		}
		// "Must buy the previous one first" comes straight from the advancement's own JSON
		// "parent" field, not from any ordering in code.
		if (!SkillsConfig.ignoreChainOrder && !isParentUnlocked(player, advancement)) {
			return;
		}
		// "Hidden quest" nodes name a real criterion (completed through actual gameplay,
		// tracked alongside "impossible" on the same advancement) that must be met first.
		if (upgrade.requiredCriterion() != null) {
			var criterionProgress = player.getAdvancements().getOrStartProgress(advancement).getCriterion(upgrade.requiredCriterion());
			if (criterionProgress == null || !criterionProgress.isDone()) {
				return;
			}
		}
		if (!SkillsConfig.freePurchases && player.experienceLevel < upgrade.cost()) {
			playDeniedSound(player);
			return;
		}

		if (!SkillsConfig.freePurchases) {
			player.giveExperienceLevels(-upgrade.cost());
			// Force the XP sync packet out immediately instead of waiting for the server's
			// own per-tick lastSentExp diff check, so the "Level" number in the GUI updates
			// the instant the purchase goes through instead of lagging a tick behind.
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetExperiencePacket(
					player.experienceProgress, player.totalExperience, player.experienceLevel));
		}
		grantUpgrade(player, upgrade, advancement);
		pushLastPurchase(player, new LastPurchase(upgrade.id(), 0, upgrade.cost()));
		player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/** Pushes a new purchase onto the front of the player's history (trimmed to
	 * MAX_PURCHASE_HISTORY) and mirrors the currently-usable portion of it to the client via
	 * LastPurchasePayload, so a right-click can give an honest "that's not one of your last
	 * purchases" reason instead of always sending a packet and finding out only from a denied
	 * sound. */
	private static void pushLastPurchase(ServerPlayer player, LastPurchase purchase) {
		List<LastPurchase> history = lastPurchases.computeIfAbsent(player.getUUID(), id -> new ArrayList<>());
		history.add(0, purchase);
		while (history.size() > MAX_PURCHASE_HISTORY) {
			history.remove(history.size() - 1);
		}
		syncLastPurchases(player);
	}

	private static void syncLastPurchases(ServerPlayer player) {
		List<LastPurchase> history = lastPurchases.getOrDefault(player.getUUID(), List.of());
		int depth = Math.min(currentHistoryDepth(player), history.size());
		List<String> ids = history.subList(0, depth).stream().map(LastPurchase::upgradeId).toList();
		ServerPlayNetworking.send(player, new LastPurchasePayload(ids));
	}

	/** Feedback for a click that didn't buy anything - not enough XP, or the node/tier is
	 * already fully owned. Reuses the shield-block sound as a distinct "denied" cue, separate
	 * from the experience-orb pickup sound a successful purchase plays. */
	private static void playDeniedSound(ServerPlayer player) {
		player.level().playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/** True if this advancement's parent (if any) is bought/unlocked. A multi-tier parent (e.g.
	 * Learning Boost) only needs its first tier owned to unlock children - the advancement's own
	 * isDone() there means every tier maxed out, which would otherwise lock the rest of the
	 * chain behind buying all of a 19-20 tier node first. */
	private static boolean isParentUnlocked(ServerPlayer player, AdvancementHolder advancement) {
		Optional<Identifier> parentId = advancement.value().parent();
		if (parentId.isEmpty()) {
			return true;
		}
		AdvancementHolder parentAdvancement = player.level().getServer().getAdvancements().get(parentId.get());
		if (parentAdvancement == null) {
			return false;
		}
		Optional<Upgrade> parentUpgrade = Upgrade.ALL_UPGRADES.stream()
				.filter(u -> u.advancementId().equals(parentAdvancement.id())).findFirst();
		if (parentUpgrade.isPresent() && parentUpgrade.get().isMultiTier()) {
			return SkillsLearning.ownedTierCount(player, parentUpgrade.get()) >= 1;
		}
		return player.getAdvancements().getOrStartProgress(parentAdvancement).isDone();
	}

	/** Multi-tier purchase: normally buys exactly the next un-owned tier (tracked as a named
	 * criterion "tier1".."tierN" on the same advancement), at cost + costPerTier*(tiersOwned).
	 * Re-clicking the node after this just buys the next tier, until maxTier is reached.
	 * <p>
	 * With Buy Max owned and enabled (it's toggleable), a single click instead buys every tier
	 * it can afford in a row - still one at a time internally, since each tier's cost depends on
	 * how many are already owned - stopping the moment it can no longer afford the next one.
	 * With Quick Buy also owned, requestedTiers (set client-side by scrolling over the node)
	 * caps how many tiers a click buys instead of always going for the max affordable; it's
	 * ignored - treated as unlimited - unless Quick Buy is actually owned, so a stray/spoofed
	 * packet value can't be used to bypass the intended per-click limit. */
	private static void tryPurchaseTier(ServerPlayer player, Upgrade upgrade, AdvancementHolder advancement, int requestedTiers) {
		int owned = SkillsLearning.ownedTierCount(player, upgrade);
		if (owned >= upgrade.maxTier()) {
			playDeniedSound(player);
			return;
		}
		if (!SkillsConfig.ignoreChainOrder && !isParentUnlocked(player, advancement)) {
			return;
		}
		boolean buyMax = SkillsLearning.isBuyMaxOwned(player) && SkillsMining.isVeinEnabled(player, "buy_max");
		int tierLimit = (buyMax && requestedTiers > 0 && SkillsLearning.isQuickBuyOwned(player))
				? Math.min(upgrade.maxTier(), owned + requestedTiers)
				: upgrade.maxTier();
		int tiersBought = 0;
		int lastTierCost = 0;
		while (owned < tierLimit) {
			int effectiveCost = upgrade.cost() + upgrade.costPerTier() * owned;
			if (!SkillsConfig.freePurchases && player.experienceLevel < effectiveCost) {
				break;
			}
			if (!SkillsConfig.freePurchases) {
				player.giveExperienceLevels(-effectiveCost);
			}
			owned++;
			tiersBought++;
			lastTierCost = effectiveCost;
			player.getAdvancements().award(advancement, "tier" + owned);
			if (!buyMax) {
				break;
			}
		}
		if (tiersBought == 0) {
			playDeniedSound(player);
			return;
		}
		if (!SkillsConfig.freePurchases) {
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetExperiencePacket(
					player.experienceProgress, player.totalExperience, player.experienceLevel));
		}
		player.getAdvancements().flushDirty(player, true);
		applyMultiTierAttribute(player, upgrade, owned);
		// Undo Purchase only ever reverts the single last tier bought, even if Buy Max just
		// bought several at once in this click - undoing a whole Buy Max batch would need to
		// remember every tier's individual cost, and one-tier-at-a-time keeps the refund simple.
		pushLastPurchase(player, new LastPurchase(upgrade.id(), owned, lastTierCost));
		player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/** For multi-tier nodes on a real vanilla attribute (e.g. Prospector Boost's mining
	 * efficiency), recomputes the single permanent modifier as amount * tiersOwned rather than
	 * stacking a new modifier per tier - keeps resetAll's single removeModifier(modifierId())
	 * call sufficient to undo the whole stack. No-op for pseudo-attribute nodes (e.g. xp_boost),
	 * which read ownedTierCount directly instead (see SkillsXp). */
	private static void applyMultiTierAttribute(ServerPlayer player, Upgrade upgrade, int tiersOwned) {
		if (upgrade.attribute() == null) {
			return;
		}
		AttributeInstance instance = player.getAttribute(upgrade.attribute());
		if (instance != null) {
			instance.addOrReplacePermanentModifier(new AttributeModifier(upgrade.modifierId(), upgrade.amount() * tiersOwned, upgrade.operation()));
		}
	}

	/** Right-click handler for Undo Purchase: reverts one of the player's recent purchases
	 * (whichever node it was, single-tier or one tier of a multi-tier node) and refunds 50%
	 * (90% with Better Refunds) of what it cost. Only searches within currentHistoryDepth - 1
	 * entry (the single last purchase) normally, or up to 3 with Purchase History owned.
	 * Clicking anything outside that window is a no-op (denied sound). */
	private static void tryUndoLastPurchase(ServerPlayer player, String clickedUpgradeId) {
		if (!SkillsLearning.isUndoPurchaseOwned(player)) {
			playDeniedSound(player);
			return;
		}
		List<LastPurchase> history = lastPurchases.getOrDefault(player.getUUID(), List.of());
		int depth = Math.min(currentHistoryDepth(player), history.size());
		LastPurchase last = history.subList(0, depth).stream()
				.filter(p -> p.upgradeId().equals(clickedUpgradeId)).findFirst().orElse(null);
		if (last == null) {
			playDeniedSound(player);
			return;
		}
		Optional<Upgrade> maybeUpgrade = Upgrade.ALL_UPGRADES.stream().filter(u -> u.id().equals(last.upgradeId())).findFirst();
		if (maybeUpgrade.isEmpty()) {
			return;
		}
		Upgrade upgrade = maybeUpgrade.get();
		AdvancementHolder advancement = player.level().getServer().getAdvancements().get(upgrade.advancementId());
		if (advancement == null) {
			return;
		}

		if (upgrade.isMultiTier()) {
			int owned = SkillsLearning.ownedTierCount(player, upgrade);
			if (owned != last.tier()) {
				// State has moved on since the recorded purchase (e.g. reset elsewhere) - bail
				// rather than revoke a tier that may no longer be the actual top one.
				playDeniedSound(player);
				return;
			}
			player.getAdvancements().revoke(advancement, "tier" + owned);
			player.getAdvancements().flushDirty(player, true);
			applyMultiTierAttribute(player, upgrade, owned - 1);
		} else {
			if (upgrade.attribute() != null) {
				AttributeInstance instance = player.getAttribute(upgrade.attribute());
				if (instance != null) {
					instance.removeModifier(upgrade.modifierId());
				}
			}
			// Only "impossible" (the purchase flag) is revoked - a hidden-quest node's real
			// requiredCriterion reflects gameplay actually completed, not the purchase, so it
			// stays met and the node stays revealed.
			player.getAdvancements().revoke(advancement, "impossible");
			player.getAdvancements().flushDirty(player, true);
			ServerPlayNetworking.send(player, new UpgradeOwnedPayload(upgrade.id(), false));
		}

		if (!SkillsConfig.freePurchases) {
			double refundFraction = SkillsLearning.isUndoPurchaseUpgraded(player) ? 0.9 : 0.5;
			player.giveExperienceLevels((int) Math.round(last.costPaid() * refundFraction));
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetExperiencePacket(
					player.experienceProgress, player.totalExperience, player.experienceLevel));
		}
		lastPurchases.getOrDefault(player.getUUID(), List.of()).remove(last);
		syncLastPurchases(player);
		player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	private static void grantUpgrade(ServerPlayer player, Upgrade upgrade, AdvancementHolder advancement) {
		if (upgrade.attribute() != null) {
			AttributeInstance instance = player.getAttribute(upgrade.attribute());
			if (instance != null) {
				instance.addOrReplacePermanentModifier(new AttributeModifier(upgrade.modifierId(), upgrade.amount(), upgrade.operation()));
			}
		}

		player.getAdvancements().award(advancement, "impossible");
		// Force the sync packet out now instead of waiting for the next tick's automatic
		// flush, so the client sees the update the instant the purchase goes through.
		player.getAdvancements().flushDirty(player, true);
		ServerPlayNetworking.send(player, new UpgradeOwnedPayload(upgrade.id(), true));
	}

	private static void grantAll(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			AdvancementHolder advancement = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (advancement == null) {
				continue;
			}
			if (upgrade.isMultiTier()) {
				for (int tier = SkillsLearning.ownedTierCount(player, upgrade) + 1; tier <= upgrade.maxTier(); tier++) {
					player.getAdvancements().award(advancement, "tier" + tier);
				}
				player.getAdvancements().flushDirty(player, true);
				applyMultiTierAttribute(player, upgrade, upgrade.maxTier());
				continue;
			}
			var ownedProgress = player.getAdvancements().getOrStartProgress(advancement).getCriterion("impossible");
			if (ownedProgress == null || !ownedProgress.isDone()) {
				grantUpgrade(player, upgrade, advancement);
			}
		}
	}

	private static void resetAll(ServerPlayer player) {
		for (Upgrade upgrade : Upgrade.ALL_UPGRADES) {
			if (upgrade.attribute() != null) {
				AttributeInstance instance = player.getAttribute(upgrade.attribute());
				if (instance != null) {
					instance.removeModifier(upgrade.modifierId());
				}
			}

			AdvancementHolder advancement = player.level().getServer().getAdvancements().get(upgrade.advancementId());
			if (advancement != null) {
				if (upgrade.isMultiTier()) {
					for (int tier = 1; tier <= upgrade.maxTier(); tier++) {
						player.getAdvancements().revoke(advancement, "tier" + tier);
					}
					continue;
				}
				player.getAdvancements().revoke(advancement, "impossible");
				// "Hidden quest" nodes also need their real gameplay criterion revoked, or
				// the title/description would stay revealed instead of going back to mystery.
				if (upgrade.requiredCriterion() != null) {
					player.getAdvancements().revoke(advancement, upgrade.requiredCriterion());
				}
				// Toggleable upgrades reset back to enabled.
				if (isToggleable(upgrade)) {
					SkillsMining.resetVein(player, upgrade.id());
					ServerPlayNetworking.send(player, new VeinStatePayload(upgrade.id(), true));
				}
				ServerPlayNetworking.send(player, new UpgradeOwnedPayload(upgrade.id(), false));
			}
		}
		player.getAdvancements().flushDirty(player, true);
	}
}
