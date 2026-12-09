package com.emberstar.endbounember.compat.l2sonnet.mixin;

import java.util.LinkedHashMap;
import java.util.function.BiConsumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

@Mixin(targets = "dev.xkmc.l2hostility.events.LHAttackListener", remap = false)
abstract class LHAttackListenerMixin {
    @WrapOperation(method = "onAttack", at = @At(value = "FIELD", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;traits:Ljava/util/LinkedHashMap;"))
    private LinkedHashMap<Object, Integer> companion$defenceEntries(@Coerce Object cap,
            Operation<LinkedHashMap<Object, Integer>> original, @Local(ordinal = 0) LivingEntity target) {
        return L2SonnetHooks.executionTraits(target, cap, original.call(cap));
    }

    @WrapOperation(method = "onHurt", at = @At(value = "FIELD", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;traits:Ljava/util/LinkedHashMap;"))
    private LinkedHashMap<Object, Integer> companion$offenceEntries(@Coerce Object cap,
            Operation<LinkedHashMap<Object, Integer>> original, @Local(index = 3) LivingEntity attacker) {
        return L2SonnetHooks.executionTraits(attacker, cap, original.call(cap));
    }

    @WrapOperation(method = "onHurt", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;traitEvent(Ljava/util/function/BiConsumer;)V"))
    private void companion$offence(@Coerce Object cap, BiConsumer<Object, Integer> callback, Operation<Void> original,
            @Local(index = 3) LivingEntity attacker) {
        L2SonnetHooks.dispatch(attacker, cap, callback, () -> original.call(cap, callback));
    }

    @WrapOperation(method = "lambda$onDamage$5", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;traitEvent(Ljava/util/function/BiConsumer;)V"))
    private static void companion$maxOffence(@Coerce Object cap, BiConsumer<Object, Integer> callback, Operation<Void> original,
            @Local(argsOnly = true) LivingEntity attacker) {
        L2SonnetHooks.dispatch(attacker, cap, callback, () -> original.call(cap, callback));
    }

    @WrapOperation(method = "onDamage", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;traitEvent(Ljava/util/function/BiConsumer;)V"))
    private void companion$defence(@Coerce Object cap, BiConsumer<Object, Integer> callback, Operation<Void> original,
            @Local(ordinal = 0) LivingEntity target) {
        L2SonnetHooks.dispatch(target, cap, callback, () -> original.call(cap, callback));
    }

    @WrapOperation(method = "lambda$onHurtMaximized$2", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;traitEvent(Ljava/util/function/BiConsumer;)V"))
    private static void companion$maxDefence(@Coerce Object cap, BiConsumer<Object, Integer> callback, Operation<Void> original,
            @Local(argsOnly = true) LivingEntity target) {
        L2SonnetHooks.dispatch(target, cap, callback, () -> original.call(cap, callback));
    }

    @WrapOperation(method = "lambda$onCreateSource$8", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;traitEvent(Ljava/util/function/BiConsumer;)V"))
    private static void companion$source(@Coerce Object cap, BiConsumer<Object, Integer> callback, Operation<Void> original,
            @Coerce Object event) {
        L2SonnetHooks.dispatch(L2SonnetHooks.sourceAttacker(event), cap, callback, () -> original.call(cap, callback));
    }

    @WrapOperation(method = "masterImmunity", at = @At(value = "FIELD", target = "Ldev/xkmc/l2hostility/content/capability/mob/MinionData;master:Lnet/minecraft/world/entity/Mob;"), require = 2)
    private static net.minecraft.world.entity.Mob companion$linkedMaster(@Coerce Object link, Operation<net.minecraft.world.entity.Mob> original) {
        var master = original.call(link);
        return L2SonnetHooks.protectLinkedMaster(master) ? master : null;
    }

    @WrapOperation(method = "masterImmunity", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;isMasterProtected()Z"))
    private static boolean companion$protected(@Coerce Object cap, Operation<Boolean> original, @Coerce Object damage) {
        return L2SonnetHooks.protectMaster(L2SonnetHooks.damageTarget(damage), cap) && original.call(cap);
    }

    // 仅调整本次伤害缩放，不覆盖上游记录、展示或掉落使用的等级。
    @ModifyExpressionValue(method = "onHurt", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;getLevel()I"))
    private int sonnet$damageLevel(int raw, @Local(index = 3) LivingEntity attacker) {
        return L2SonnetHooks.effectiveLevel(attacker, raw);
    }

    @WrapOperation(method = "onHurt", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;modifyBonusDamage(Lnet/minecraft/world/damagesource/DamageSource;DI)D"))
    private double sonnet$modifyBonusDamage(@Coerce Object trait, DamageSource source, double bonus, int rank,
            Operation<Double> original, @Local(index = 3) LivingEntity attacker) {
        return L2SonnetHooks.active(attacker, trait) ? original.call(trait, source, bonus, rank) : 1.0;
    }

    @WrapOperation(method = "onAttack", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;onAttackedByOthers(ILnet/minecraft/world/entity/LivingEntity;Ldev/xkmc/l2damagetracker/contents/attack/DamageData$Attack;)Z"))
    private boolean sonnet$onAttacked(@Coerce Object trait, int rank, LivingEntity entity, @Coerce Object attack,
            Operation<Boolean> original) {
        return L2SonnetHooks.active(entity, trait) && original.call(trait, rank, entity, attack);
    }

    @Inject(method = "masterImmunity", at = @At("HEAD"), cancellable = true)
    private static void sonnet$masterProtection(@Coerce Object damage, CallbackInfoReturnable<Boolean> cir) {
        if (L2SonnetHooks.masterSuppressed(L2SonnetHooks.damageTarget(damage))) cir.setReturnValue(false);
    }

    // 直接拦截回调，不修改共享词条表，也不影响其他模组读取它。
    @WrapWithCondition(method = {"lambda$onHurt$0", "lambda$onDamage$4"}, at = {
            @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;onHurtTarget(ILnet/minecraft/world/entity/LivingEntity;Ldev/xkmc/l2damagetracker/contents/attack/DamageData$Offence;Ldev/xkmc/l2hostility/content/logic/TraitEffectCache;)V"),
            @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;onHurtTargetMax(ILnet/minecraft/world/entity/LivingEntity;Ldev/xkmc/l2damagetracker/contents/attack/DamageData$OffenceMax;Ldev/xkmc/l2hostility/content/logic/TraitEffectCache;)V")
    }, require = 2)
    private static boolean sonnet$onHurtTarget(@Coerce Object trait, int rank, LivingEntity entity,
            @Coerce Object damage, @Coerce Object cache) {
        return L2SonnetHooks.active(entity, trait);
    }

    @WrapWithCondition(method = {"lambda$onHurtMaximized$1", "lambda$onDamage$3", "lambda$onCreateSource$7"}, at = {
            @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;onHurtByMax(ILnet/minecraft/world/entity/LivingEntity;Ldev/xkmc/l2damagetracker/contents/attack/DamageData$OffenceMax;)V"),
            @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;onDamaged(ILnet/minecraft/world/entity/LivingEntity;Ldev/xkmc/l2damagetracker/contents/attack/DamageData$Defence;)V"),
            @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;onCreateSource(ILnet/minecraft/world/entity/LivingEntity;Ldev/xkmc/l2damagetracker/contents/attack/CreateSourceEvent;)V")
    }, require = 3)
    private static boolean sonnet$onDamageStage(@Coerce Object trait, int rank, LivingEntity entity, @Coerce Object event) {
        return L2SonnetHooks.active(entity, trait);
    }
}
