package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsLearning;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** "Free Anvil": skips the XP level deduction on take for players who own the skill.
 * Deliberately does NOT touch the "cost" DataSlot itself - AnvilMenu#mayPickup requires
 * cost.get() > 0 to allow taking the result at all (it doubles as "is there a valid
 * result configured"), so zeroing it there made the result un-takeable entirely. */
@Mixin(AnvilMenu.class)
public class FreeAnvilMixin {
	@Redirect(method = "onTake", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;giveExperienceLevels(I)V"))
	private void skillsui$skipXpCharge(Player player, int levels) {
		boolean owned = player instanceof ServerPlayer serverPlayer && SkillsLearning.isFreeAnvilOwned(serverPlayer);
		org.slf4j.LoggerFactory.getLogger("SkillsUi").info("FreeAnvilMixin redirect fired: levels={} owned={}", levels, owned);
		if (owned) {
			return;
		}
		player.giveExperienceLevels(levels);
	}
}
