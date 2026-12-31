package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.ComplementaryLunarBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
public class LunarIrisUniformMixin {
    @Inject(method = "generalCommonUniforms", at = @At("RETURN"), remap = false)
    private static void endboundEmber$moonUniform(@Coerce Object holder, @Coerce Object notifier,
            @Coerce Object directives, CallbackInfo ci) {
        ComplementaryLunarBridge.register(holder);
    }
}
