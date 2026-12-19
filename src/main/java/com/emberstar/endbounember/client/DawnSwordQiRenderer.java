package com.emberstar.endbounember.client;

import java.util.function.Function;

import com.emberstar.endbounember.entity.AnahitaSwordQiEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 共用的单片月牙弧刃：刃口朝局部 +Z，颜色由各发射来源指定。 */
public class DawnSwordQiRenderer<T extends Entity> extends EntityRenderer<T> {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final RenderType BLADE = RenderType.entityTranslucentEmissive(WHITE, false);
    private static final int SEGMENTS = 48;
    public static final Vec3 WHITE_COLOR = new Vec3(0.988D, 0.965D, 0.973D);
    public static final Vec3 BLUE_COLOR = new Vec3(0.18D, 0.68D, 1.0D);
    public static final Vec3 ANAHITA_COLOR = new Vec3(0.35D, 0.9D, 1.0D);
    private final Function<T, Vec3> color;

    public DawnSwordQiRenderer(EntityRendererProvider.Context context, Function<T, Vec3> color) {
        super(context);
        this.color = color;
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int packedLight) {
        Vec3 motion = entity.getDeltaMovement();
        if (motion.lengthSqr() < 1.0E-4D) return;
        Vec3 direction = motion.normalize();
        float appear = Math.min(1.0F, (entity.tickCount + partialTick) / 2.0F);
        Vec3 tint = this.color.apply(entity);
        VertexConsumer vertices = buffers.getBuffer(BLADE);

        pose.pushPose();
        boolean danmaku = entity instanceof AnahitaSwordQiEntity qi && qi.isDanmaku();
        if (danmaku) pose.scale(0.4F, 0.4F, 0.4F);
        int segments = danmaku ? 16 : SEGMENTS;
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(direction.x, direction.z)));
        pose.mulPose(Axis.XP.rotation((float) -Math.asin(direction.y)));
        // 绕飞行轴倾斜，不把月牙前缘转离运动方向。
        pose.mulPose(Axis.ZP.rotationDegrees(-25.0F));
        PoseStack.Pose matrix = pose.last();
        for (int i = 0; i < segments; i++) {
            float t0 = i / (float) segments;
            float t1 = (i + 1) / (float) segments;
            // 相邻带共享边界：细亮刃口、渐隐主体和短尾是一片连续曲面，不叠放完整月牙。
            strip(vertices, matrix, t0, t1, 0.0F, 0.025F, 0.96F, 0.85F, tint, appear);
            strip(vertices, matrix, t0, t1, 0.025F, 0.23F, 0.85F, 0.16F, tint, appear);
            strip(vertices, matrix, t0, t1, 0.23F, 0.48F, 0.16F, 0.0F, tint, appear);
            edgeThickness(vertices, matrix, t0, t1, tint, appear);
        }
        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffers, packedLight);
    }

    private static float taper(float t) {
        // 两端严格归零；椭圆弧与宽度包络分离，使尖端细长而非正弦宽板。
        return (float) Math.pow(Math.max(0.0D, Math.sin(Math.PI * t)), 0.85D);
    }

    private static float x(float t) {
        return 1.4F * (float) Math.sin((t * 2.0F - 1.0F) * 1.35F);
    }

    private static float z(float t, float inset) {
        return 0.75F * (float) Math.cos((t * 2.0F - 1.0F) * 1.35F) - 0.2F - inset * taper(t);
    }

    private static void strip(VertexConsumer vertices, PoseStack.Pose pose, float t0, float t1,
            float front, float back, float frontAlpha, float backAlpha, Vec3 color, float alpha) {
        vertex(vertices, pose, x(t0), 0.0F, z(t0, front), color, frontAlpha * alpha, false);
        vertex(vertices, pose, x(t0), 0.0F, z(t0, back), color, backAlpha * alpha, false);
        vertex(vertices, pose, x(t1), 0.0F, z(t1, back), color, backAlpha * alpha, false);
        vertex(vertices, pose, x(t1), 0.0F, z(t1, front), color, frontAlpha * alpha, false);
    }

    private static void edgeThickness(VertexConsumer vertices, PoseStack.Pose pose, float t0, float t1,
            Vec3 color, float alpha) {
        // 仅给刃口加薄侧面，侧视仍有亮线，不额外复制一整片斩击。
        float h0 = 0.025F * taper(t0);
        float h1 = 0.025F * taper(t1);
        vertex(vertices, pose, x(t0), h0, z(t0, 0.012F), color, 0.8F * alpha, true);
        vertex(vertices, pose, x(t0), -h0, z(t0, 0.012F), color, 0.8F * alpha, true);
        vertex(vertices, pose, x(t1), -h1, z(t1, 0.012F), color, 0.8F * alpha, true);
        vertex(vertices, pose, x(t1), h1, z(t1, 0.012F), color, 0.8F * alpha, true);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, float x, float y, float z,
            Vec3 color, float alpha, boolean side) {
        vertices.addVertex(pose.pose(), x, y, z)
                .setColor((float) color.x, (float) color.y, (float) color.z, alpha)
                .setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, side ? 0.0F : 1.0F, side ? 1.0F : 0.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return WHITE;
    }
}
