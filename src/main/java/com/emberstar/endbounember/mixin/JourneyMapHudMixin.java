package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.FPSHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "journeymap.client.ui.minimap.MiniMap", remap = false)
public abstract class JourneyMapHudMixin {
    // 同时覆盖普通绘制和预览重载；不修改 JourneyMap 的持久化显示设置。
    @Inject(method = "drawMap", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$hideMinimapDuringHud(CallbackInfo ci) {
        if (FPSHud.shouldHideMinimap()) ci.cancel();
    }
}
