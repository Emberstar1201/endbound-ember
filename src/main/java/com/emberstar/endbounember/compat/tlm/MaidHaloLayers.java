package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.client.HaloLayers;
import com.emberstar.endbounember.client.LifeHaloLayers;
import com.emberstar.endbounember.client.TimeHaloLayers;
import com.emberstar.endbounember.network.CompanionHaloPayload;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.BedrockModel;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.EntityMaidRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.GeoLayerRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.IGeoEntityRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.util.RenderUtils;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** 女仆默认模型和 Gecko / YSM 模型的头部光环层。 */
@OnlyIn(Dist.CLIENT)
public final class MaidHaloLayers {
    private MaidHaloLayers() {
    }

    public static final class Default extends RenderLayer<Mob, BedrockModel<Mob>> {
        public Default(EntityMaidRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int packedLight,
                Mob entity, float limbSwing, float limbSwingAmount, float partialTick,
                float ageInTicks, float netHeadYaw, float headPitch) {
            int halo = CompanionHaloPayload.getHalo(entity);
            if (halo == 0 || entity.isInvisible() || !getParentModel().hasHead()) return;
            pose.pushPose();
            try {
                getParentModel().getHead().translateAndRotate(pose);
                renderHalo(pose, buffers, entity, halo, partialTick, ageInTicks, false);
            } finally {
                pose.popPose();
            }
        }
    }

    public static final class Geo<T extends Mob, R extends IGeoEntityRenderer<T>>
            extends GeoLayerRenderer<T, R> {
        public Geo(R renderer) {
            super(renderer);
        }

        @Override
        public GeoLayerRenderer<T, R> copy(R renderer) {
            // 女仆将此层复制到 YSM 时，必须绑定新渲染器，读取其当前模型的头部定位骨骼。
            return new Geo<>(renderer);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int packedLight,
                T entity, float limbSwing, float limbSwingAmount, float partialTick,
                float ageInTicks, float netHeadYaw, float headPitch) {
            int halo = CompanionHaloPayload.getHalo(entity);
            if (halo == 0 || entity.isInvisible()) return;
            var model = getLocationModel(entity);
            if (model == null || model.headBones().isEmpty()) return;
            pose.pushPose();
            try {
                RenderUtils.prepMatrixForLocator(pose, model.headBones());
                renderHalo(pose, buffers, entity, halo, partialTick, ageInTicks, true);
            } finally {
                pose.popPose();
            }
        }
    }

    private static void renderHalo(PoseStack pose, MultiBufferSource buffers, Mob entity,
            int halo, float partialTick, float ageInTicks, boolean geo) {
        // 默认模型的 Y 轴向下；Gecko / YSM 头部定位的 Y 轴向上。
        if (halo == 2) {
            pose.translate(0.0D, geo ? 0.72D : -0.72D, 0.0D);
            pose.mulPose(Axis.XP.rotationDegrees(geo ? 30.0F : -30.0F));
            TimeHaloLayers.render(pose, buffers, entity, partialTick);
        } else if (halo == 3) {
            pose.translate(0.0D, geo ? 0.90D : -0.85D, -0.10D);
            LifeHaloLayers.render(pose, buffers, ageInTicks, 1.0F, 255, -12.0F);
        } else {
            pose.translate(0.0D, geo ? 0.90D : -0.85D, -0.10D);
            pose.mulPose(Axis.XP.rotationDegrees(-12.0F));
            HaloLayers.render(pose, buffers, ageInTicks, 1.0F, 255);
        }
    }
}
