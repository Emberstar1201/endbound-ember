package com.emberstar.endbounember.compat.l2sonnet.mixin;

import java.util.function.BiConsumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.world.entity.LivingEntity;

@Mixin(targets = "dev.xkmc.l2hostility.content.traits.legendary.KillerAuraTrait", remap = false)
abstract class KillerAuraTraitMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;traitEvent(Ljava/util/function/BiConsumer;)V"))
    private void companion$aura(@Coerce Object cap, BiConsumer<Object, Integer> callback, Operation<Void> original,
            @Local(argsOnly = true) LivingEntity mob) {
        L2SonnetHooks.dispatch(mob, cap, callback, () -> original.call(cap, callback));
    }

    // 杀戮光环还会直接驱动同一只怪物的其他攻击词条。
    @WrapWithCondition(method = "lambda$tick$0", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;postHurtPlayer(ILnet/minecraft/world/entity/LivingEntity;Ldev/xkmc/l2hostility/content/logic/TraitEffectCache;)V"))
    private static boolean sonnet$auraTrait(@Coerce Object trait, int rank, LivingEntity entity, @Coerce Object cache) {
        return L2SonnetHooks.active(entity, trait);
    }
}
