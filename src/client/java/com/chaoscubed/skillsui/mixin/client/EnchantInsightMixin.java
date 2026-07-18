package com.chaoscubed.skillsui.mixin.client;

import com.chaoscubed.skillsui.SkillsUiClient;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** "Enchant Insight": vanilla only reveals an enchantment's true name in the hover tooltip
 * when the player can actually afford it (experienceLevel >= that slot's cost) - otherwise it
 * renders obfuscated. Redirecting every read of LocalPlayer.experienceLevel inside
 * extractBackground to an effectively-infinite value bypasses that affordability gate,
 * revealing the real name regardless of level. */
@Mixin(EnchantmentScreen.class)
public class EnchantInsightMixin {
	@Redirect(method = "extractBackground", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;experienceLevel:I"))
	private int skillsui$revealEnchantNames(LocalPlayer player) {
		if (SkillsUiClient.isUpgradeOwned("enchant_insight")) {
			return Integer.MAX_VALUE;
		}
		return player.experienceLevel;
	}
}
