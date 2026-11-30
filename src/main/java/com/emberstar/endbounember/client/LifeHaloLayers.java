package com.emberstar.endbounember.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 生命光环的两层客户端动画：橄榄枝与地球投影各自使用独立的 PoseStack。
 * <p>
 * 两层都只沿本地竖直方向缓慢浮动；橄榄枝不自转，地球投影只保留极慢的自身旋转，
 * 不做公转。浮动平移在环面倾斜之前执行，避免倾斜把上下浮动变成斜向位移。
 */
public final class LifeHaloLayers {
    private static final ResourceLocation LIFE_BRANCH = loc("life_halo_0");
    private static final ResourceLocation LIFE_EARTH = loc("life_halo_1");

    private static ResourceLocation loc(String name) {
        return ResourceLocation.fromNamespaceAndPath("endbound_ember", "textures/halo/" + name + ".png");
    }

    /** 上下浮动角速度（弧度参数对应每 tick 的动画速度）。 */
    private static final float BOB_OMEGA = 0.11F;

    /** 每层独立的贴图、尺寸、自转速度、浮动相位与幅度。无 orbit 字段即不会产生公转。 */
    private record Layer(ResourceLocation texture, float size, float spin,
            float bobPhase, float bobAmplitude) {
    }

    private static final Layer[] LAYERS = {
            // 橄榄枝：只上下浮动，不自转、不公转。
            new Layer(LIFE_BRANCH, 0.80F, 0.0F, 0.0F, 0.055F),
            // 地球投影：上下浮动，并以 0.12 度 / tick 缓慢自转，不公转。
            new Layer(LIFE_EARTH, 0.58F, 0.12F, 0.7F, 0.045F),
    };

    private LifeHaloLayers() {
    }

    /**
     * 绘制生命光环。调用方传入已定位到头部的 PoseStack；环面倾斜由每层在浮动之后独立应用。
     *
     * @param pose 已定位到光环锚点的变换栈
     * @param buffers 渲染缓冲源
     * @param time 动画时间（tick，含部分刻）
     * @param brightness 亮度倍率
     * @param alpha 整体不透明度（0-255）
     * @param tiltDegrees 环面倾斜角度；浮动平移会先于此旋转执行
     */
    public static void render(PoseStack pose, MultiBufferSource buffers, float time,
            float brightness, int alpha, float tiltDegrees) {
        for (Layer layer : LAYERS) {
            float bob = Mth.sin(time * BOB_OMEGA + layer.bobPhase()) * layer.bobAmplitude();
            pose.pushPose();
            // 先浮动，再倾斜环面，保持上下浮动的主方向为竖直方向。
            pose.translate(0.0D, bob, 0.0D);
            pose.mulPose(Axis.XP.rotationDegrees(tiltDegrees));
            if (layer.spin() != 0.0F) {
                pose.mulPose(Axis.YP.rotationDegrees(time * layer.spin()));
            }
            VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucent(layer.texture()));
            drawQuad(pose, buffer, layer.size(), brightness, alpha);
            pose.popPose();
        }
    }

    /** 绘制保留透明画布的居中贴图四边形。 */
    private static void drawQuad(PoseStack pose, VertexConsumer buffer, float size,
            float brightness, int alpha) {
        Matrix4f matrix = pose.last().pose();
        float half = size / 2.0F;
        int light = 0xF000F0;
        int a = Mth.clamp(alpha, 0, 255);
        int c = Mth.clamp((int) (255 * brightness), 0, 255);
        buffer.addVertex(matrix, -half, 0.0F, -half).setColor(c, c, c, a).setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 1.0F, 0.0F);
        buffer.addVertex(matrix, half, 0.0F, -half).setColor(c, c, c, a).setUv(1.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 1.0F, 0.0F);
        buffer.addVertex(matrix, half, 0.0F, half).setColor(c, c, c, a).setUv(1.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 1.0F, 0.0F);
        buffer.addVertex(matrix, -half, 0.0F, half).setColor(c, c, c, a).setUv(0.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 1.0F, 0.0F);
    }
}
