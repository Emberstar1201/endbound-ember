package com.emberstar.endbounember.client;

import com.emberstar.endbounember.compat.IrisCompat;
import com.emberstar.endbounember.entity.StardustBlackHoleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** 星尘光环引力黑洞的球形客户端渲染器。 */
public class StardustBlackHoleRenderer extends EntityRenderer<StardustBlackHoleEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    // 原版自发光半透明实体层：NEW_ENTITY 顶点格式、实体着色器、透明混合及 COLOR_WRITE。
    static final RenderType RING_RENDER_TYPE = RenderType.entityTranslucentEmissive(TEXTURE, false);
    // 不透明实体层：写入球体深度，让黑洞可靠遮挡背面的粒子和光环。
    static final RenderType SOLID_RENDER_TYPE = RenderType.entitySolid(TEXTURE);
    private static final float RADIUS = 1.0F;
    private static final int LATITUDES = 16;
    private static final int LONGITUDES = 24;

    public StardustBlackHoleRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(StardustBlackHoleEntity entity, float entityYaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int packedLight) {
        if (IrisCompat.isRenderingShadowPass()) return;

        float progress = entity.lifeProgress(partialTick);
        float appear = Math.min(1.0F, (entity.getAgeTicks() + partialTick) / 4.0F);
        float fade = progress > 0.92F ? Math.max(0.0F, (1.0F - progress) / 0.08F) : 1.0F;
        Vec3 center = entity.getPosition(partialTick).add(0.0D, 1.0D, 0.0D);
        float distanceFade = HaloRitualPost.blackHoleDistanceWeight(
                center.distanceTo(this.entityRenderDispatcher.camera.getPosition()));
        float radius = RADIUS * appear * fade * distanceFade;
        if (radius <= 0.001F) return;
        HaloRitualPost.submitBlackHole(center, radius, appear * fade);

        pose.pushPose();
        pose.translate(0.0D, 1.0D, 0.0D);
        // 不透明实体层写入球体深度，使其可靠遮挡背面的光环；实体着色器保留原版/Iris 渲染语义。
        drawBlackSphere(pose, buffers.getBuffer(SOLID_RENDER_TYPE), radius);

        float time = (entity.getAgeTicks() + partialTick) * 0.035F;
        drawAccretionDisk(pose, buffers, radius, appear * fade * distanceFade, time);
        pose.popPose();
    }

    /** 万象归零只复用黑洞球体，不绘制外围吸积盘或星带。 */
    static void renderCore(PoseStack pose, MultiBufferSource buffers, float radius) {
        if (radius <= 0.001F) return;
        drawBlackSphere(pose, buffers.getBuffer(SOLID_RENDER_TYPE), radius);
    }

    private static void drawBlackSphere(PoseStack pose, VertexConsumer consumer, float radius) {
        PoseStack.Pose matrix = pose.last();
        for (int latitude = 0; latitude < LATITUDES; latitude++) {
            float v0 = latitude / (float) LATITUDES;
            float v1 = (latitude + 1) / (float) LATITUDES;
            float phi0 = (v0 - 0.5F) * (float) Math.PI;
            float phi1 = (v1 - 0.5F) * (float) Math.PI;
            float ring0 = (float) Math.cos(phi0);
            float ring1 = (float) Math.cos(phi1);
            float y0 = (float) Math.sin(phi0);
            float y1 = (float) Math.sin(phi1);
            for (int longitude = 0; longitude < LONGITUDES; longitude++) {
                float u0 = longitude / (float) LONGITUDES;
                float u1 = (longitude + 1) / (float) LONGITUDES;
                float theta0 = u0 * (float) (Math.PI * 2.0);
                float theta1 = u1 * (float) (Math.PI * 2.0);
                // 依 GL_CCW 从球面外侧观察为逆时针绕序；背面裁剪仍保持开启以避免半径内部重复绘制。
                addSphereVertex(consumer, matrix, radius, ring0, y0, theta0, u0, v0);
                addSphereVertex(consumer, matrix, radius, ring1, y1, theta0, u0, v1);
                addSphereVertex(consumer, matrix, radius, ring1, y1, theta1, u1, v1);
                addSphereVertex(consumer, matrix, radius, ring0, y0, theta1, u1, v0);
            }
        }
    }

    private static void addSphereVertex(VertexConsumer consumer, PoseStack.Pose pose, float radius,
            float ring, float y, float theta, float u, float v) {
        float x = ring * (float) Math.cos(theta);
        float z = ring * (float) Math.sin(theta);
        consumer.addVertex(pose, radius * x, radius * y, radius * z)
                .setColor(0.02F, 0.0F, 0.05F, 1.0F)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, x, y, z);
    }

    private static void drawAccretionDisk(PoseStack pose, MultiBufferSource buffers, float radius,
            float fade, float time) {
        VertexConsumer ring = buffers.getBuffer(RING_RENDER_TYPE);
        pose.pushPose();
        pose.mulPose(Axis.XP.rotation(0.20F));
        PoseStack.Pose matrix = pose.last();
        int segments = 96;
        int bands = 8;
        // 单张连续吸积圆环：内外缘透明、中部明亮，避免双层光幕和硬边塑料感。
        for (int band = 0; band < bands; band++) {
            float t0 = band / (float) bands;
            float t1 = (band + 1) / (float) bands;
            float r0 = radius * (1.10F + 0.55F * t0);
            float r1 = radius * (1.10F + 0.55F * t1);
            float profile0 = (float) Math.sin(Math.PI * t0);
            float profile1 = (float) Math.sin(Math.PI * t1);
            for (int i = 0; i < segments; i++) {
                float a0 = i * (float) (Math.PI * 2.0 / segments);
                float a1 = (i + 1) * (float) (Math.PI * 2.0 / segments);
                float flow0 = 0.78F + 0.22F * (float) Math.sin(a0 * 3.0F - time);
                float flow1 = 0.78F + 0.22F * (float) Math.sin(a1 * 3.0F - time);
                float alpha0 = 0.60F * fade * profile0 * profile0;
                float alpha1 = 0.60F * fade * profile1 * profile1;
                addRingVertex(ring, matrix, r0, a0, 0.54F, 0.80F, 1.0F, alpha0 * flow0);
                addRingVertex(ring, matrix, r0, a1, 0.54F, 0.80F, 1.0F, alpha0 * flow1);
                addRingVertex(ring, matrix, r1, a1, 0.54F, 0.80F, 1.0F, alpha1 * flow1);
                addRingVertex(ring, matrix, r1, a0, 0.54F, 0.80F, 1.0F, alpha1 * flow0);
            }
        }
        pose.popPose();
    }

    private static void addRingVertex(VertexConsumer consumer, PoseStack.Pose pose, float radius,
            float angle, float red, float green, float blue, float alpha) {
        float x = (float) Math.cos(angle) * radius;
        float z = (float) Math.sin(angle) * radius;
        consumer.addVertex(pose, x, 0.0F, z)
                .setColor(red, green, blue, alpha)
                .setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(StardustBlackHoleEntity entity) {
        return TEXTURE;
    }
}
