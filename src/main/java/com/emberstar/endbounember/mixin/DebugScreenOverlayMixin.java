package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.client.FPSHud;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugScreenOverlay.class)
public abstract class DebugScreenOverlayMixin {
    @Shadow
    private boolean renderDebug;

    @Inject(method = "toggleOverlay", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$toggleSimplifiedHud(CallbackInfo ci) {
        // 若原版调试界面已被图表快捷键打开，先让 F3 按原版逻辑关闭它。
        if (!Config.FPS_HUD_ENABLED.get() || this.renderDebug) {
            FPSHud.resetVisibility();
            return;
        }
        // 不进入原版调试状态，准星和小地图继续沿用普通渲染逻辑。
        FPSHud.toggleVisibility();
        ci.cancel();
    }

    @Inject(method = "reset", at = @At("TAIL"))
    private void endboundEmber$resetSimplifiedHud(CallbackInfo ci) {
        FPSHud.resetVisibility();
    }
}
