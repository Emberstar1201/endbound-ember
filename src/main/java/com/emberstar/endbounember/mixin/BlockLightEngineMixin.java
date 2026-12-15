package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.world.PenetratingLight;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LightEngine.class)
public abstract class BlockLightEngineMixin implements PenetratingLight.Access {
    @Unique
    private PenetratingLight endbound$extendedLight;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void endbound$initLight(LightChunkGetter chunks, LayerLightSectionStorage<?> storage, CallbackInfo ci) {
        if ((Object) this instanceof BlockLightEngine) {
            endbound$extendedLight = new PenetratingLight(chunks);
        }
    }

    @Override
    public PenetratingLight endbound$extendedLight() {
        return endbound$extendedLight;
    }

    @Inject(method = "setLightEnabled", at = @At("TAIL"))
    private void endbound$changeColumn(ChunkPos pos, boolean enabled, CallbackInfo ci) {
        if (endbound$extendedLight != null) {
            endbound$extendedLight.changeColumn(pos, enabled);
        }
    }

    @Inject(method = "checkBlock", at = @At("TAIL"))
    private void endbound$queueBlock(BlockPos pos, CallbackInfo ci) {
        if (endbound$extendedLight != null) {
            endbound$extendedLight.checkBlock(pos);
        }
    }

    @Inject(method = "hasLightWork", at = @At("RETURN"), cancellable = true)
    private void endbound$hasExtendedWork(CallbackInfoReturnable<Boolean> cir) {
        if (endbound$extendedLight != null && endbound$extendedLight.hasWork()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "runLightUpdates", at = @At("TAIL"))
    private void endbound$updateExtendedLight(CallbackInfoReturnable<Integer> cir) {
        if (endbound$extendedLight != null) {
            endbound$extendedLight.update();
        }
    }

    @Inject(method = "getLightValue", at = @At("RETURN"), cancellable = true)
    private void endbound$combineLight(BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (endbound$extendedLight != null) {
            int extra = endbound$extendedLight.getLight(pos);
            if (extra > cir.getReturnValueI()) {
                cir.setReturnValue(extra);
            }
        }
    }
}
