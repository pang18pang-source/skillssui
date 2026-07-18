package com.chaoscubed.skillsui.mixin.client;

import net.minecraft.advancements.AdvancementNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Same as VanillaAdvancementsScreenMixin, but for "Advancements Reloaded"'s own screen,
 * which is what the L key actually opens when that mod is installed. @Pseudo lets this
 * mixin silently no-op if that mod isn't present instead of crashing on missing class.
 */
@Pseudo
@Mixin(targets = "codes.atomys.advr.screens.AdvancementReloadedScreen", remap = false)
public class ReloadedAdvancementsScreenMixin {
	@Inject(method = "onAddAdvancementRoot", at = @At("HEAD"), cancellable = true)
	private void skillsui$hideCustomTree(AdvancementNode root, CallbackInfo ci) {
		if (root.holder().id().getNamespace().equals("skillsui")) {
			ci.cancel();
		}
	}
}
