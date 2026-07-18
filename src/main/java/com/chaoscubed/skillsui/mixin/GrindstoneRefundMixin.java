package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsLearning;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Grindstone Refund": vanilla's grindstone gives zero XP for disenchanting. This targets
 * the anonymous result-slot class GrindstoneMenu$4 (its onTake override), reading the two
 * still-present input items before they get cleared later in the same method, and refunding
 * 1.5x the summed enchantment levels being stripped away - not just breaking even, but a
 * genuine bonus for choosing to disenchant instead of just discarding the item. */
@Mixin(targets = "net.minecraft.world.inventory.GrindstoneMenu$4")
public class GrindstoneRefundMixin {
	private static final double BONUS_MULTIPLIER = 1.5;

	@Shadow(aliases = "this$0")
	private GrindstoneMenu this$0;

	@Inject(method = "onTake", at = @At("HEAD"))
	private void skillsui$refundLevels(Player player, ItemStack stack, CallbackInfo ci) {
		if (!(player instanceof ServerPlayer serverPlayer) || !SkillsLearning.isGrindstoneRefundOwned(serverPlayer)) {
			return;
		}
		var repairSlots = ((GrindstoneMenuAccessor) (Object) this.this$0).skillsui$getRepairSlots();
		int totalLevels = enchantLevelSum(repairSlots.getItem(0)) + enchantLevelSum(repairSlots.getItem(1));
		int bonusLevels = (int) Math.round(totalLevels * BONUS_MULTIPLIER);
		if (bonusLevels > 0) {
			serverPlayer.giveExperienceLevels(bonusLevels);
		}
	}

	private static int enchantLevelSum(ItemStack stack) {
		int sum = 0;
		for (Object2IntMap.Entry<?> entry : stack.getEnchantments().entrySet()) {
			sum += entry.getIntValue();
		}
		return sum;
	}
}
