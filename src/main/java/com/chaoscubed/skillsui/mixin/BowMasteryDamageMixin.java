package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsCombat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * AbstractArrow has no getBaseDamage() getter in this version - only setters and a private
 * field. The actual damage dealt on hit is the float argument passed to
 * Entity#hurtOrSimulate(DamageSource, float) inside onHitEntity, after enchantments are already
 * folded in - boosting that argument covers arrows fired from both BowItem and CrossbowItem,
 * since both funnel through this one shared projectile class.
 */
@Mixin(AbstractArrow.class)
public class BowMasteryDamageMixin {
	@ModifyArg(method = "onHitEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurtOrSimulate(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
	private float skillsui$bowMasteryDamage(float amount) {
		AbstractArrow self = (AbstractArrow) (Object) this;
		if (self.getOwner() instanceof ServerPlayer player) {
			return (float) (amount * (1.0 + SkillsCombat.bowDamageBonus(player)));
		}
		return amount;
	}
}
