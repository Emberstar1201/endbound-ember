package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.UtilityExpansionHooks;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Mob.class)
public abstract class UtilityExpansionMobMixin {
    @Redirect(method = "dropCustomDeathLoot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;has(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/component/DataComponentType;)Z"), require = 1, allow = 1)
    private boolean endboundEmber$allowVanishingDrop(ItemStack stack, DataComponentType<?> component) {
        return UtilityExpansionHooks.preventsDeathDrop(stack, component, ((Mob) (Object) this).getRandom());
    }
}
