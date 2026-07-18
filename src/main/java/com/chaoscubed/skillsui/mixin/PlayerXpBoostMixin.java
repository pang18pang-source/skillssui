package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsXp;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * giveExperiencePoints(int) is the single choke-point every XP gain passes through
 * (orb pickup, etc.), so boosting the amount here covers every XP source at once
 * instead of needing a hook per source.
 */
@Mixin(Player.class)
public class PlayerXpBoostMixin {
	@ModifyVariable(method = "giveExperiencePoints", at = @At("HEAD"), ordinal = 0)
	private int skillsui$boostXp(int amount) {
		if (amount > 0 && (Object) this instanceof ServerPlayer serverPlayer) {
			double bonus = SkillsXp.totalBonus(serverPlayer);
			if (bonus > 0.0) {
				return (int) Math.round(amount * (1.0 + bonus));
			}
		}
		return amount;
	}
}
