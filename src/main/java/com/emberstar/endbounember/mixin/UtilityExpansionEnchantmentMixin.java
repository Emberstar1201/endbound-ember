package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.ProtectionExpansion;
import com.emberstar.endbounember.enchantment.UtilityExpansionHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnchantmentHelper.class)
public abstract class UtilityExpansionEnchantmentMixin {
    @Inject(method = "processDurabilityChange", at = @At("RETURN"), cancellable = true, require = 1, allow = 1)
    private static void endboundEmber$extraUnbreaking(ServerLevel level, ItemStack stack, int damage,
                                                     CallbackInfoReturnable<Integer> cir) {
        int expansion = UtilityExpansionHooks.level(stack, ProtectionExpansion.Type.UNBREAKING);
        if (cir.getReturnValue() > 0 && expansion > 0 && level.random.nextInt(10) < expansion) {
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "modifyDurabilityToRepairFromXp", at = @At("RETURN"), cancellable = true, require = 1, allow = 1)
    private static void endboundEmber$extraMending(ServerLevel level, ItemStack stack, int amount,
                                                  CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(UtilityExpansionHooks.increaseByFifths(cir.getReturnValue(),
                UtilityExpansionHooks.level(stack, ProtectionExpansion.Type.MENDING), level.getRandom()));
    }

    @Inject(method = "getFishingLuckBonus", at = @At("RETURN"), cancellable = true, require = 1, allow = 1)
    private static void endboundEmber$fishingLuck(ServerLevel level, ItemStack stack, Entity entity,
                                                 CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(cir.getReturnValue() + UtilityExpansionHooks.level(stack, ProtectionExpansion.Type.LUCK_OF_THE_SEA));
    }
}
