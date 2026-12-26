package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.FreeCameraClient;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastComponent.class)
public abstract class FreeCameraHudMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$hideToasts(CallbackInfo ci) {
        if (FreeCameraClient.isActive()) ci.cancel();
    }
}
