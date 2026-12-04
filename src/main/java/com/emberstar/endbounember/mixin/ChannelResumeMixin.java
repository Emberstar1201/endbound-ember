package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.ChannelResumeAccess;
import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Channel.class)
public abstract class ChannelResumeMixin implements ChannelResumeAccess {
    @Unique
    private boolean endboundEmber$independentlyPaused;

    @Inject(method = "unpause", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$keepIndependentPause(CallbackInfo callback) {
        if (endboundEmber$independentlyPaused) callback.cancel();
    }

    @Inject(method = "play", at = @At("TAIL"))
    private void endboundEmber$pauseNewlyLoadedChannel(CallbackInfo callback) {
        if (endboundEmber$independentlyPaused) ((Channel) (Object) this).pause();
    }

    @Override
    public void endboundEmber$setIndependentlyPaused(boolean paused) {
        endboundEmber$independentlyPaused = paused;
        if (paused) ((Channel) (Object) this).pause();
        else ((Channel) (Object) this).unpause();
    }
}
