package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.UtilityExpansionHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FishingHook.class)
public abstract class UtilityExpansionFishingHookMixin implements UtilityExpansionHooks.LureCarrier {
    @Shadow private int timeUntilLured;
    @Unique private int endboundEmber$utilityLureLevel;

    @Override
    public void endboundEmber$setUtilityLureLevel(int level) {
        this.endboundEmber$utilityLureLevel = Math.clamp(level, 0, 5);
    }

    // 1.21.1: PUTFIELD writes are reset, decrement, random initial wait, vanilla lure subtraction.
    // Only transform the final initialization write, never the per-tick decrement.
    @Inject(method = "catchingFish", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/projectile/FishingHook;timeUntilLured:I",
            opcode = 181, ordinal = 3, shift = At.Shift.AFTER), require = 1, allow = 1)
    private void endboundEmber$shorterWait(BlockPos pos, CallbackInfo ci) {
        if (endboundEmber$utilityLureLevel > 0) {
            timeUntilLured = Math.max(1, (int) Math.floor(timeUntilLured * (1.0 - 0.1 * endboundEmber$utilityLureLevel)));
        }
    }
}
