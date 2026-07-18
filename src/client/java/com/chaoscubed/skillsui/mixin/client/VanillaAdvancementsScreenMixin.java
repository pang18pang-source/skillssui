package com.chaoscubed.skillsui.mixin.client;

import net.minecraft.advancements.AdvancementNode;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Our combat skill tree is registered as real advancements (so purchases trigger real
 * toasts), but it should only ever appear in our own U-key screen - not vanilla's
 * L-key advancements screen.
 */
@Mixin(AdvancementsScreen.class)
public class VanillaAdvancementsScreenMixin {
	@Inject(method = "onAddAdvancementRoot", at = @At("HEAD"), cancellable = true)
	private void skillsui$hideCustomTree(AdvancementNode root, CallbackInfo ci) {
		if (root.holder().id().getNamespace().equals("skillsui")) {
			ci.cancel();
		}
	}
}
