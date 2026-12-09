package com.emberstar.endbounember.compat.l2sonnet.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.world.entity.LivingEntity;

@Mixin(targets = "dev.xkmc.l2hostility.content.traits.legendary.UndyingTrait", remap = false)
abstract class UndyingTraitMixin {
    // 不死词条只应让位于当前实际能触发的分裂词条。
    @WrapOperation(method = "onDeath", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;hasTrait(Ldev/xkmc/l2hostility/content/traits/base/MobTrait;)Z"))
    private boolean sonnet$activeSplit(@Coerce Object cap, @Coerce Object trait, Operation<Boolean> original,
            @Local(argsOnly = true) LivingEntity entity) {
        return L2SonnetHooks.executionRank(entity, cap, trait) > 0;
    }
}
