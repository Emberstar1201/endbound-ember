package com.emberstar.endbounember.compat.l2sonnet.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;

import net.minecraft.world.entity.LivingEntity;

@Mixin(targets = "dev.xkmc.l2hostility.content.traits.base.AttributeTrait", remap = false)
abstract class AttributeTraitMixin {
    // 覆盖原生词条在命令、道具及普通生成路径中的属性应用。
    @Inject(method = "initialize", at = @At("HEAD"), cancellable = true)
    private void sonnet$initialize(LivingEntity entity, int rank, CallbackInfo ci) {
        if (L2SonnetHooks.suppressNativeAttributes(entity, this)) ci.cancel();
    }
}
