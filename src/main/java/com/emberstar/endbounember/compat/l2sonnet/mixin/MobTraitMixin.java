package com.emberstar.endbounember.compat.l2sonnet.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;

import net.minecraft.world.entity.LivingEntity;

@Mixin(targets = "dev.xkmc.l2hostility.content.traits.base.MobTrait", remap = false)
abstract class MobTraitMixin {
    // 保留上游禁用和数据包限制，仅在本模组规则更严格时拒绝。
    @Inject(method = "allow(Lnet/minecraft/world/entity/LivingEntity;II)Z", at = @At("HEAD"), cancellable = true)
    private void sonnet$allow(LivingEntity entity, int difficulty, int maxRank, CallbackInfoReturnable<Boolean> cir) {
        if (L2SonnetHooks.suppressed(entity, this)) cir.setReturnValue(false);
    }
}
