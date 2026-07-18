package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsCombat;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** getPierceLevel() is read whenever the arrow resolves how many more entities it can still hit
 * this pass - boosting it here (rather than the private setPierceLevel) covers arrows from both
 * BowItem and CrossbowItem uniformly, same approach as BowMasteryDamageMixin. */
@Mixin(AbstractArrow.class)
public class PiercingShotMixin {
	@ModifyReturnValue(method = "getPierceLevel", at = @At("RETURN"))
	private byte skillsui$piercingShotBonus(byte original) {
		AbstractArrow self = (AbstractArrow) (Object) this;
		if (self.getOwner() instanceof ServerPlayer player) {
			return (byte) (original + SkillsCombat.piercingShotBonus(player));
		}
		return original;
	}
}
