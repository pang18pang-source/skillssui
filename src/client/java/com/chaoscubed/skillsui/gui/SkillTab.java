package com.chaoscubed.skillsui.gui;

import com.google.common.collect.Maps;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.advancements.AdvancementTabType;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * Direct duplicate of vanilla's AdvancementTab, using our own SkillWidget so we can add
 * getWidgetAt() for click-to-purchase support.
 */
public class SkillTab {
	private final Minecraft minecraft;
	private final SkillAdvancementsScreen screen;
	private final AdvancementTabType type;
	private final int index;
	private final AdvancementNode rootNode;
	private final DisplayInfo display;
	private final ItemStack icon;
	private final Component title;
	private final SkillWidget root;
	private final Map<AdvancementHolder, SkillWidget> widgets = Maps.newLinkedHashMap();
	private double scrollX;
	private double scrollY;
	private int minX = Integer.MAX_VALUE;
	private int minY = Integer.MAX_VALUE;
	private int maxX = Integer.MIN_VALUE;
	private int maxY = Integer.MIN_VALUE;
	private float fade;
	private boolean centered;
	@Nullable
	private SkillWidget hovered;
	private int viewportWidth = 234;
	private int viewportHeight = 113;
	private boolean hasSearchMatch;

	public void setViewportSize(int width, int height) {
		this.viewportWidth = width;
		this.viewportHeight = height;
	}

	public SkillTab(final Minecraft minecraft, final SkillAdvancementsScreen screen, final AdvancementTabType type, final int index,
					 final AdvancementNode rootNode, final DisplayInfo display) {
		this.minecraft = minecraft;
		this.screen = screen;
		this.type = type;
		this.index = index;
		this.rootNode = rootNode;
		this.display = display;
		this.icon = display.getIcon().create();
		this.title = display.getTitle();
		this.root = new SkillWidget(this, minecraft, rootNode, display);
		this.addWidget(this.root, rootNode.holder());
	}

	public AdvancementTabType getType() {
		return this.type;
	}

	public int getIndex() {
		return this.index;
	}

	public AdvancementNode getRootNode() {
		return this.rootNode;
	}

	public Component getTitle() {
		return this.title;
	}

	public DisplayInfo getDisplay() {
		return this.display;
	}

	public void tick(final int relativeMouseX, final int relativeMouseY) {
		boolean hovering = false;
		if (relativeMouseX > 0 && relativeMouseX < this.viewportWidth && relativeMouseY > 0 && relativeMouseY < this.viewportHeight) {
			int intScrollX = Mth.floor(this.scrollX);
			int intScrollY = Mth.floor(this.scrollY);

			for (SkillWidget widget : this.widgets.values()) {
				if (widget.isMouseOver(intScrollX, intScrollY, relativeMouseX, relativeMouseY)) {
					hovering = true;
					this.hovered = widget;
					break;
				}
			}
		}

		if (hovering) {
			this.fade = Mth.clamp(this.fade + 0.06F, 0.0F, 0.3F);
		} else {
			this.fade = Mth.clamp(this.fade - 0.12F, 0.0F, 1.0F);
			if (this.hovered != null) {
				this.hovered = null;
			}
		}
	}

	@Nullable
	public SkillWidget getWidgetAt(final int relativeMouseX, final int relativeMouseY) {
		if (relativeMouseX > 0 && relativeMouseX < this.viewportWidth && relativeMouseY > 0 && relativeMouseY < this.viewportHeight) {
			int intScrollX = Mth.floor(this.scrollX);
			int intScrollY = Mth.floor(this.scrollY);

			for (SkillWidget widget : this.widgets.values()) {
				if (widget.isMouseOver(intScrollX, intScrollY, relativeMouseX, relativeMouseY)) {
					return widget;
				}
			}
		}
		return null;
	}

	public void extractTab(final GuiGraphicsExtractor graphics, final int xo, final int yo, final int mouseX, final int mouseY, final boolean selected) {
		int tabX = xo + this.type.getX(this.index);
		int tabY = yo + this.type.getY(this.index);
		this.type.extractRenderState(graphics, tabX, tabY, selected, this.index);
		if (!selected && mouseX > tabX && mouseY > tabY && mouseX < tabX + this.type.getWidth() && mouseY < tabY + this.type.getHeight()) {
			graphics.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	public void extractIcon(final GuiGraphicsExtractor graphics, final int xo, final int yo) {
		this.type.extractIcon(graphics, xo, yo, this.index, this.icon);
	}

	/** Small gold dot in the corner of this tab's icon when a search is active and matched
	 * something in here, without switching to it - a cross-tab hint on top of the selected
	 * tab's own gold node outlines. */
	public void extractSearchIndicator(final GuiGraphicsExtractor graphics, final int xo, final int yo) {
		if (!this.hasSearchMatch) {
			return;
		}
		int tabX = xo + this.type.getX(this.index);
		int tabY = yo + this.type.getY(this.index);
		graphics.fill(tabX + this.type.getWidth() - 6, tabY + 2, tabX + this.type.getWidth() - 2, tabY + 6, 0xFFFFD700);
	}

	public void extractContents(final GuiGraphicsExtractor graphics, final int windowLeft, final int windowTop) {
		if (!this.centered) {
			this.scrollX = this.viewportWidth / 2 - (this.maxX + this.minX) / 2;
			this.scrollY = this.viewportHeight / 2 - (this.maxY + this.minY) / 2;
			this.centered = true;
		}

		graphics.enableScissor(windowLeft, windowTop, windowLeft + this.viewportWidth, windowTop + this.viewportHeight);
		graphics.pose().pushMatrix();
		graphics.pose().translate(windowLeft, windowTop);
		Identifier background = this.display.getBackground().<Identifier>map(ClientAsset.ResourceTexture::texturePath).orElse(TextureManager.INTENTIONAL_MISSING_TEXTURE);
		int intScrollX = Mth.floor(this.scrollX);
		int intScrollY = Mth.floor(this.scrollY);
		int left = intScrollX % 16;
		int top = intScrollY % 16;

		int tilesX = this.viewportWidth / 16 + 2;
		int tilesY = this.viewportHeight / 16 + 2;
		for (int x = -1; x <= tilesX; x++) {
			for (int y = -1; y <= tilesY; y++) {
				graphics.blit(RenderPipelines.GUI_TEXTURED, background, left + 16 * x, top + 16 * y, 0.0F, 0.0F, 16, 16, 16, 16);
			}
		}

		this.root.extractConnectivity(graphics, intScrollX, intScrollY, true);
		this.root.extractConnectivity(graphics, intScrollX, intScrollY, false);
		this.root.extractRenderState(graphics, intScrollX, intScrollY);
		graphics.pose().popMatrix();
		graphics.disableScissor();
	}

	public void extractTooltips(final GuiGraphicsExtractor graphics, final int xo, final int yo) {
		graphics.fill(0, 0, this.viewportWidth, this.viewportHeight, Mth.floor(this.fade * 255.0F) << 24);
		if (this.hovered != null) {
			int intScrollX = Mth.floor(this.scrollX);
			int intScrollY = Mth.floor(this.scrollY);
			this.hovered.extractHover(graphics, intScrollX, intScrollY, this.fade, xo, yo);
		}
	}

	public boolean isMouseOver(final int xo, final int yo, final double mx, final double my) {
		return this.type.isMouseOver(xo, yo, this.index, mx, my);
	}

	@Nullable
	public static SkillTab create(final Minecraft minecraft, final SkillAdvancementsScreen screen, int index, final AdvancementNode root) {
		Optional<DisplayInfo> display = root.advancement().display();
		if (display.isEmpty()) {
			return null;
		} else {
			for (AdvancementTabType type : AdvancementTabType.values()) {
				if (index < type.getMax()) {
					return new SkillTab(minecraft, screen, type, index, root, display.get());
				}

				index -= type.getMax();
			}

			return null;
		}
	}

	public void scroll(final double x, final double y) {
		if (this.canScrollHorizontally()) {
			this.scrollX = Mth.clamp(this.scrollX + x, -(this.maxX - this.viewportWidth), 0.0);
		}

		if (this.canScrollVertically()) {
			this.scrollY = Mth.clamp(this.scrollY + y, -(this.maxY - this.viewportHeight), 0.0);
		}
	}

	public boolean canScrollHorizontally() {
		return this.maxX - this.minX > this.viewportWidth;
	}

	public boolean canScrollVertically() {
		return this.maxY - this.minY > this.viewportHeight;
	}

	public void addAdvancement(final AdvancementNode node) {
		Optional<DisplayInfo> display = node.advancement().display();
		if (!display.isEmpty()) {
			SkillWidget widget = new SkillWidget(this, this.minecraft, node, display.get());
			this.addWidget(widget, node.holder());
		}
	}

	private void addWidget(final SkillWidget widget, final AdvancementHolder advancement) {
		this.widgets.put(advancement, widget);
		int x0 = widget.getX();
		int x1 = x0 + 28;
		int y0 = widget.getY();
		int y1 = y0 + 27;
		this.minX = Math.min(this.minX, x0);
		this.maxX = Math.max(this.maxX, x1);
		this.minY = Math.min(this.minY, y0);
		this.maxY = Math.max(this.maxY, y1);

		for (SkillWidget other : this.widgets.values()) {
			other.attachToParent();
		}
	}

	@Nullable
	public SkillWidget getWidget(final AdvancementHolder advancement) {
		return this.widgets.get(advancement);
	}

	@Nullable
	public SkillWidget getWidgetById(final Identifier id) {
		for (SkillWidget widget : this.widgets.values()) {
			if (widget.getId().equals(id)) {
				return widget;
			}
		}
		return null;
	}

	public SkillAdvancementsScreen getScreen() {
		return this.screen;
	}

	/** Applies a search query to every node in this tab: matches get a gold outline, everything
	 * else dims, and an empty query clears both back to normal. Returns whether anything in this
	 * tab matched, so the screen can mark other tabs with a hint dot without switching to them. */
	public boolean applySearch(final String query) {
		if (query.isEmpty()) {
			for (SkillWidget widget : this.widgets.values()) {
				widget.setSearchState(SkillWidget.SearchState.NONE);
			}
			this.hasSearchMatch = false;
			return false;
		}
		boolean anyMatch = false;
		for (SkillWidget widget : this.widgets.values()) {
			boolean matches = widget.matchesSearch(query);
			widget.setSearchState(matches ? SkillWidget.SearchState.MATCH : SkillWidget.SearchState.DIM);
			anyMatch |= matches;
		}
		this.hasSearchMatch = anyMatch;
		return anyMatch;
	}
}
