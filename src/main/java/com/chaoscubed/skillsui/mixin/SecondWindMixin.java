package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsLearning;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Second Wind": vanilla only preserves XP through death when keepInventory is on - this
 * restores it unconditionally for players who own the skill, regardless of that gamerule. */
@Mixin(ServerPlayer.class)
public class SecondWindMixin {
	@Inject(method = "restoreFrom", at = @At("TAIL"))
	private void skillsui$keepXpOnDeath(ServerPlayer oldPlayer, boolean keepEverything, CallbackInfo ci) {
		if (keepEverything || !SkillsLearning.isSecondWindOwned(oldPlayer)) {
			return;
		}
		ServerPlayer self = (ServerPlayer) (Object) this;
		self.experienceLevel = oldPlayer.experienceLevel;
		self.totalExperience = oldPlayer.totalExperience;
		self.experienceProgress = oldPlayer.experienceProgress;
	}
}
