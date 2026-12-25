package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.FPSHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "xaero.common.minimap.render.MinimapRenderer", remap = false)
public abstract class XaeroMinimapHudMixin {
    // 只拦截小地图本体；不改变用户开关，也不影响全屏地图和世界中的路径点。
    @Inject(method = "renderMinimap", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$hideMinimapDuringHud(CallbackInfo ci) {
        if (FPSHud.shouldHideMinimap()) ci.cancel();
    }
}
