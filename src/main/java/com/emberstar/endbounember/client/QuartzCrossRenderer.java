package com.emberstar.endbounember.client;

import com.emberstar.endbounember.entity.QuartzCrossEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class QuartzCrossRenderer extends EntityRenderer<QuartzCrossEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "minecraft", "textures/block/quartz_block_side.png");
    private final QuartzCrossModel model;

    public QuartzCrossRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new QuartzCrossModel(context.bakeLayer(QuartzCrossModel.LAYER));
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(QuartzCrossEntity entity, float entityYaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int packedLight) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-entityYaw));
        // 原点在柱脚，正 Y 朝上：模型最终高 2.75 格、宽 1.5 格。
        pose.scale(4.0F, 4.0F, 4.0F);
        boolean warning = entity.isDestructionWarning();
        int color = warning && ((entity.tickCount / 4) & 1) == 0 ? 0xFFFFB58A : -1;
        this.model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),
                entity.hasLanded() ? LightTexture.FULL_BRIGHT : packedLight,
                OverlayTexture.NO_OVERLAY, color);
        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(QuartzCrossEntity entity) {
        return TEXTURE;
    }
}
