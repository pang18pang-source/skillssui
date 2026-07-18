package com.chaoscubed.skillsui;

/**
 * In-memory debug toggles for testing - not persisted to disk, resets each launch.
 * freePurchases/ignoreChainOrder only matter server-side; showDebugOverlay only matters
 * client-side (it just controls whether SkillAdvancementsScreen prints its status line).
 */
public class SkillsConfig {
	public static boolean freePurchases = false;
	public static boolean ignoreChainOrder = false;
	public static boolean showDebugOverlay = false;
	public static float guiScale = 1.5F;
}
