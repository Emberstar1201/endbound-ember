package com.emberstar.endbounember.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.emberstar.endbounember.client.TimeFreezeClient;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.world.phys.AABB;

/**
 * 时间暂停范围内的粒子不再推进：火焰、烟尘、雨雪都会定格在半空，
 * 解除暂停后继续按原寿命与速度演化。
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineTimeStopMixin {

    // 与实体一样逐粒子固定插值，不冻结全局时钟或玩家视角。
    @Redirect(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;render(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/Camera;F)V"))
    private void endbound$renderFrozenParticle(Particle particle, VertexConsumer vertices, Camera camera, float partialTick) {
        particle.render(vertices, camera, TimeFreezeClient.isFrozen(particle.getPos()) ? 1.0F : partialTick);
    }

    @Redirect(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;getRenderBoundingBox(F)Lnet/minecraft/world/phys/AABB;"))
    private AABB endbound$frozenParticleBounds(Particle particle, float partialTick) {
        return particle.getRenderBoundingBox(TimeFreezeClient.isFrozen(particle.getPos()) ? 1.0F : partialTick);
    }

    @Inject(method = "tickParticle", at = @At("HEAD"), cancellable = true)
    private void endbound$freezeParticle(Particle particle, CallbackInfo ci) {
        if (TimeFreezeClient.isFrozen(particle.getPos())) {
            ci.cancel();
        }
    }
}
