package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.world.lunar.*;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BeaconBlockEntity.class)
public class LunarBeaconMixin {
    @ModifyExpressionValue(method = "applyEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(D)Lnet/minecraft/world/phys/AABB;"))
    private static AABB endboundEmber$blueRadius(AABB original, Level level, BlockPos pos, int beaconLevel,
            Holder<MobEffect> primary, Holder<MobEffect> secondary) {
        if (!LunarEvents.current(level).isBlue()) return original;
        double extra = (beaconLevel * 10 + 10) * (LunarEvents.current(level).beaconMultiplier() - 1);
        return original.inflate(extra, 0, extra);
    }
}
