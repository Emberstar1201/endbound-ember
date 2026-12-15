package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.world.PenetratingLight;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.DataLayer;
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
    @Unique
    private boolean endbound$clientLight;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void endbound$initLight(LightChunkGetter chunks, LayerLightSectionStorage<?> storage, CallbackInfo ci) {
        if ((Object) this instanceof BlockLightEngine) {
            endbound$extendedLight = new PenetratingLight(chunks);
            endbound$clientLight = chunks.getLevel() instanceof Level level && level.isClientSide;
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

    @Inject(method = "getDataLayerData(Lnet/minecraft/core/SectionPos;)Lnet/minecraft/world/level/chunk/DataLayer;",
            at = @At("RETURN"), cancellable = true)
    private void endbound$combineClientLayer(SectionPos pos, CallbackInfoReturnable<DataLayer> cir) {
        if (!endbound$clientLight) {
            return;
        }
        DataLayer extra = endbound$extendedLight.getLayer(pos.asLong());
        if (extra == null) {
            return;
        }
        DataLayer vanilla = cir.getReturnValue();
        if (vanilla == null) {
            cir.setReturnValue(extra.copy());
            return;
        }
        // Sodium caches this layer directly: return an independent snapshot, never alter vanilla storage.
        byte[] merged = vanilla.copy().getData();
        byte[] additional = extra.getData();
        for (int i = 0; i < merged.length; i++) {
            int a = merged[i], b = additional[i];
            merged[i] = (byte) (Math.max(a & 15, b & 15) | Math.max(a & 240, b & 240));
        }
        cir.setReturnValue(new DataLayer(merged));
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
