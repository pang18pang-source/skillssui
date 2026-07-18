package com.chaoscubed.skillsui.mixin;

import com.chaoscubed.skillsui.SkillsLearning;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** "Efficient Enchanter": rather than intercepting the private lapis-consumption lambda
 * inside clickMenuButton, this just hands the spent lapis back to the player right after a
 * successful enchant - same net effect ("wasn't consumed") without touching fragile
 * synthetic-lambda bytecode. */
@Mixin(EnchantmentMenu.class)
public class EfficientEnchanterMixin {
	@Inject(method = "clickMenuButton", at = @At("RETURN"))
	private void skillsui$refundLapis(Player player, int button, CallbackInfoReturnable<Boolean> cir) {
		if (!cir.getReturnValueZ() || button < 0 || !(player instanceof ServerPlayer serverPlayer)) {
			return;
		}
		double chance = SkillsLearning.totalEfficientEnchantChance(serverPlayer);
		if (chance <= 0.0 || serverPlayer.level().getRandom().nextDouble() >= chance) {
			return;
		}
		int lapisSpent = button + 1;
		serverPlayer.getInventory().add(new ItemStack(Items.LAPIS_LAZULI, lapisSpent));
	}
}
