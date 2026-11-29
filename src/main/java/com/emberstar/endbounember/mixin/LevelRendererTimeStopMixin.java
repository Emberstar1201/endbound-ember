package com.emberstar.endbounember.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.emberstar.endbounember.client.TimeFreezeClient;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * 局部固定渲染插值，冻结的位置和动作不再随每帧 partial tick 往返。
 * 改编自 Time Stop Clock 4.7.0 的逐实体插值方案。
 * Copyright (c) 2025 Suel_ki；MIT 许可证全文见 THIRD-PARTY-NOTICES.md。
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererTimeStopMixin {
    @ModifyVariable(method = "renderEntity", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float endbound$freezePartialTick(float partialTick, Entity entity, double cameraX, double cameraY,
            double cameraZ, float originalPartialTick, PoseStack poseStack, MultiBufferSource buffers) {
        return TimeFreezeClient.isEntityFrozen(entity) ? 1.0F : partialTick;
    }
}
