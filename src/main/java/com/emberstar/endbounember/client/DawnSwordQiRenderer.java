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
    /** 扇符的金色弹体，与星环的青色区分。 */
    public static final Vec3 DANMAKU_FAN_COLOR = new Vec3(1.0D, 0.82D, 0.45D);
    private static final Vec3 CORE_COLOR = new Vec3(0.97D, 0.99D, 1.0D);
    private final Function<T, Vec3> color;

    public DawnSwordQiRenderer(EntityRendererProvider.Context context, Function<T, Vec3> color) {
        super(context);
        this.color = color;
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int packedLight) {
        // 弹幕改为朝镜头的发光光弹，与月牙剑气彻底分开渲染。
        if (entity instanceof AnahitaSwordQiEntity qi && qi.isDanmaku()) {
            this.renderDanmakuOrb(entity, qi, partialTick, pose, buffers);
            super.render(entity, entityYaw, partialTick, pose, buffers, packedLight);
            return;
        }
        Vec3 motion = entity.getDeltaMovement();
        if (motion.lengthSqr() < 1.0E-4D) return;
        Vec3 direction = motion.normalize();
        float appear = Math.min(1.0F, (entity.tickCount + partialTick) / 2.0F);
        Vec3 tint = this.color.apply(entity);
        VertexConsumer vertices = buffers.getBuffer(BLADE);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(direction.x, direction.z)));
        pose.mulPose(Axis.XP.rotation((float) -Math.asin(direction.y)));
        // 绕飞行轴倾斜，不把月牙前缘转离运动方向。
        pose.mulPose(Axis.ZP.rotationDegrees(-25.0F));
        PoseStack.Pose matrix = pose.last();
        for (int i = 0; i < SEGMENTS; i++) {
            float t0 = i / (float) SEGMENTS;
            float t1 = (i + 1) / (float) SEGMENTS;
            // 相邻带共享边界：细亮刃口、渐隐主体和短尾是一片连续曲面，不叠放完整月牙。
            strip(vertices, matrix, t0, t1, 0.0F, 0.025F, 0.96F, 0.85F, tint, appear);
            strip(vertices, matrix, t0, t1, 0.025F, 0.23F, 0.85F, 0.16F, tint, appear);
            strip(vertices, matrix, t0, t1, 0.23F, 0.48F, 0.16F, 0.0F, tint, appear);
            edgeThickness(vertices, matrix, t0, t1, tint, appear);
        }
        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffers, packedLight);
    }

    /** 弹幕光弹：始终朝向镜头的柔边光球，中心亮白、外围按弹种染成青色或金色。 */
    private void renderDanmakuOrb(T entity, AnahitaSwordQiEntity qi, float partialTick, PoseStack pose,
            MultiBufferSource buffers) {
        float appear = Math.min(1.0F, (qi.tickCount + partialTick) / 2.0F);
        float pulse = 1.0F + 0.06F * (float) Math.sin((qi.tickCount + partialTick) * 0.65D);
        float scale = (0.35F + 0.65F * appear) * pulse;
        Vec3 tint = this.color.apply(entity);
        VertexConsumer vertices = buffers.getBuffer(BLADE);
        pose.pushPose();
        pose.mulPose(this.entityRenderDispatcher.cameraOrientation());
        pose.scale(scale, scale, scale);
        // 外层柔光与内层亮核都用顶点透明度向边缘渐隐的圆盘，边缘无硬轮廓。
        orbDisc(vertices, pose.last(), 0.48F, tint, 0.50F, 0.0F);
        orbDisc(vertices, pose.last(), 0.19F, CORE_COLOR, 0.95F, 0.0F);
        pose.popPose();
    }

    /** 两层同心环带拼成的柔边圆盘；内环从中心高透明度过渡到中环，外环再渐隐到 0。 */
    private static void orbDisc(VertexConsumer vertices, PoseStack.Pose pose, float radius, Vec3 color,
            float centerAlpha, float edgeAlpha) {
        final int segments = 18;
        float midRadius = radius * 0.45F;
        float midAlpha = centerAlpha * 0.55F + edgeAlpha * 0.45F;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0D * i / segments;
            double a1 = Math.PI * 2.0D * (i + 1) / segments;
            ringQuad(vertices, pose, 0.0F, midRadius, a0, a1, color, centerAlpha, midAlpha);
            ringQuad(vertices, pose, midRadius, radius, a0, a1, color, midAlpha, edgeAlpha);
        }
    }

    private static void ringQuad(VertexConsumer vertices, PoseStack.Pose pose, float inner, float outer,
            double a0, double a1, Vec3 color, float innerAlpha, float outerAlpha) {
        float cos0 = (float) Math.cos(a0), sin0 = (float) Math.sin(a0);
        float cos1 = (float) Math.cos(a1), sin1 = (float) Math.sin(a1);
        vertex(vertices, pose, cos0 * inner, sin0 * inner, 0.0F, color, innerAlpha, false);
        vertex(vertices, pose, cos1 * inner, sin1 * inner, 0.0F, color, innerAlpha, false);
        vertex(vertices, pose, cos1 * outer, sin1 * outer, 0.0F, color, outerAlpha, false);
        vertex(vertices, pose, cos0 * outer, sin0 * outer, 0.0F, color, outerAlpha, false);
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
