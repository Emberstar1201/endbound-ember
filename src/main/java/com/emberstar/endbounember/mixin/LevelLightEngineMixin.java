package com.emberstar.endbounember.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelLightEngine.class)
public abstract class LevelLightEngineMixin {
    @Shadow @Final
    private LightEngine<?, ?> blockEngine;

    @Inject(method = "getRawBrightness", at = @At("RETURN"), cancellable = true)
    private void endbound$includeExtendedLight(BlockPos pos, int skyDarken, CallbackInfoReturnable<Integer> cir) {
        if (blockEngine != null) {
            int blockLight = blockEngine.getLightValue(pos);
            if (blockLight > cir.getReturnValueI()) {
                cir.setReturnValue(blockLight);
            }
        }
    }
}
