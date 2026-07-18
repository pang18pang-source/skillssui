package com.chaoscubed.skillsui.gui;

import com.google.common.collect.Maps;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.client.multiplayer.ClientAdvancements.Listener;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSeenAdvancementsPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

import com.chaoscubed.skillsui.PurchaseUpgradePayload;
import com.chaoscubed.skillsui.SkillsConfig;
import com.chaoscubed.skillsui.Upgrade;

import java.util.Map;
import java.util.Optional;

/**
 * Direct duplicate of vanilla's AdvancementsScreen, scoped to only the mod's own
 * "skillsui" advancement tree (a real skill tree) and with click-to-purchase wired in:
 * clicking an unearned node that's unlocked and affordable spends XP levels and buys it.
 * The window/tree viewport size is a genuine resize (SkillsConfig.guiScale), drawn as a
 * proper nine-slice of the vanilla window texture so corners/edges stay crisp instead of
 * stretching - not a render-transform zoom.
 */
public class SkillAdvancementsScreen extends Screen implements Listener {
	private static final Identifier WINDOW_LOCATION = Identifier.withDefaultNamespace("textures/gui/advancements/window.png");
	private static final int BASE_WIDTH = 252;
	private static final int BASE_HEIGHT = 140;
	private static final int CORNER = 10;
	private static final int WINDOW_INSIDE_X = 9;
	private static final int WINDOW_INSIDE_Y = 18;
	private static final int BASE_INSIDE_WIDTH = 234;
	private static final int BASE_INSIDE_HEIGHT = 113;
	private static final double SCROLL_SPEED = 16.0;
	private static final Component VERY_SAD_LABEL = Component.translatable("advancements.sad_label");
	private static final Component NO_ADVANCEMENTS_LABEL = Component.translatable("advancements.empty");
	private static final Component TITLE = Component.literal("Skills");
	@Nullable
	private Button doneButton;
	@Nullable
	private final Screen lastScreen;
	private int leftPos;
	private int topPos;
	private int windowWidth = BASE_WIDTH;

	public int getWindowRight() {
		return this.leftPos + this.windowWidth;
	}

	/** Clamps a tooltip's desired local x (relative to the tree's translated origin, i.e.
	 * leftPos+WINDOW_INSIDE_X) so the box of the given width always stays fully inside the
	 * window - a safety net on top of the leftSide flip heuristic, for the rare wide box that
	 * still doesn't fully fit on either side of a node near an edge. */
	public int clampTooltipLocalX(int desiredLocalX, int boxWidth) {
		int localLeftBound = -WINDOW_INSIDE_X;
		int localRightBound = this.windowWidth - WINDOW_INSIDE_X - boxWidth;
		if (localRightBound < localLeftBound) {
			return localLeftBound;
		}
		return Mth.clamp(desiredLocalX, localLeftBound, localRightBound);
	}

	private int windowHeight = BASE_HEIGHT;
	private int insideWidth = BASE_INSIDE_WIDTH;
	private int insideHeight = BASE_INSIDE_HEIGHT;
	private final ClientAdvancements advancements;
	private final Map<AdvancementHolder, SkillTab> tabs = Maps.newLinkedHashMap();
	@Nullable
	private SkillTab selectedTab;
	private boolean isScrolling;
	private String debugStatus = "no click yet";
	// Horizontal scroll offset for the tab strip above the window, in pixels - lets the tab
	// row hold more tabs than fit on screen at once instead of overflowing or wrapping.
	private static final int TAB_WIDTH = 28;
	private static final int TAB_STRIP_HEIGHT = 32;
	private static final int SEARCH_BOX_HEIGHT = 16;
	private double tabScrollX;
	@Nullable
	private EditBox searchBox;
	private String searchQuery = "";

	public SkillAdvancementsScreen(final ClientAdvancements advancements, @Nullable final Screen lastScreen) {
		super(TITLE);
		this.advancements = advancements;
		this.lastScreen = lastScreen;
	}

	protected void init() {
		this.tabs.clear();
		this.selectedTab = null;
		this.advancements.setListener(this);
		if (this.selectedTab == null && !this.tabs.isEmpty()) {
			SkillTab firstTab = this.tabs.values().iterator().next();
			this.advancements.setSelectedTab(firstTab.getRootNode().holder(), true);
		} else {
			this.advancements.setSelectedTab(this.selectedTab == null ? null : this.selectedTab.getRootNode().holder(), true);
		}

		this.doneButton = this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose()).width(200).build());
		this.searchBox = this.addRenderableWidget(new EditBox(this.font, 0, 0, 90, SEARCH_BOX_HEIGHT, Component.translatable("gui.recipebook.search_hint")));
		this.searchBox.setValue(this.searchQuery);
		this.searchBox.setResponder(this::applySearch);
		this.repositionElements();
	}

	/** Re-applies the current search text to every tab (not just the selected one) so switching
	 * tabs mid-search keeps highlighting correct, and other tabs can show a "something matched
	 * in here" hint dot without needing to be switched to. */
	private void applySearch(String rawQuery) {
		this.searchQuery = rawQuery;
		String query = rawQuery.trim().toLowerCase(java.util.Locale.ROOT);
		for (SkillTab tab : this.tabs.values()) {
			tab.applySearch(query);
		}
	}

	protected void repositionElements() {
		float scale = Math.max(1.0F, SkillsConfig.guiScale);
		this.windowWidth = Math.round(BASE_WIDTH * scale);
		this.windowHeight = Math.round(BASE_HEIGHT * scale);
		// Margins stay fixed in pixels (matching vanilla's 9px left/right, 18px/9px top/bottom)
		// so the content area absorbs all the extra space evenly instead of the border
		// growing lopsided as the window scales up.
		this.insideWidth = this.windowWidth - WINDOW_INSIDE_X - 9;
		this.insideHeight = this.windowHeight - WINDOW_INSIDE_Y - 9;

		this.leftPos = (this.width - this.windowWidth) / 2;
		this.topPos = (this.height - this.windowHeight) / 2;

		for (SkillTab tab : this.tabs.values()) {
			tab.setViewportSize(this.insideWidth, this.insideHeight);
		}
		this.tabScrollX = Mth.clamp(this.tabScrollX, 0, this.maxTabScroll());

		if (this.doneButton != null) {
			this.doneButton.setPosition((this.width - this.doneButton.getWidth()) / 2, this.topPos + this.windowHeight + 8);
		}
		if (this.searchBox != null) {
			// Sits in its own row directly above the tab strip so it never overlaps the tabs
			// regardless of how many there are or how far the strip is scrolled. Always reserves
			// the strip's height even for a single-tab tree (where the strip itself doesn't
			// render) rather than keying off tabs.size(), which can still be 0 the first time
			// this runs (tabs load in via listener callbacks after init(), not during it).
			this.searchBox.setPosition(this.leftPos + this.windowWidth - this.searchBox.getWidth(),
					this.topPos - TAB_STRIP_HEIGHT - SEARCH_BOX_HEIGHT - 2);
		}
	}

	public void onClose() {
		this.minecraft.gui.setScreen(this.lastScreen);
	}

	public void removed() {
		this.advancements.setListener(null);
		ClientPacketListener connection = this.minecraft.getConnection();
		if (connection != null) {
			connection.send(ServerboundSeenAdvancementsPacket.closedScreen());
		}
	}

	public void tick() {
		super.tick();
		if (this.selectedTab != null) {
			int mouseX = (int) this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow());
			int mouseY = (int) this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow());
			this.selectedTab.tick(mouseX - this.leftPos - WINDOW_INSIDE_X, mouseY - this.topPos - WINDOW_INSIDE_Y);
		}
		if (this.searchBox != null) {
			// Gated behind the Tree Search QoL node - checked every tick (not just once) so
			// buying it while this screen is already open makes the bar appear immediately,
			// and losing it (e.g. /skills reset) hides it and clears any active search.
			boolean owned = com.chaoscubed.skillsui.SkillsUiClient.isUpgradeOwned("tree_search");
			this.searchBox.visible = owned;
			this.searchBox.setEditable(owned);
			if (!owned && !this.searchQuery.isEmpty()) {
				this.searchBox.setValue("");
				this.applySearch("");
			}
		}
	}

	public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
		if (event.button() == 0) {
			double tabMouseX = event.x() + this.tabScrollX;
			for (SkillTab tab : this.tabs.values()) {
				if (tab.isMouseOver(this.leftPos, this.topPos, tabMouseX, event.y())) {
					this.advancements.setSelectedTab(tab.getRootNode().holder(), true);
					break;
				}
			}

			if (this.selectedTab != null) {
				int rx = (int) event.x() - this.leftPos - WINDOW_INSIDE_X;
				int ry = (int) event.y() - this.topPos - WINDOW_INSIDE_Y;
				SkillWidget clicked = this.selectedTab.getWidgetAt(rx, ry);
				if (clicked != null) {
					this.debugStatus = "clicked " + clicked.getId();
					this.tryPurchase(clicked.getId());
				} else {
					this.debugStatus = "click missed any widget";
				}
			}
		} else if (event.button() == 1 && this.selectedTab != null) {
			// Right-click: Undo Purchase. Always sends the packet regardless of local ownership
			// checks - the server is the sole authority on whether Undo Purchase is owned and
			// whether this node is actually the player's last purchase.
			int rx = (int) event.x() - this.leftPos - WINDOW_INSIDE_X;
			int ry = (int) event.y() - this.topPos - WINDOW_INSIDE_Y;
			SkillWidget clicked = this.selectedTab.getWidgetAt(rx, ry);
			if (clicked != null) {
				Optional<Upgrade> upgrade = Upgrade.ALL_UPGRADES.stream()
						.filter(u -> u.advancementId().equals(clicked.getId())).findFirst();
				if (upgrade.isEmpty()) {
					this.debugStatus = "no upgrade mapped for " + clicked.getId();
				} else {
					java.util.List<String> lastPurchaseIds = com.chaoscubed.skillsui.SkillsUiClient.getLastPurchaseIds();
					// Purely informational - the server re-checks this itself and is the real
					// authority, but this lets a mismatched right-click say exactly why instead
					// of silently sending a packet that's just going to get denied.
					if (!lastPurchaseIds.contains(upgrade.get().id())) {
						this.debugStatus = upgrade.get().id() + " is not one of your recent purchases (recent: "
								+ (lastPurchaseIds.isEmpty() ? "nothing" : String.join(", ", lastPurchaseIds)) + ")";
					} else {
						this.debugStatus = "sent undo for " + upgrade.get().id();
					}
					ClientPlayNetworking.send(new com.chaoscubed.skillsui.UndoLastPurchasePayload(upgrade.get().id()));
				}
			}
		}

		return super.mouseClicked(event, false);
	}

	private boolean isMouseOverTabStrip(double mouseX, double mouseY) {
		return this.tabs.size() > 1 && mouseX >= this.leftPos && mouseX <= this.leftPos + this.windowWidth
				&& mouseY >= this.topPos - TAB_STRIP_HEIGHT && mouseY <= this.topPos;
	}

	private int maxTabScroll() {
		int totalWidth = this.tabs.size() * TAB_WIDTH;
		return Math.max(0, totalWidth - this.windowWidth);
	}

	private boolean isDone(Identifier advancementId) {
		if (this.selectedTab == null) {
			return false;
		}
		AdvancementNode node = this.advancements.getTree().get(advancementId);
		SkillWidget widget = node != null ? this.getAdvancementWidget(node) : null;
		return widget != null && widget.isDone();
	}

	/** Whether an advancement counts as "unlocked" for the purpose of letting its children be
	 * purchased - a multi-tier node only needs its first tier owned, not isDone()'s "every tier
	 * maxed out". Mirrors SkillWidget#isChainLocked's own parent check; used here too since this
	 * is a second, independent gate before sending a purchase packet at all. */
	private boolean isParentUnlocked(Identifier advancementId) {
		if (this.selectedTab == null) {
			return false;
		}
		AdvancementNode node = this.advancements.getTree().get(advancementId);
		SkillWidget widget = node != null ? this.getAdvancementWidget(node) : null;
		return widget != null && widget.unlocksChildren();
	}

	private void tryPurchase(Identifier advancementId) {
		Optional<Upgrade> maybeUpgrade = Upgrade.ALL_UPGRADES.stream()
				.filter(u -> u.advancementId().equals(advancementId))
				.findFirst();
		if (maybeUpgrade.isEmpty()) {
			this.debugStatus = "no upgrade mapped for " + advancementId;
			return;
		}
		if (this.minecraft.player == null) {
			return;
		}
		Upgrade upgrade = maybeUpgrade.get();

		if (upgrade.isMultiTier()) {
			// Multi-tier nodes (e.g. Passive Income) stay clickable across many purchases -
			// each click buys the next tier server-side, which authoritatively checks parent
			// lock, per-tier cost, and whether it's already maxed out. Quick Buy's scroll-
			// configured count (if owned) rides along as a hint the server may cap Buy Max's
			// purchase to; it's ignored server-side unless Quick Buy is actually owned there too.
			this.debugStatus = "sent tier purchase for " + upgrade.id();
			ClientPlayNetworking.send(new PurchaseUpgradePayload(upgrade.id(), com.chaoscubed.skillsui.SkillsUiClient.getQuickBuyCount(upgrade.id())));
			return;
		}

		if (this.isDone(upgrade.advancementId())) {
			// Toggleable upgrades (e.g. Hidden Vein, Buy Max) stay clickable once owned -
			// re-clicking flips them on/off server-side instead of being purchased again.
			// Non-toggleable already-owned nodes still forward the click to the server so it can
			// play the "denied" sound - swallowing it here silently would mean that feedback
			// never fires.
			if (upgrade.oreChances().isEmpty() && !java.util.Set.of("buy_max", "auto_smelt", "vein_miner").contains(upgrade.id())) {
				this.debugStatus = upgrade.id() + " already done";
				ClientPlayNetworking.send(new PurchaseUpgradePayload(upgrade.id()));
				return;
			}
			this.debugStatus = "sent toggle for " + upgrade.id();
			ClientPlayNetworking.send(new PurchaseUpgradePayload(upgrade.id()));
			return;
		}
		AdvancementNode node = this.advancements.getTree().get(advancementId);
		AdvancementNode parentNode = node != null ? node.parent() : null;
		if (parentNode != null && !this.isParentUnlocked(parentNode.holder().id())) {
			this.debugStatus = upgrade.id() + " locked (parent not done)";
			return;
		}
		if (upgrade.requiredCriterion() != null) {
			SkillWidget widget = node != null ? this.getAdvancementWidget(node) : null;
			if (widget == null || !widget.isCriterionDone(upgrade.requiredCriterion())) {
				this.debugStatus = upgrade.id() + " requirement not met yet (" + upgrade.requiredCriterion() + ")";
				return;
			}
		}
		if (this.minecraft.player.experienceLevel < upgrade.cost()) {
			// Still forward to the server rather than swallowing it here - the server plays the
			// "denied" sound in this case, which wouldn't fire if the packet never went out.
			this.debugStatus = upgrade.id() + " too poor (" + this.minecraft.player.experienceLevel + "<" + upgrade.cost() + ")";
			ClientPlayNetworking.send(new PurchaseUpgradePayload(upgrade.id()));
			return;
		}

		this.debugStatus = "sent purchase for " + upgrade.id();
		ClientPlayNetworking.send(new PurchaseUpgradePayload(upgrade.id()));
	}

	public boolean mouseDragged(final MouseButtonEvent event, final double dx, final double dy) {
		if (event.button() != 0) {
			this.isScrolling = false;
			return false;
		} else {
			if (!this.isScrolling) {
				this.isScrolling = true;
			} else if (this.selectedTab != null) {
				this.selectedTab.scroll(dx, dy);
			}

			return true;
		}
	}

	public boolean mouseReleased(final MouseButtonEvent event) {
		this.isScrolling = false;
		return super.mouseReleased(event);
	}

	public boolean mouseScrolled(final double x, final double y, final double scrollX, final double scrollY) {
		if (this.isMouseOverTabStrip(x, y)) {
			double delta = (Math.abs(scrollX) > Math.abs(scrollY) ? scrollX : scrollY) * SCROLL_SPEED;
			this.tabScrollX = Mth.clamp(this.tabScrollX - delta, 0, this.maxTabScroll());
			return true;
		} else if (this.selectedTab != null) {
			// Quick Buy claims the scroll wheel while hovering an adjustable multi-tier node -
			// otherwise scrolling always pans the tree, same as before.
			int rx = (int) x - this.leftPos - WINDOW_INSIDE_X;
			int ry = (int) y - this.topPos - WINDOW_INSIDE_Y;
			SkillWidget hovered = this.selectedTab.getWidgetAt(rx, ry);
			if (hovered != null && hovered.isQuickBuyAdjustable()) {
				hovered.adjustQuickBuyCount(scrollY > 0 ? 1 : -1);
				return true;
			}
			this.selectedTab.scroll(scrollX * SCROLL_SPEED, scrollY * SCROLL_SPEED);
			return true;
		} else {
			return false;
		}
	}

	public boolean keyPressed(final KeyEvent event) {
		return super.keyPressed(event);
	}

	public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		graphics.nextStratum();
		this.extractInside(graphics);
		graphics.nextStratum();
		this.extractWindow(graphics, mouseX, mouseY);
		if (this.isScrolling && this.selectedTab != null) {
			if (this.selectedTab.canScrollHorizontally() && this.selectedTab.canScrollVertically()) {
				graphics.requestCursor(CursorTypes.RESIZE_ALL);
			} else if (this.selectedTab.canScrollHorizontally()) {
				graphics.requestCursor(CursorTypes.RESIZE_EW);
			} else if (this.selectedTab.canScrollVertically()) {
				graphics.requestCursor(CursorTypes.RESIZE_NS);
			}
		}

		this.extractTooltips(graphics, mouseX, mouseY);
	}

	private void extractInside(final GuiGraphicsExtractor graphics) {
		SkillTab tab = this.selectedTab;
		if (tab == null) {
			graphics.fill(this.leftPos + WINDOW_INSIDE_X, this.topPos + WINDOW_INSIDE_Y, this.leftPos + WINDOW_INSIDE_X + this.insideWidth,
					this.topPos + WINDOW_INSIDE_Y + this.insideHeight, -16777216);
			int midX = this.leftPos + WINDOW_INSIDE_X + this.insideWidth / 2;
			graphics.centeredText(this.font, NO_ADVANCEMENTS_LABEL, midX, this.topPos + WINDOW_INSIDE_Y + this.insideHeight / 2 - 9 / 2, -1);
			graphics.centeredText(this.font, VERY_SAD_LABEL, midX, this.topPos + WINDOW_INSIDE_Y + this.insideHeight - 9, -1);
		} else {
			tab.extractContents(graphics, this.leftPos + WINDOW_INSIDE_X, this.topPos + WINDOW_INSIDE_Y);
		}
	}

	/** Nine-slice draw of window.png so corners/edges stay crisp instead of stretching when resized. */
	private void extractWindowFrame(final GuiGraphicsExtractor graphics) {
		RenderPipeline pipeline = RenderPipelines.GUI_TEXTURED;
		int x = this.leftPos;
		int y = this.topPos;
		int w = this.windowWidth;
		int h = this.windowHeight;
		int edgeW = w - 2 * CORNER;
		int edgeH = h - 2 * CORNER;
		int texW = 256;
		int texH = 256;

		// corners (unstretched)
		graphics.blit(pipeline, WINDOW_LOCATION, x, y, 0, 0, CORNER, CORNER, CORNER, CORNER, texW, texH);
		graphics.blit(pipeline, WINDOW_LOCATION, x + w - CORNER, y, BASE_WIDTH - CORNER, 0, CORNER, CORNER, CORNER, CORNER, texW, texH);
		graphics.blit(pipeline, WINDOW_LOCATION, x, y + h - CORNER, 0, BASE_HEIGHT - CORNER, CORNER, CORNER, CORNER, CORNER, texW, texH);
		graphics.blit(pipeline, WINDOW_LOCATION, x + w - CORNER, y + h - CORNER, BASE_WIDTH - CORNER, BASE_HEIGHT - CORNER, CORNER, CORNER, CORNER, CORNER, texW, texH);

		// edges (stretched along one axis)
		graphics.blit(pipeline, WINDOW_LOCATION, x + CORNER, y, CORNER, 0, edgeW, CORNER, BASE_WIDTH - 2 * CORNER, CORNER, texW, texH);
		graphics.blit(pipeline, WINDOW_LOCATION, x + CORNER, y + h - CORNER, CORNER, BASE_HEIGHT - CORNER, edgeW, CORNER, BASE_WIDTH - 2 * CORNER, CORNER, texW, texH);
		graphics.blit(pipeline, WINDOW_LOCATION, x, y + CORNER, 0, CORNER, CORNER, edgeH, CORNER, BASE_HEIGHT - 2 * CORNER, texW, texH);
		graphics.blit(pipeline, WINDOW_LOCATION, x + w - CORNER, y + CORNER, BASE_WIDTH - CORNER, CORNER, CORNER, edgeH, CORNER, BASE_HEIGHT - 2 * CORNER, texW, texH);

		// middle (stretched both axes)
		graphics.blit(pipeline, WINDOW_LOCATION, x + CORNER, y + CORNER, CORNER, CORNER, edgeW, edgeH, BASE_WIDTH - 2 * CORNER, BASE_HEIGHT - 2 * CORNER, texW, texH);
	}

	public void extractWindow(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY) {
		if (SkillsConfig.showDebugOverlay) {
			graphics.text(this.font, "DEBUG: " + this.debugStatus, 4, 4, 0xFFFF5555, false);
		}
		this.extractWindowFrame(graphics);
		if (this.tabs.size() > 1) {
			// Tabs can outnumber what fits above the window, so the whole strip is scrolled
			// horizontally (tabScrollX) and clipped to the window's width instead of overflowing.
			graphics.enableScissor(this.leftPos, this.topPos - TAB_STRIP_HEIGHT, this.leftPos + this.windowWidth, this.topPos);
			graphics.pose().pushMatrix();
			graphics.pose().translate((float) -this.tabScrollX, 0);
			int tabMouseX = (int) (mouseX + this.tabScrollX);
			for (SkillTab tab : this.tabs.values()) {
				tab.extractTab(graphics, this.leftPos, this.topPos, tabMouseX, mouseY, tab == this.selectedTab);
			}

			for (SkillTab tab : this.tabs.values()) {
				tab.extractIcon(graphics, this.leftPos, this.topPos);
			}
			if (!this.searchQuery.isBlank()) {
				for (SkillTab tab : this.tabs.values()) {
					if (tab != this.selectedTab) {
						tab.extractSearchIndicator(graphics, this.leftPos, this.topPos);
					}
				}
			}
			graphics.pose().popMatrix();
			graphics.disableScissor();
		}

		graphics.text(this.font, this.selectedTab != null ? this.selectedTab.getTitle() : TITLE, this.leftPos + 8, this.topPos + 6, -12566464, false);

		if (this.minecraft.player != null) {
			Component level = Component.literal("Level " + this.minecraft.player.experienceLevel);
			graphics.text(this.font, level, this.leftPos + this.windowWidth - this.font.width(level) - 8, this.topPos + 6, -12566464, false);
		}
	}

	private void extractTooltips(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY) {
		if (this.selectedTab != null) {
			// SkillTab#extractTooltips has no scissor of its own - a node's hover box can flip
			// to render above the node when there's not enough room below it, which without
			// clipping here can bleed outside the window entirely (visible as a stray sliver
			// poking above the top border). Clip to the window bounds to match extractContents.
			graphics.enableScissor(this.leftPos, this.topPos, this.leftPos + this.windowWidth, this.topPos + this.windowHeight);
			graphics.pose().pushMatrix();
			graphics.pose().translate(this.leftPos + WINDOW_INSIDE_X, this.topPos + WINDOW_INSIDE_Y);
			graphics.nextStratum();
			this.selectedTab.extractTooltips(graphics, this.leftPos, this.topPos);
			graphics.pose().popMatrix();
			graphics.disableScissor();
		}

		if (this.tabs.size() > 1) {
			double tabMouseX = mouseX + this.tabScrollX;
			for (SkillTab tab : this.tabs.values()) {
				if (tab.isMouseOver(this.leftPos, this.topPos, tabMouseX, mouseY)) {
					graphics.setTooltipForNextFrame(this.font, tab.getTitle(), mouseX, mouseY);
				}
			}
		}
	}

	public void onAddAdvancementRoot(final AdvancementNode root) {
		if (!root.holder().id().getNamespace().equals("skillsui")) {
			return;
		}
		SkillTab tab = SkillTab.create(this.minecraft, this, this.tabs.size(), root);
		if (tab != null) {
			tab.setViewportSize(this.insideWidth, this.insideHeight);
			this.tabs.put(root.holder(), tab);
		}
	}

	public void onRemoveAdvancementRoot(final AdvancementNode root) {
	}

	public void onAddAdvancementTask(final AdvancementNode task) {
		SkillTab tab = this.getTab(task);
		if (tab != null) {
			tab.addAdvancement(task);
		}
	}

	public void onRemoveAdvancementTask(final AdvancementNode task) {
	}

	public void onUpdateAdvancementProgress(final AdvancementNode advancement, final AdvancementProgress progress) {
		SkillWidget widget = this.getAdvancementWidget(advancement);
		if (widget != null) {
			widget.setProgress(progress);
		}
	}

	public void onSelectedTabChanged(@Nullable final AdvancementHolder selectedTab) {
		this.selectedTab = this.tabs.get(selectedTab);
	}

	public void onAdvancementsCleared() {
		this.tabs.clear();
		this.selectedTab = null;
	}

	@Nullable
	public SkillWidget getAdvancementWidget(final AdvancementNode node) {
		SkillTab tab = this.getTab(node);
		return tab == null ? null : tab.getWidget(node.holder());
	}

	@Nullable
	private SkillTab getTab(final AdvancementNode node) {
		AdvancementNode root = node.root();
		return this.tabs.get(root.holder());
	}
}
