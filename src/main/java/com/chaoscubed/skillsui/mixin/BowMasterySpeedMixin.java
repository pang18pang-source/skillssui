package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsCombat;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Bow draw speed has no attribute or per-player hook of its own - getPowerForTime(int) is a
 * static curve with no shooter context, so the only place a per-player bonus can be applied is
 * the caller: boost the elapsed-ticks value releaseUsing feeds into it, so a skilled player
 * reaches full draw power (and therefore full damage) sooner than the actual hold time.
 * <p>
 * @ModifyArg only accepts a handler matching the invoked call's own signature (here, a single
 * int) - it does not support tacking on the surrounding method's parameters directly, so the
 * shooter is captured separately via MixinExtras' @Local sugar instead.
 */
@Mixin(BowItem.class)
public class BowMasterySpeedMixin {
	@ModifyArg(method = "releaseUsing", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BowItem;getPowerForTime(I)F"))
	private int skillsui$fasterDraw(int useDuration, @Local(argsOnly = true) LivingEntity livingEntity) {
		if (!(livingEntity instanceof ServerPlayer player)) {
			return useDuration;
		}
		double bonus = SkillsCombat.bowSpeedBonus(player);
		if (bonus <= 0.0) {
			return useDuration;
		}
		return (int) Math.round(useDuration * (1.0 + bonus));
	}
}
