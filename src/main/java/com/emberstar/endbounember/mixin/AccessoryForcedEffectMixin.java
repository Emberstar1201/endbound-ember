package com.emberstar.endbounember.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.emberstar.endbounember.item.AccessoryDebuffImmunity;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** 莱特朗恶意的 ForceEffect 绕过 Applicable，在强制施加入口拦截负面状态。 */
@Mixin(LivingEntity.class)
public abstract class AccessoryForcedEffectMixin {
    @Inject(method = "forceAddEffect", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$blockForcedDebuff(MobEffectInstance instance, Entity source, CallbackInfo ci) {
        if (instance != null && AccessoryDebuffImmunity.isDebuff(instance.getEffect().value())
                && AccessoryDebuffImmunity.wears((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
