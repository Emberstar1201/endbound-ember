package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.FreeCameraClient;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class FreeCameraPlayerMixin {
    @Inject(method = "isControlledCamera", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$keepBodySimulation(CallbackInfoReturnable<Boolean> cir) {
        // 本体仍正常模拟重力、受伤和位置同步，不能因镜头离体而暂停向服务器报位置。
        if (FreeCameraClient.isActive()) cir.setReturnValue(true);
    }
}
