package com.emberstar.endbounember.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.emberstar.endbounember.item.StardustWitchHaloEvents;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** 喷溅 / 滞留瞬间药水可绕过 Applicable，直接拦截原版瞬间有害效果入口。 */
@Mixin(targets = "net.minecraft.world.effect.HealOrHarmMobEffect")
public abstract class LifeHaloInstantEffectMixin {
    @Inject(method = "applyInstantenousEffect", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$blockInstantHarm(Entity source, Entity indirectSource, LivingEntity wearer,
            int amplifier, double potency, CallbackInfo ci) {
        if (((MobEffect) (Object) this).getCategory() == MobEffectCategory.HARMFUL
                && StardustWitchHaloEvents.wearingLifeHalo(wearer)) {
            ci.cancel();
        }
    }

    @Inject(method = "applyEffectTick", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$blockTickHarm(LivingEntity wearer, int amplifier, CallbackInfoReturnable<Boolean> cir) {
        if (((MobEffect) (Object) this).getCategory() == MobEffectCategory.HARMFUL
                && StardustWitchHaloEvents.wearingLifeHalo(wearer)) {
            cir.setReturnValue(true);
        }
    }
}
