package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsCombat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Vanilla's critical-hit bonus is a hardcoded 1.5x multiplier inside Player#attack, not an
 * AttributeModifier - @ModifyConstant intercepts that literal directly rather than needing to
 * guess the exact local variable slot it's assigned to (which @ModifyVariable would require).
 */
@Mixin(Player.class)
public class AxemanMixin {
	@ModifyConstant(method = "attack", constant = @Constant(floatValue = 1.5F))
	private float skillsui$axemanCritMultiplier(float original) {
		Player self = (Player) (Object) this;
		if (!(self instanceof ServerPlayer player)) {
			return original;
		}
		return original + SkillsCombat.axemanCritBonus(player);
	}
}
