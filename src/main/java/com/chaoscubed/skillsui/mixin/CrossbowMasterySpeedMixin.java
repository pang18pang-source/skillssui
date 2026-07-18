package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsCombat;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** getChargeDuration takes the shooter directly, unlike bow's draw curve, so the speed bonus
 * can shrink the returned tick count directly for a skilled player. */
@Mixin(CrossbowItem.class)
public class CrossbowMasterySpeedMixin {
	@ModifyReturnValue(method = "getChargeDuration", at = @At("RETURN"))
	private static int skillsui$fasterCharge(int original, net.minecraft.world.item.ItemStack stack, LivingEntity shooter) {
		if (!(shooter instanceof ServerPlayer player)) {
			return original;
		}
		double bonus = SkillsCombat.bowSpeedBonus(player);
		if (bonus <= 0.0) {
			return original;
		}
		return Math.max(1, (int) Math.round(original / (1.0 + bonus)));
	}
}
