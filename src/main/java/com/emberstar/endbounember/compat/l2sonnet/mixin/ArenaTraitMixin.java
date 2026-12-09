package com.emberstar.endbounember.compat.l2sonnet.mixin;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;
import java.util.function.Function;

@Mixin(targets = "dev.xkmc.l2hostility.content.traits.highlevel.ArenaTrait", remap = false)
abstract class ArenaTraitMixin {
    @WrapOperation(method = "onAttackedByOthers", at = @At(value = "INVOKE", target = "Ljava/util/Optional;map(Ljava/util/function/Function;)Ljava/util/Optional;"))
    private Optional<Integer> companion$arena(Optional<?> cap, Function<?, ?> mapper,
            Operation<Optional<Integer>> original, @Local Mob attacker) {
        if (!L2SonnetHooks.companionMaster(attacker)) return original.call(cap, mapper);
        return Optional.of(L2SonnetHooks.executionRank(attacker, cap.orElse(null), this));
    }
}
