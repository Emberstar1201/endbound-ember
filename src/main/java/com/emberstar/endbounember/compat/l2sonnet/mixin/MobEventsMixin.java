package com.emberstar.endbounember.compat.l2sonnet.mixin;

import java.util.function.BiConsumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

@Mixin(targets = "dev.xkmc.l2hostility.events.MobEvents", remap = false)
abstract class MobEventsMixin {
    @WrapOperation(method = "lambda$onMobDeath$1", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;traitEvent(Ljava/util/function/BiConsumer;)V"))
    private static void companion$death(@Coerce Object cap, BiConsumer<Object, Integer> callback,
            Operation<Void> original, LivingDeathEvent event) {
        L2SonnetHooks.dispatch(event.getEntity(), cap, callback, () -> original.call(cap, callback));
    }

    // 仅过滤死亡回调；掉落与进度仍能读取实际词条。
    @WrapWithCondition(method = "lambda$onMobDeath$0", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;onDeath(ILnet/minecraft/world/entity/LivingEntity;Lnet/neoforged/neoforge/event/entity/living/LivingDeathEvent;)V"))
    private static boolean sonnet$onDeath(@Coerce Object trait, int rank, LivingEntity entity, LivingDeathEvent event) {
        return L2SonnetHooks.active(entity, trait);
    }
}
