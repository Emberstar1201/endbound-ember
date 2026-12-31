package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.world.lunar.LunarSpawnContext;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

@Mixin(MobCategory.class)
public class LunarSpawnCapMixin {
    @ModifyReturnValue(method = "getMaxInstancesPerChunk", at = @At("RETURN"))
    private int endboundEmber$bloodCap(int original) { return LunarSpawnContext.cap((MobCategory) (Object) this, original); }
}
