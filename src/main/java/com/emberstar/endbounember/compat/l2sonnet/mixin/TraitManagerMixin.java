package com.emberstar.endbounember.compat.l2sonnet.mixin;

import java.util.HashMap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

@Mixin(targets = "dev.xkmc.l2hostility.content.logic.TraitManager", remap = false)
abstract class TraitManagerMixin {
    @Inject(method = "addAttribute", at = @At("HEAD"), cancellable = true)
    private static void companion$equipmentAttribute(LivingEntity entity, Holder<Attribute> attribute,
            String name, double amount, AttributeModifier.Operation operation, CallbackInfo ci) {
        if (L2SonnetHooks.applyEquipmentAttribute(entity, attribute, name, amount, operation)) ci.cancel();
    }

    // 上游的 Master 随从可以在生成前直接继承整张词条表，绕过随机词条准入。
    @Inject(method = "fill", at = @At("HEAD"))
    private static void sonnet$filterCopiedTraits(CallbackInfoReturnable<Integer> cir,
            @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) HashMap<?, ?> traits) {
        L2SonnetHooks.filterGeneratedTraits(entity, traits);
    }

    // 只改变新怪物的生成预算和记录等级，不改变已有怪物的等级字段。
    @ModifyExpressionValue(method = "fill", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;clampLevel(Lnet/minecraft/world/entity/LivingEntity;I)I"))
    private static int sonnet$generationLevel(int level, @Local(argsOnly = true) LivingEntity entity) {
        return L2SonnetHooks.effectiveLevel(entity, level);
    }

    @Inject(method = "scale", at = @At("HEAD"))
    private static void sonnet$scaledHealthLevel(CallbackInfo ci, @Local(argsOnly = true) LivingEntity entity,
            @Local(argsOnly = true) LocalIntRef level) {
        level.set(L2SonnetHooks.markScaledLevel(entity, level.get()));
    }
}
