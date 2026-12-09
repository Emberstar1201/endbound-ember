package com.emberstar.endbounember.compat.l2sonnet.mixin;

import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.neoforged.neoforge.attachment.IAttachmentHolder;

@Mixin(targets = {
        "dev.xkmc.l2hostility.events.CapabilityEvents",
        "dev.xkmc.l2hostility.init.loot.TraitLootModifier",
        "dev.xkmc.l2hostility.init.loot.GluttonyLootModifier",
        "dev.xkmc.l2hostility.init.loot.EnvyLootModifier"
}, remap = false)
abstract class NativeRewardCapMixin {
    @WrapOperation(method = {"onEntityDeath", "doApply"}, at = @At(value = "INVOKE",
            target = "Ldev/xkmc/l2core/capability/attachment/GeneralCapabilityHolder;getExisting(Lnet/neoforged/neoforge/attachment/IAttachmentHolder;)Ljava/util/Optional;"))
    private static Optional<?> companion$nativeRewardCap(@Coerce Object type, IAttachmentHolder entity,
            Operation<Optional<?>> original) {
        return L2SonnetHooks.nativeRewardCap(entity, original.call(type, entity));
    }
}
