package com.emberstar.endbounember.compat.l2sonnet.mixin;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "dev.xkmc.l2hostility.content.traits.highlevel.SplitTrait", remap = false)
abstract class SplitTraitMixin {
    @WrapOperation(method = "add", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/events/MiscHandlers;copyCap(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)V"))
    private void companion$copy(LivingEntity parent, LivingEntity child, Operation<Void> original) {
        L2SonnetHooks.copyForSplit(parent, child, () -> original.call(parent, child));
    }
}
