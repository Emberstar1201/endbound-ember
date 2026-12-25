package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.FPSHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class MinecraftGpuTimingMixin {
    // 1.21.1 的 GPU TimerQuery 默认依赖 F3；仅扩展 runTick 中的计时条件，不开启调试画面。
    @Redirect(method = "runTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;showDebugScreen()Z"))
    private boolean endboundEmber$enableHudGpuTiming(DebugScreenOverlay overlay) {
        return overlay.showDebugScreen() || FPSHud.needsGpuTiming();
    }
}
