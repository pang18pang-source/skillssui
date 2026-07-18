package com.chaoscubed.skillsui;

import com.chaoscubed.skillsui.gui.SkillAdvancementsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class SkillsUiClient implements ClientModInitializer {
	private static final KeyMapping.Category CATEGORY =
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath("skillsui", "skills"));

	// Purely cosmetic mirror of each toggleable upgrade's server-side enabled state, kept in
	// sync via VeinStatePayload. Missing entry = enabled (matches the server's default).
	private static final Map<String, Boolean> veinEnabled = new ConcurrentHashMap<>();

	// Mirror of which upgrades the player owns, kept in sync via UpgradeOwnedPayload - lets
	// purely client-side mechanics (e.g. Enchant Insight) check ownership without reaching
	// into private ClientAdvancements fields.
	private static final Map<String, Boolean> upgradeOwned = new ConcurrentHashMap<>();

	// Quick Buy's per-node desired tier count, set by scrolling over a multi-tier node in the
	// skill tree. Purely client-side UI state (never synced) - only meaningful as a hint sent
	// along with the next purchase click, so it doesn't need to survive a disconnect/reconnect.
	private static final Map<String, Integer> quickBuyDesired = new ConcurrentHashMap<>();

	public static int getQuickBuyCount(String upgradeId) {
		return quickBuyDesired.getOrDefault(upgradeId, 1);
	}

	public static int adjustQuickBuyCount(String upgradeId, int delta, int max) {
		int updated = net.minecraft.util.Mth.clamp(getQuickBuyCount(upgradeId) + delta, 1, Math.max(1, max));
		quickBuyDesired.put(upgradeId, updated);
		return updated;
	}

	// The upgrade ids Undo Purchase would currently accept on right-click, most-recent-first,
	// kept in sync via LastPurchasePayload - 1 entry normally, up to 3 with Purchase History
	// owned. Lets the screen give an honest "not one of your last purchases" reason instead of
	// always sending a packet and finding out only from a denied sound.
	private static List<String> lastPurchaseIds = List.of();

	public static List<String> getLastPurchaseIds() {
		return lastPurchaseIds;
	}

	private static KeyMapping openSkillsKey;

	@Override
	public void onInitializeClient() {
		openSkillsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.skillsui.open",
				GLFW.GLFW_KEY_U,
				CATEGORY
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (openSkillsKey.consumeClick()) {
				if (client.gui.screen() == null && client.getConnection() != null) {
					client.setScreenAndShow(new SkillAdvancementsScreen(client.getConnection().getAdvancements(), null));
				}
			}
		});

		ClientPlayNetworking.registerGlobalReceiver(VeinStatePayload.TYPE,
				(payload, context) -> veinEnabled.put(payload.upgradeId(), payload.enabled()));

		ClientPlayNetworking.registerGlobalReceiver(UpgradeOwnedPayload.TYPE,
				(payload, context) -> upgradeOwned.put(payload.upgradeId(), payload.owned()));

		ClientPlayNetworking.registerGlobalReceiver(LastPurchasePayload.TYPE,
				(payload, context) -> lastPurchaseIds = payload.upgradeIds());
	}

	public static boolean isVeinEnabled(String upgradeId) {
		return veinEnabled.getOrDefault(upgradeId, true);
	}

	public static boolean isUpgradeOwned(String upgradeId) {
		return upgradeOwned.getOrDefault(upgradeId, false);
	}
}
