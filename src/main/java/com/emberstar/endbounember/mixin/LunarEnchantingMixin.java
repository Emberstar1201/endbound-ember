package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.world.lunar.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EnchantmentMenu.class)
public class LunarEnchantingMixin {
    @Redirect(method = "lambda$clickMenuButton$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;onEnchantmentPerformed(Lnet/minecraft/world/item/ItemStack;I)V"))
    private void endboundEmber$blueEnchant(Player player, ItemStack item, int levels) {
        player.onEnchantmentPerformed(item, LunarEvents.current(player.level()).isBlue()
                ? LunarEvents.discountedCost(levels, LunarEvents.current(player.level())) : levels);
    }
}
