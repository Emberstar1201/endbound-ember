package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.Config;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public abstract class DamageIndicatorParticleMixin {
    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void endbound$hideDamageIndicator(ParticleOptions options, double x, double y, double z,
                                               double dx, double dy, double dz, CallbackInfoReturnable<Particle> cir) {
        // 只拦截原版受击心形粒子，不影响爱心粒子或玩家血条。
        if (options.getType() == ParticleTypes.DAMAGE_INDICATOR && Config.DAMAGE_NUMBERS_ENABLED.get()) {
            cir.setReturnValue(null);
        }
    }
}
