package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.CombatExpansionHooks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrossbowItem.class)
public abstract class CombatExpansionCrossbowMixin {
    // 该计算也影响客户端拉弦显示，必须放在common mixins列表而非仅server。
    @Inject(method = "getChargeDuration", at = @At("RETURN"), cancellable = true)
    private static void endboundEmber$chargeDuration(ItemStack stack, LivingEntity shooter,
                                                   CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(CombatExpansionHooks.chargeDuration(stack, cir.getReturnValue()));
    }
}
