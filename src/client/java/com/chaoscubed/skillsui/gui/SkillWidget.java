package com.chaoscubed.skillsui.gui;

import com.google.common.collect.Lists;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.advancements.AdvancementWidgetType;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

import com.chaoscubed.skillsui.Upgrade;

/**
 * Direct duplicate of vanilla's AdvancementWidget (client-only, package-private fields
 * meant no clean way to extend it), with several additions: getId() so the screen can map
 * a clicked widget back to an Upgrade for purchasing, chain-locking so each node only
 * appears once its advancement's parent has been bought, and a "reveal" mechanic where a
 * node's title/description swap once its requiredCriterion is met through real gameplay -
 * for hidden-quest nodes whose mystery title/hint get replaced by the real name once solved.
 */
public class SkillWidget {
	private static final Identifier TITLE_BOX_SPRITE = Identifier.withDefaultNamespace("advancements/title_box");
	private final SkillTab tab;
	private final AdvancementNode advancementNode;
	private final DisplayInfo display;
	private final ItemStack icon;
	private final List<FormattedCharSequence> titleLines;
	private final List<FormattedCharSequence> description;
	@Nullable
	private final List<FormattedCharSequence> revealedTitleLines;
	@Nullable
	private final List<FormattedCharSequence> revealedDescriptionLines;
	private final int width;
	private final Minecraft minecraft;
	private final Optional<Upgrade> upgrade;
	@Nullable
	private SkillWidget parent;
	private final List<SkillWidget> children = Lists.newArrayList();
	@Nullable
	private AdvancementProgress progress;
	private final int x;
	private final int y;

	public enum SearchState {NONE, MATCH, DIM}

	private SearchState searchState = SearchState.NONE;

	public void setSearchState(SearchState state) {
		this.searchState = state;
	}

	/** Case-insensitive substring match against this node's title (whichever one is currently
	 * showing - the mystery title before a hidden-quest node is solved, its revealed title
	 * after). Empty query never matches so callers can treat "no active search" uniformly. */
	public boolean matchesSearch(String query) {
		if (query.isEmpty()) {
			return false;
		}
		Component title = this.isRevealed() && this.upgrade.isPresent() && this.upgrade.get().revealedTitle() != null
				? Component.literal(this.upgrade.get().revealedTitle())
				: this.display.getTitle();
		return title.getString().toLowerCase(java.util.Locale.ROOT).contains(query);
	}

	public SkillWidget(final SkillTab tab, final Minecraft minecraft, final AdvancementNode advancementNode, final DisplayInfo display) {
		this.tab = tab;
		this.advancementNode = advancementNode;
		this.display = display;
		this.minecraft = minecraft;
		this.upgrade = Upgrade.ALL_UPGRADES.stream().filter(u -> u.advancementId().equals(advancementNode.holder().id())).findFirst();
		this.titleLines = minecraft.font.split(display.getTitle(), 163);
		this.x = Mth.floor(display.getX() * 28.0F);
		this.y = Mth.floor(display.getY() * 27.0F);
		int titleWidth = Math.max(this.titleLines.stream().mapToInt(minecraft.font::width).max().orElse(0), 80);
		int maxProgressWidth = this.getMaxProgressWidth() + this.getCostLabelWidth();
		int longestDescLine = 29 + titleWidth + maxProgressWidth;
		this.description = Language.getInstance()
				.getVisualOrder(
						this.findOptimalLines(
								ComponentUtils.mergeStyles(display.getDescription(), Style.EMPTY.withColor(display.getType().getChatColor())), longestDescLine
						)
				);

		for (FormattedCharSequence line : this.description) {
			longestDescLine = Math.max(longestDescLine, minecraft.font.width(line));
		}

		if (this.upgrade.isPresent() && this.upgrade.get().revealedTitle() != null) {
			Upgrade u = this.upgrade.get();
			this.revealedTitleLines = minecraft.font.split(Component.literal(u.revealedTitle()), 163);
			this.revealedDescriptionLines = u.revealedDescription() == null
					? List.of()
					: Language.getInstance().getVisualOrder(this.findOptimalLines(Component.literal(u.revealedDescription()), longestDescLine));
			for (FormattedCharSequence line : this.revealedDescriptionLines) {
				longestDescLine = Math.max(longestDescLine, minecraft.font.width(line));
			}
			for (FormattedCharSequence line : this.revealedTitleLines) {
				longestDescLine = Math.max(longestDescLine, minecraft.font.width(line) - 29 - maxProgressWidth);
			}
		} else {
			this.revealedTitleLines = null;
			this.revealedDescriptionLines = null;
		}

		this.width = longestDescLine + 3 + 5;
		this.icon = display.getIcon().create();
	}

	public Identifier getId() {
		return this.advancementNode.holder().id();
	}

	/** True once this node's mystery title/hint have been swapped for its revealed title/description. */
	public boolean isRevealed() {
		if (this.revealedTitleLines == null || this.upgrade.isEmpty()) {
			return false;
		}
		String criterion = this.upgrade.get().requiredCriterion();
		return criterion == null || this.isCriterionDone(criterion);
	}

	private List<FormattedCharSequence> activeTitleLines() {
		return this.isRevealed() ? this.revealedTitleLines : this.titleLines;
	}

	/** The frame shape/border to render - normally the advancement's own static type, but
	 * swaps to revealedFrame (if set) once a hidden-quest node is solved, e.g. settling from
	 * a "challenge" diamond frame into a normal "task" frame. */
	private AdvancementType activeFrameType() {
		if (this.isRevealed() && this.upgrade.isPresent() && this.upgrade.get().revealedFrame() != null) {
			try {
				return AdvancementType.valueOf(this.upgrade.get().revealedFrame().toUpperCase(java.util.Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
				// Fall through to the static type below.
			}
		}
		return this.display.getType();
	}

	private List<FormattedCharSequence> activeDescriptionLines() {
		return this.isRevealed() ? this.revealedDescriptionLines : this.description;
	}

	/**
	 * True if this node's advancement "parent" (root or a previous upgrade) hasn't been
	 * bought/awarded yet - meaning it shouldn't render, be clickable, or show a connecting
	 * line to it until that happens. Purely data-driven off the real advancement tree.
	 */
	public boolean isChainLocked() {
		if (this.upgrade.isEmpty()) {
			return false;
		}
		AdvancementNode parentNode = this.advancementNode.parent();
		if (parentNode == null) {
			return false;
		}
		SkillWidget parentWidget = this.tab.getWidgetById(parentNode.holder().id());
		return parentWidget == null || !parentWidget.unlocksChildren();
	}

	/** Whether this node counts as "bought" for the purpose of unlocking whatever's chained
	 * after it. A multi-tier parent (e.g. Learning Boost) only needs its first tier owned to
	 * unlock children - isDone() there means every tier maxed out, which would otherwise lock
	 * the rest of the chain behind buying all 20 tiers first. Public so the screen's own
	 * pre-click "is the parent unlocked" check (SkillAdvancementsScreen#tryPurchase) can use the
	 * same rule instead of a plain isDone() that would re-impose the all-tiers requirement. */
	public boolean unlocksChildren() {
		if (this.upgrade.isPresent() && this.upgrade.get().isMultiTier()) {
			return this.ownedTierCount() >= 1;
		}
		return this.isDone();
	}

	private int getCostLabelWidth() {
		if (this.upgrade.isEmpty()) {
			return 0;
		}
		Upgrade u = this.upgrade.get();
		int costWidth = this.minecraft.font.width("Cost: " + u.cost());
		int unlockedWidth = this.minecraft.font.width("Disabled | Unlocked");
		int width = Math.max(costWidth, unlockedWidth);
		if (u.isMultiTier()) {
			// Buy Max's preview text ("Buy N (cost)") can run longer than the plain "X/N"
			// label it replaces - reserve worst-case width (2-digit tier count, 4-digit cost)
			// up front so the box doesn't have to grow/clip once Buy Max is owned.
			width = Math.max(width, this.minecraft.font.width("Buy " + u.maxTier() + " (9999)"));
		}
		return width + 8;
	}

	private static final java.util.Set<String> TOGGLEABLE_IDS = java.util.Set.of("buy_max", "auto_smelt", "vein_miner");

	/** True for toggleable nodes (e.g. Hidden Vein, Buy Max, Auto-Smelt, Vein Miner) that stay
	 * clickable once owned - mirrors SkillsMod's own isToggleable(Upgrade) server-side. */
	private boolean isToggleable() {
		return this.upgrade.isPresent() && (!this.upgrade.get().oreChances().isEmpty() || TOGGLEABLE_IDS.contains(this.upgrade.get().id()));
	}

	/** True if scrolling over this node should adjust Quick Buy's desired tier count rather
	 * than panning the tree - only meaningful once the player owns Buy Max (enabled) and
	 * Quick Buy on top of it, on an unmaxed multi-tier node. */
	public boolean isQuickBuyAdjustable() {
		if (this.upgrade.isEmpty() || !this.upgrade.get().isMultiTier()) {
			return false;
		}
		if (this.ownedTierCount() >= this.upgrade.get().maxTier()) {
			return false;
		}
		return com.chaoscubed.skillsui.SkillsUiClient.isUpgradeOwned("buy_max")
				&& com.chaoscubed.skillsui.SkillsUiClient.isVeinEnabled("buy_max")
				&& com.chaoscubed.skillsui.SkillsUiClient.isUpgradeOwned("quick_buy");
	}

	/** Adjusts Quick Buy's desired tier count for this node by delta, clamped to [1, tiers
	 * remaining]. Only call after isQuickBuyAdjustable() is confirmed true. */
	public void adjustQuickBuyCount(int delta) {
		if (this.upgrade.isEmpty()) {
			return;
		}
		int remaining = this.upgrade.get().maxTier() - this.ownedTierCount();
		com.chaoscubed.skillsui.SkillsUiClient.adjustQuickBuyCount(this.upgrade.get().id(), delta, remaining);
	}

	/** How many of a multi-tier node's sequential "tier1".."tierN" criteria are done, read
	 * straight off the synced AdvancementProgress - stops at the first missing tier. */
	private int ownedTierCount() {
		if (this.upgrade.isEmpty()) {
			return 0;
		}
		int count = 0;
		int maxTier = this.upgrade.get().maxTier();
		for (int tier = 1; tier <= maxTier; tier++) {
			if (!this.isCriterionDone("tier" + tier)) {
				break;
			}
			count++;
		}
		return count;
	}

	@Nullable
	private Component costLabel() {
		if (this.upgrade.isEmpty()) {
			return null;
		}
		Upgrade u = this.upgrade.get();
		int playerLevel = this.minecraft.player != null ? this.minecraft.player.experienceLevel : 0;
		if (u.isMultiTier()) {
			int owned = this.ownedTierCount();
			if (owned >= u.maxTier()) {
				return Component.literal("Max").withStyle(style -> style.withColor(0xFFFFFF));
			}
			int nextTierCost = u.cost() + u.costPerTier() * owned;
			boolean canAffordNext = playerLevel >= nextTierCost;
			boolean buyMaxActive = canAffordNext && com.chaoscubed.skillsui.SkillsUiClient.isUpgradeOwned("buy_max")
					&& com.chaoscubed.skillsui.SkillsUiClient.isVeinEnabled("buy_max");
			if (buyMaxActive) {
				boolean quickBuy = com.chaoscubed.skillsui.SkillsUiClient.isUpgradeOwned("quick_buy");
				// Quick Buy's scroll-configured count caps the simulation below at a specific
				// tier count instead of "as many as affordable" - clamp to what's actually left
				// so scrolling past the top of the chain doesn't show a number bigger than what
				// a click could ever buy.
				int cap = quickBuy ? Math.min(u.maxTier(), owned + com.chaoscubed.skillsui.SkillsUiClient.getQuickBuyCount(u.id())) : u.maxTier();
				// Simulate exactly what one click would buy right now (each tier costs more than
				// the last, so this has to walk forward cumulatively rather than just dividing
				// remaining XP by the next tier's cost) instead of just showing the next tier alone.
				int simOwned = owned;
				int totalCost = 0;
				while (simOwned < cap) {
					int tierCost = u.cost() + u.costPerTier() * simOwned;
					if (playerLevel < totalCost + tierCost) {
						break;
					}
					totalCost += tierCost;
					simOwned++;
				}
				return Component.literal("Buy " + (simOwned - owned) + " (" + totalCost + ")").withStyle(style -> style.withColor(0x55FF55));
			}
			return Component.literal(owned + "/" + u.maxTier())
					.withStyle(style -> style.withColor(canAffordNext ? 0x55FF55 : 0xFF5555));
		}
		if (!this.isDone()) {
			boolean canAfford = playerLevel >= u.cost();
			return Component.literal("Cost: " + u.cost()).withStyle(style -> style.withColor(canAfford ? 0x55FF55 : 0xFF5555));
		}
		if (this.isToggleable()) {
			boolean enabled = com.chaoscubed.skillsui.SkillsUiClient.isVeinEnabled(u.id());
			return Component.literal((enabled ? "Enabled" : "Disabled") + " | Unlocked")
					.withStyle(style -> style.withColor(enabled ? 0x55FF55 : 0xFF5555));
		}
		return Component.literal("Unlocked").withStyle(style -> style.withColor(0xFFFFFF));
	}

	private int getMaxProgressWidth() {
		// Multi-tier nodes use many requirement groups internally to track tier purchases,
		// but we render our own short "X/N" label via costLabel() instead of vanilla's own
		// progress counter - reserving width for the latter here just bloats the box.
		if (this.upgrade.isPresent() && this.upgrade.get().isMultiTier()) {
			return 0;
		}
		int maxCriteraRequired = this.advancementNode.advancement().requirements().size();
		if (maxCriteraRequired <= 1) {
			return 0;
		} else {
			int spacing = 8;
			Component fakeMaxProgress = Component.translatable("advancements.progress", maxCriteraRequired, maxCriteraRequired);
			return this.minecraft.font.width(fakeMaxProgress) + 8;
		}
	}

	private static float getMaxWidth(final StringSplitter splitter, final List<FormattedText> input) {
		return (float) input.stream().mapToDouble(splitter::stringWidth).max().orElse(0.0);
	}

	private static final int[] TEST_SPLIT_OFFSETS = new int[]{0, 10, -10, 25, -25};

	private List<FormattedText> findOptimalLines(final Component input, final int preferredWidth) {
		StringSplitter splitter = this.minecraft.font.getSplitter();
		List<FormattedText> bestSplit = null;
		float bestDistance = Float.MAX_VALUE;

		for (int testMargin : TEST_SPLIT_OFFSETS) {
			List<FormattedText> testSplit = splitter.splitLines(input, preferredWidth - testMargin, Style.EMPTY);
			float distance = Math.abs(getMaxWidth(splitter, testSplit) - preferredWidth);
			if (distance <= 10.0F) {
				return testSplit;
			}

			if (distance < bestDistance) {
				bestDistance = distance;
				bestSplit = testSplit;
			}
		}

		return bestSplit;
	}

	@Nullable
	private SkillWidget getFirstVisibleParent(AdvancementNode node) {
		do {
			node = node.parent();
		} while (node != null && node.advancement().display().isEmpty());

		return node != null && !node.advancement().display().isEmpty() ? this.tab.getWidget(node.holder()) : null;
	}

	public void extractConnectivity(final GuiGraphicsExtractor graphics, final int xo, final int yo, final boolean background) {
		if (this.parent != null && !this.isChainLocked()) {
			int depX = xo + this.parent.x + 13;
			int splitX = xo + this.parent.x + 26 + 4;
			int depY = yo + this.parent.y + 13;
			int myX = xo + this.x + 13;
			int myY = yo + this.y + 13;
			int col = background ? -16777216 : -1;
			if (background) {
				graphics.horizontalLine(splitX, depX, depY - 1, col);
				graphics.horizontalLine(splitX + 1, depX, depY, col);
				graphics.horizontalLine(splitX, depX, depY + 1, col);
				graphics.horizontalLine(myX, splitX - 1, myY - 1, col);
				graphics.horizontalLine(myX, splitX - 1, myY, col);
				graphics.horizontalLine(myX, splitX - 1, myY + 1, col);
				graphics.verticalLine(splitX - 1, myY, depY, col);
				graphics.verticalLine(splitX + 1, myY, depY, col);
			} else {
				graphics.horizontalLine(splitX, depX, depY, col);
				graphics.horizontalLine(myX, splitX, myY, col);
				graphics.verticalLine(splitX, myY, depY, col);
			}
		}

		for (SkillWidget child : this.children) {
			child.extractConnectivity(graphics, xo, yo, background);
		}
	}

	public void extractRenderState(final GuiGraphicsExtractor graphics, final int xo, final int yo) {
		if ((!this.display.isHidden() || this.progress != null && this.progress.isDone()) && !this.isChainLocked()) {
			float amount = this.progress == null ? 0.0F : this.progress.getPercent();
			AdvancementWidgetType iconFrame = amount >= 1.0F ? AdvancementWidgetType.OBTAINED : AdvancementWidgetType.UNOBTAINED;

			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, iconFrame.frameSprite(this.activeFrameType()), xo + this.x + 3, yo + this.y, 26, 26);
			graphics.fakeItem(this.icon, xo + this.x + 8, yo + this.y + 5);

			if (this.searchState == SearchState.MATCH) {
				// A 1px gold outline just outside the 26x26 frame, drawn as four thin fills
				// rather than reusing blitSprite (no matching highlight sprite exists) - cheap
				// and scales fine since the frame size itself never changes.
				int x0 = xo + this.x + 2;
				int y0 = yo + this.y - 1;
				int x1 = x0 + 28;
				int y1 = y0 + 28;
				int gold = 0xFFFFD700;
				graphics.fill(x0, y0, x1, y0 + 1, gold);
				graphics.fill(x0, y1 - 1, x1, y1, gold);
				graphics.fill(x0, y0, x0 + 1, y1, gold);
				graphics.fill(x1 - 1, y0, x1, y1, gold);
			} else if (this.searchState == SearchState.DIM) {
				graphics.fill(xo + this.x + 3, yo + this.y, xo + this.x + 29, yo + this.y + 26, 0xA0000000);
			}
		}

		for (SkillWidget child : this.children) {
			child.extractRenderState(graphics, xo, yo);
		}
	}

	public int getWidth() {
		return this.width;
	}

	public void setProgress(final AdvancementProgress progress) {
		this.progress = progress;
	}

	public boolean isDone() {
		if (this.progress == null) {
			return false;
		}
		// For "hidden quest" nodes the advancement's overall isDone() reflects quest
		// completion (its "requirement" criterion), not purchase - "impossible" is the one
		// only grantUpgrade ever awards, so it's the true "owned" signal for those nodes.
		if (this.upgrade.isPresent() && this.upgrade.get().requiredCriterion() != null) {
			return this.isCriterionDone("impossible");
		}
		return this.progress.isDone();
	}

	public boolean isCriterionDone(String criterion) {
		if (this.progress == null) {
			return false;
		}
		var criterionProgress = this.progress.getCriterion(criterion);
		return criterionProgress != null && criterionProgress.isDone();
	}

	public void addChild(final SkillWidget widget) {
		this.children.add(widget);
	}

	public void extractHover(final GuiGraphicsExtractor graphics, final int xo, final int yo, final float fade, final int screenxo, final int screenyo) {
		Font font = this.minecraft.font;
		List<FormattedCharSequence> titleLines = this.activeTitleLines();
		List<FormattedCharSequence> descriptionLines = this.activeDescriptionLines();
		int titleBarHeight = 9 * titleLines.size() + 9 + 8;
		int titleTop = yo + this.y + (26 - titleBarHeight) / 2;
		int titleBarBottom = titleTop + titleBarHeight;
		int descriptionTextHeight = descriptionLines.size() * 9;
		int descriptionHeight = 6 + descriptionTextHeight;
		// Flip against the custom window's own right edge, not the full screen width - the
		// window is narrower than the screen and sits centered, so comparing against screen
		// width almost never triggers for a node near the window's right side, letting wide
		// tooltips (any node with a longish description, not just multi-tier ones) overflow
		// straight off the screen instead of flipping to the left in time.
		boolean leftSide = screenxo + xo + this.x + this.width + 26 >= this.tab.getScreen().getWindowRight();
		Component progressText = this.costLabel();
		int progressWidth = progressText == null ? 0 : font.width(progressText);
		boolean topSide = titleBarBottom + descriptionHeight >= 113;
		// Multi-tier nodes (e.g. Passive Income Boost) have N real OR'd requirement groups
		// under the hood so purchases can be tracked as named criteria - but vanilla's own
		// renderer reads that as "X% of sub-criteria collected" and paints a two-tone
		// partial-fill bar across the title, which looks broken for a repeatable-purchase
		// node. Force it to a normal single-tone bar instead: fully filled only once every
		// tier is bought, unfilled otherwise (regardless of how many tiers are done so far).
		float amount;
		if (this.upgrade.isPresent() && this.upgrade.get().isMultiTier()) {
			amount = this.ownedTierCount() >= this.upgrade.get().maxTier() ? 1.0F : 0.0F;
		} else {
			amount = this.progress == null ? 0.0F : this.progress.getPercent();
		}
		int firstHalfWidth = Mth.floor(amount * this.width);
		AdvancementWidgetType firstHalf;
		AdvancementWidgetType secondHalf;
		AdvancementWidgetType iconFrame;
		if (amount >= 1.0F) {
			firstHalfWidth = this.width / 2;
			firstHalf = AdvancementWidgetType.OBTAINED;
			secondHalf = AdvancementWidgetType.OBTAINED;
			iconFrame = AdvancementWidgetType.OBTAINED;
		} else if (firstHalfWidth < 2) {
			firstHalfWidth = this.width / 2;
			firstHalf = AdvancementWidgetType.UNOBTAINED;
			secondHalf = AdvancementWidgetType.UNOBTAINED;
			iconFrame = AdvancementWidgetType.UNOBTAINED;
		} else if (firstHalfWidth > this.width - 2) {
			firstHalfWidth = this.width / 2;
			firstHalf = AdvancementWidgetType.OBTAINED;
			secondHalf = AdvancementWidgetType.OBTAINED;
			iconFrame = AdvancementWidgetType.UNOBTAINED;
		} else {
			firstHalf = AdvancementWidgetType.OBTAINED;
			secondHalf = AdvancementWidgetType.UNOBTAINED;
			iconFrame = AdvancementWidgetType.UNOBTAINED;
		}

		int secondBarWidth = this.width - firstHalfWidth;
		int titleLeft = leftSide ? xo + this.x - this.width + 26 + 6 : xo + this.x;
		// The left/right flip above is only a heuristic - for a wide box on a node near either
		// tree edge, neither flip direction may fully fit. Clamp as a hard guarantee that the
		// box always stays fully inside the window regardless.
		titleLeft = this.tab.getScreen().clampTooltipLocalX(titleLeft, this.width);

		int backgroundHeight = titleBarHeight + descriptionHeight;
		if (!descriptionLines.isEmpty()) {
			if (topSide) {
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, TITLE_BOX_SPRITE, titleLeft, titleBarBottom - backgroundHeight, this.width, backgroundHeight);
			} else {
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, TITLE_BOX_SPRITE, titleLeft, titleTop, this.width, backgroundHeight);
			}
		}

		if (firstHalf != secondHalf) {
			graphics.blitSprite(
					RenderPipelines.GUI_TEXTURED, firstHalf.boxSprite(), 200, titleBarHeight, 0, 0, titleLeft, titleTop, firstHalfWidth, titleBarHeight
			);
			graphics.blitSprite(
					RenderPipelines.GUI_TEXTURED,
					secondHalf.boxSprite(),
					200,
					titleBarHeight,
					200 - secondBarWidth,
					0,
					titleLeft + firstHalfWidth,
					titleTop,
					secondBarWidth,
					titleBarHeight
			);
		} else {
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, firstHalf.boxSprite(), titleLeft, titleTop, this.width, titleBarHeight);
		}

		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, iconFrame.frameSprite(this.display.getType()), xo + this.x + 3, yo + this.y, 26, 26);
		// Both branches derive from the (possibly clamped) titleLeft rather than the raw
		// xo+this.x anchor, so the text always stays attached to its background box even when
		// the box had to be nudged to stay inside the window.
		int descriptionLeft = titleLeft + 5;
		if (leftSide) {
			this.extractMultilineText(graphics, titleLines, descriptionLeft, titleTop + 9, -1);
			if (progressText != null) {
				// Anchor directly off the icon's real screen position (xo+this.x), not off
				// titleLeft+this.width - that sum is invariantly xo+this.x+26+6 regardless of
				// this.width, so a width-based offset doesn't actually track the icon and was
				// letting the cost text run underneath it on nodes where the box got wide.
				int iconLeft = xo + this.x + 3;
				graphics.text(font, progressText, iconLeft - 6 - progressWidth, titleTop + 9, -1);
			}
		} else {
			this.extractMultilineText(graphics, titleLines, titleLeft + 32, titleTop + 9, -1);
			if (progressText != null) {
				graphics.text(font, progressText, titleLeft + this.width - progressWidth - 5, titleTop + 9, -1);
			}
		}

		if (topSide) {
			this.extractMultilineText(graphics, descriptionLines, descriptionLeft, titleTop - descriptionTextHeight + 1, -16711936);
		} else {
			this.extractMultilineText(graphics, descriptionLines, descriptionLeft, titleBarBottom, -16711936);
		}

		graphics.fakeItem(this.icon, xo + this.x + 8, yo + this.y + 5);
	}

	private void extractMultilineText(final GuiGraphicsExtractor graphics, final List<FormattedCharSequence> lines, final int x, final int y, final int color) {
		Font font = this.minecraft.font;

		for (int i = 0; i < lines.size(); i++) {
			graphics.text(font, lines.get(i), x, y + i * 9, color);
		}
	}

	public boolean isMouseOver(final int xo, final int yo, final int mouseX, final int mouseY) {
		if ((!this.display.isHidden() || this.progress != null && this.progress.isDone()) && !this.isChainLocked()) {
			int x0 = xo + this.x;
			int x1 = x0 + 26;
			int y0 = yo + this.y;
			int y1 = y0 + 26;
			return mouseX >= x0 && mouseX <= x1 && mouseY >= y0 && mouseY <= y1;
		} else {
			return false;
		}
	}

	public void attachToParent() {
		if (this.parent == null && this.advancementNode.parent() != null) {
			this.parent = this.getFirstVisibleParent(this.advancementNode);
			if (this.parent != null) {
				this.parent.addChild(this);
			}
		}
	}

	public int getY() {
		return this.y;
	}

	public int getX() {
		return this.x;
	}
}
