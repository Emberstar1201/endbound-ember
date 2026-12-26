package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.FreeCameraClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class FreeCameraMinecraftMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void endboundEmber$discardBodyActions(CallbackInfo ci) {
        if (!FreeCameraClient.isActive()) return;
        var options = Minecraft.getInstance().options;
        while (options.keyDrop.consumeClick()) { }
        while (options.keySwapOffhand.consumeClick()) { }
        while (options.keyTogglePerspective.consumeClick()) { }
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$blockAttack(CallbackInfoReturnable<Boolean> cir) {
        if (FreeCameraClient.isActive()) cir.setReturnValue(false);
    }

    @Inject(method = {"startUseItem", "pickBlock"}, at = @At("HEAD"), cancellable = true)
    private void endboundEmber$blockInteraction(CallbackInfo ci) {
        if (FreeCameraClient.isActive()) ci.cancel();
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$blockMining(boolean attacking, CallbackInfo ci) {
        if (FreeCameraClient.isActive()) ci.cancel();
    }
}
