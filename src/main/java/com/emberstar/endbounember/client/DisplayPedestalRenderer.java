package com.emberstar.endbounember.client;

import com.emberstar.endbounember.block.DisplayPedestalBlockEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 展示台渲染器：把展示中的物品悬浮在台面中心上方，缓慢自转并上下浮动。
 * <p>
 * 产物仪式使用主题法阵、星轨、收束与诞生演出，按服务端同步的仪式起始时间计算。
 */
public class DisplayPedestalRenderer implements BlockEntityRenderer<DisplayPedestalBlockEntity> {
    /** 物品悬浮高度（台面顶部 1.0 格之上再抬高） */
    private static final float HOVER_HEIGHT = 1.35F;
    /** 上下浮动幅度（格） */
    private static final float BOB_AMPLITUDE = 0.08F;
    /** 浮动角速度 */
    private static final float BOB_OMEGA = 0.08F;
    /** 自转速度（度/ tick） */
    private static final float SPIN_SPEED = 1.2F;
    /** 仪式期间额外升起的高度 */
    private static final float RITUAL_RISE = 0.55F;
    /** 仪式期间额外放大的倍数 */
    private static final float RITUAL_SCALE = 0.45F;
    /** 仪式期间的前倾角度（度） */
    private static final float RITUAL_TILT = 20.0F;

    private final ItemRenderer itemRenderer;

    public DisplayPedestalRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    private static final float TAU = Mth.PI * 2.0F;
    private static final int LILAC = 0xC4ADFF;
    private static final int STARLIGHT = 0xA9ECFF;
    private static final int PALE_GOLD = 0xFFEBC4;

    private record RitualTheme(int primary, int secondary, int accent) {}

    private static final RitualTheme HALO_THEME = new RitualTheme(LILAC, STARLIGHT, PALE_GOLD);
    /** 晨曦护符：自地平线升起的暖金色晨光。 */
    private static final RitualTheme AMULET_THEME = new RitualTheme(0xFFB347, 0xFFDD9C, 0xFFF6DF);
    /** 阿娜希塔护符：星尘的淡紫为主，叠加晨曦的金色与浅金晨雾。 */
    private static final RitualTheme ANAHITA_THEME = new RitualTheme(LILAC, 0xFFC978, 0xFFF4E8);
    private static final RitualTheme LIFE_THEME = new RitualTheme(0x55C878, 0xAFFFC4, 0xECFFD0);
    private static final RitualTheme OCEAN_THEME = new RitualTheme(0x387FDB, 0x67E5EC, 0xD3FCFF);
    private static final RitualTheme VOID_THEME = new RitualTheme(0x4B217F, 0xB367FF, 0xE3C4FF);

    private static RitualTheme ritualTheme(DisplayPedestalBlockEntity.RitualType type) {
        // 召唤不产生物品，继续使用原有演出；所有产物共用星盘与诞生光效的同一套配色。
        return switch (type) {
            case HALO -> HALO_THEME;
            case AMULET -> AMULET_THEME;
            case ANAHITA -> ANAHITA_THEME;
            case LIFE_STAR -> LIFE_THEME;
            case OCEAN_STAR -> OCEAN_THEME;
            case VOID_STAR -> VOID_THEME;
            case HEROBRINE -> null;
        };
    }

    // Iris 会将闪电着色器映射到专用光影通道；无纹理环带使用基础位置颜色管线。
    // 透明四边形按距离排序，保留场景遮挡但不写深度，避免环带互相截断。
    private static final RenderType RITUAL_LIGHT = RenderType.create("endbound_ember_halo_ritual",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.MAIN_TARGET)
                    .createCompositeState(false));

    @Override
    public void render(DisplayPedestalBlockEntity pedestal, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int packedLight, int packedOverlay) {
        Level level = pedestal.getLevel();
        if (level == null) return;
        RitualTheme theme = pedestal.isRitualActive() ? ritualTheme(pedestal.getRitualType()) : null;
        // 先读取整数 tick 再叠加插值，星盘与所有产物核心共用这一个同步时刻。
        float elapsed = pedestal.isRitualActive() ? Math.max(0, pedestal.getRitualElapsed(0) + partialTick) : -1;
        if (theme != null) renderProductRitual(pedestal, elapsed, theme, pose, buffers);

        ItemStack stack = pedestal.getStoredItem();
        if (stack.isEmpty()) return;
        double time = pedestal.getAnimationTime() + partialTick;
        float progress = elapsed < 0 ? 0 : Mth.clamp(elapsed / pedestal.getRitualDuration(), 0, 1);
        float ritualCurve = Mth.sin(progress * Mth.PI);
        float bob = Mth.sin((float) (time * BOB_OMEGA)) * BOB_AMPLITUDE;
        float height = HOVER_HEIGHT + bob + ritualCurve * RITUAL_RISE;
        float scale = 0.75F + ritualCurve * RITUAL_SCALE;
        float spin = (float) (time * (SPIN_SPEED + progress * 14.0F));
        float tilt = ritualCurve * RITUAL_TILT;
        if (theme != null) {
            float swap = pedestal.getRitualType().swapTick();
            float charge = smooth(elapsed / (swap - 20));
            // 按实际余辉时长落定，20 tick 与 80 tick 的仪式都在结束时平滑接回日常悬浮。
            float settle = smooth((elapsed - swap) / (pedestal.getRitualDuration() - swap));
            float energy = charge * (1 - settle);
            height = HOVER_HEIGHT + bob * (1 - energy) + 1.65F * energy;
            scale = 0.75F + 0.4F * energy;
            // 附加旋转在结束时恰好为整圈，且首尾速度为零，落定后能接回平时的悬浮展示。
            spin = (float) (time * SPIN_SPEED) + 1080 * smooth(elapsed / swap) + 360 * settle;
            tilt = 0;
        }
        pose.pushPose();
        pose.translate(0.5D, height, 0.5D);
        pose.mulPose(Axis.YP.rotationDegrees(spin % 360));
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        pose.scale(scale, scale, scale);
        // 所有产物仪式的核心全亮显示，阴暗环境下也能看清成型；不透传方块破坏裂痕。
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, theme != null ? LightTexture.FULL_BRIGHT : packedLight,
                OverlayTexture.NO_OVERLAY, pose, buffers, level, 0);
        pose.popPose();
    }

    /** 所有图形仅由同步时钟计算；中途进入范围的旁观者直接看到当前阶段，不会重播开场。 */
    private static void renderProductRitual(DisplayPedestalBlockEntity pedestal, float elapsed, RitualTheme theme,
            PoseStack pose, MultiBufferSource buffers) {
        float swap = pedestal.getRitualType().swapTick();
        float duration = pedestal.getRitualDuration();
        if (elapsed >= duration) return;
        float appear = smooth(elapsed / 40);
        float settle = smooth((elapsed - swap) / (duration - swap));
        float fade = appear * (1 - settle);
        float charge = smooth(elapsed / (swap - 20));
        float hush = elapsed < swap ? smooth((elapsed - swap + 20) / 20)
                : 1 - smooth((elapsed - swap) / 14);
        // 虚空主题只反转星盘与轨道方向，HALO 的几何、转速和各阶段时序保持原样。
        float direction = pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.VOID_STAR ? -1 : 1;
        float spin = elapsed * 0.006F * direction;
        float radius = 2.5F;
        BlockPos center = pedestal.getBlockPos();
        for (BlockPos source : pedestal.getAltarPedestals()) {
            float dx = source.getX() - center.getX();
            float dz = source.getZ() - center.getZ();
            radius = Math.max(radius, Mth.sqrt(dx * dx + dz * dz) + 0.45F);
        }
        VertexConsumer light = buffers.getBuffer(RITUAL_LIGHT);
        pose.pushPose();
        pose.translate(0.5D, 0.055D, 0.5D);
        // 底座上的同心圆与八芒刻线逐段点亮，给仪式一个清晰可见的起点。
        float groundAlpha = fade * (1 - hush * 0.8F);
        float trace = smooth(elapsed / 50);
        ring(pose, light, radius, 0.035F, -spin, trace, theme.primary(), 0.65F * groundAlpha);
        ring(pose, light, radius * 0.94F, 0.014F, spin, trace, theme.secondary(), 0.55F * groundAlpha);
        ring(pose, light, radius * 0.62F, 0.022F, spin, trace, theme.accent(), 0.45F * groundAlpha);
        for (int i = 0; i < 24; i++) {
            float a = i * TAU / 24 - spin;
            float r0 = radius * 0.97F;
            float r1 = radius * (i % 3 == 0 ? 1.055F : 1.015F);
            float alpha = groundAlpha * smooth((elapsed - i) / 15);
            line(pose, light, Mth.cos(a) * r0, Mth.sin(a) * r0,
                    Mth.cos(a) * r1, Mth.sin(a) * r1, 0.022F, theme.accent(), alpha * 0.5F);
        }
        for (int i = 0; i < 8; i++) {
            float a = i * TAU / 8 + spin * 0.3F;
            float b = a + 3 * TAU / 8;
            float r = radius * 0.82F;
            line(pose, light, Mth.cos(a) * r, Mth.sin(a) * r,
                    Mth.cos(b) * r, Mth.sin(b) * r, 0.015F, theme.primary(), 0.23F * groundAlpha * trace);
        }
        // 只在原星盘内轻描主题纹样，沿用同一淡入淡出，不改动 HALO 的几何。
        switch (pedestal.getRitualType()) {
            case LIFE_STAR -> {
                for (int i = 0; i < 6; i++) {
                    float a = i * TAU / 6 + spin * 0.3F;
                    float root = radius * 0.3F;
                    float tip = radius * 0.58F;
                    for (int side = -1; side <= 1; side += 2) {
                        float b = a + side * 0.14F;
                        float x = Mth.cos(b) * radius * 0.44F;
                        float z = Mth.sin(b) * radius * 0.44F;
                        line(pose, light, Mth.cos(a) * root, Mth.sin(a) * root, x, z,
                                0.015F, theme.secondary(), 0.3F * groundAlpha * trace);
                        line(pose, light, x, z, Mth.cos(a) * tip, Mth.sin(a) * tip,
                                0.015F, theme.secondary(), 0.3F * groundAlpha * trace);
                    }
                }
            }
            case OCEAN_STAR -> {
                for (int i = 0; i < 2; i++) {
                    float wave = (elapsed * 0.015F + i * 0.5F) % 1;
                    ring(pose, light, radius * (0.25F + 0.5F * wave), 0.018F, 0, 1,
                            theme.secondary(), 0.25F * groundAlpha * trace * Mth.sin(wave * Mth.PI));
                }
            }
            case AMULET -> {
                // 晨曦：十二道长短相间的晨光从内盘舒展向外，像日出前扫过地平线的第一束光。
                for (int i = 0; i < 12; i++) {
                    float a = i * TAU / 12 + spin * 0.18F;
                    float root = radius * 0.34F;
                    float tip = radius * ((i & 1) == 0 ? 0.94F : 0.72F);
                    line(pose, light, Mth.cos(a) * root, Mth.sin(a) * root,
                            Mth.cos(a) * tip, Mth.sin(a) * tip, 0.016F,
                            (i & 1) == 0 ? theme.primary() : theme.secondary(),
                            0.3F * groundAlpha * trace);
                }
            }
            case ANAHITA -> {
                // 阿娜希塔：八道淡紫星尘芒与八道错位的金色晨光交叠，呈现星尘与晨曦的合奏。
                for (int i = 0; i < 8; i++) {
                    float a = i * TAU / 8 - spin * 0.35F;
                    line(pose, light, Mth.cos(a) * radius * 0.36F, Mth.sin(a) * radius * 0.36F,
                            Mth.cos(a) * radius * 0.86F, Mth.sin(a) * radius * 0.86F,
                            0.017F, theme.primary(), 0.3F * groundAlpha * trace);
                    float b = a + TAU / 16 + spin * 0.55F;
                    line(pose, light, Mth.cos(b) * radius * 0.52F, Mth.sin(b) * radius * 0.52F,
                            Mth.cos(b) * radius * 0.92F, Mth.sin(b) * radius * 0.92F,
                            0.012F, theme.secondary(), 0.26F * groundAlpha * trace);
                }
            }
            default -> {}
        }
        int index = 0;
        for (BlockPos source : pedestal.getAltarPedestals()) {
            // 材料结算后同步淡去源头标记，不让已经清空的材料台继续向核心输送能量。
            float wake = smooth((elapsed - 12 - index++ * 5) / 18) * groundAlpha
                    * (1 - smooth((elapsed - swap) / 10));
            float dx = source.getX() - center.getX();
            float dz = source.getZ() - center.getZ();
            line(pose, light, dx, dz, dx * (1 - trace), dz * (1 - trace),
                    0.02F, theme.secondary(), 0.3F * wake);
            pose.pushPose();
            pose.translate(dx, source.getY() - center.getY() + 1.4D, dz);
            ring(pose, light, 0.38F, 0.022F, -spin * 3, 1, theme.accent(), 0.65F * wake);
            star(pose, light, 0, 0, 0.18F, theme.secondary(), 0.65F * wake);
            pose.popPose();
        }
        pose.popPose();

        // 三道倾斜星轨包围升起的核心，临近成型时向内收束，留出短暂的停顿。
        float height = HOVER_HEIGHT + 1.65F * charge * (1 - settle);
        float orbitAlpha = fade * smooth((elapsed - 35) / 65);
        float orbitRadius = (1.25F + 0.35F * charge) * (1 - hush * 0.84F);
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            pose.translate(0.5D, height, 0.5D);
            pose.mulPose(Axis.YP.rotation(spin + i * TAU / 3));
            pose.mulPose(Axis.XP.rotation(0.65F + i * 0.35F));
            float r = orbitRadius + i * 0.07F;
            float rotation = elapsed * (i == 1 ? -0.025F : 0.02F) * direction + i * TAU / 3;
            int color = i == 1 ? theme.accent() : theme.secondary();
            // 三条轨道必须完整闭合；同一相位下外层柔光比内芯稍宽，避免接缝看起来像断弧。
            ring(pose, light, r, 0.15F, rotation, 1.0F, color, 0.055F * orbitAlpha);
            ring(pose, light, r, 0.032F, rotation, 1.0F, color, 0.75F * orbitAlpha);
            for (int j = 0; j < 3; j++) {
                float angle = rotation + j * TAU / 3;
                star(pose, light, Mth.cos(angle) * r, Mth.sin(angle) * r,
                        0.12F, theme.accent(), orbitAlpha);
            }
            pose.popPose();
        }
        if (elapsed >= swap) renderProductBirth(elapsed - swap, duration - swap, theme, pose, light);
    }

    /** 成型瞬间的光柱与双层冲击环迅速释放，之后只剩缓慢衰减的星轨。 */
    private static void renderProductBirth(float age, float afterglow, RitualTheme theme, PoseStack pose,
            VertexConsumer light) {
        // 原诞生光效最晚在第 52 tick 淡尽；余辉不足时等比压缩，HALO 的 80 tick 时序不变。
        // 20 tick 的产物也能播完双环与光柱，结束时透明度归零，不会被仪式状态硬切掉。
        age /= Math.min(1.0F, afterglow / 52.0F);
        if (age < 40) {
            float t = age / 40;
            float radius = 0.4F + 7 * (1 - (1 - t) * (1 - t));
            float alpha = (1 - t) * (1 - t);
            pose.pushPose();
            pose.translate(0.5D, 3.0D, 0.5D);
            ring(pose, light, radius, 0.25F, 0, 1, theme.secondary(), 0.16F * alpha);
            ring(pose, light, radius, 0.045F, 0, 1, theme.accent(), 0.9F * alpha);
            pose.popPose();
        }
        if (age >= 8 && age < 52) {
            float t = (age - 8) / 44;
            pose.pushPose();
            pose.translate(0.5D, 0.12D + t * 0.7D, 0.5D);
            ring(pose, light, 0.5F + 6.5F * t, 0.055F, 0, 1, theme.primary(), 0.65F * (1 - t));
            pose.popPose();
        }
        float beam = 1 - smooth(age / 28);
        if (beam <= 0) return;
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            pose.translate(0.5D, 3.7D, 0.5D);
            pose.mulPose(Axis.YP.rotation(i * TAU / 3));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            line(pose, light, 0, -3.5F, 0, 3.5F, 0.65F * beam, theme.primary(), 0.07F * beam);
            line(pose, light, 0, -3.5F, 0, 3.5F, 0.055F * beam, theme.secondary(), 0.7F * beam);
            pose.popPose();
        }
    }

    private static float smooth(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void ring(PoseStack pose, VertexConsumer light, float radius, float width,
            float rotation, float fraction, int color, float alpha) {
        if (fraction <= 0 || alpha <= 0.001F) return;
        int segments = Math.max(1, Mth.ceil(96 * fraction));
        float step = TAU * fraction / segments;
        float outer = radius + width * 0.5F;
        float inner = Math.max(0, radius - width * 0.5F);
        PoseStack.Pose matrix = pose.last();
        for (int i = 0; i < segments; i++) {
            float a = rotation + i * step;
            // 完整圆环末段直接复用起点，相邻段也采用同一公式，避免浮点误差留下闭合缝。
            float b = fraction == 1.0F && i == segments - 1 ? rotation : rotation + (i + 1) * step;
            float cosA = Mth.cos(a), sinA = Mth.sin(a);
            float cosB = Mth.cos(b), sinB = Mth.sin(b);
            // 相邻扇段共享完全相同的边界顶点，避免逐段独立画线留下细缝，使完整星轨视觉上闭合。
            vertex(light, matrix, cosA * outer, sinA * outer, color, alpha);
            vertex(light, matrix, cosB * outer, sinB * outer, color, alpha);
            vertex(light, matrix, cosB * inner, sinB * inner, color, alpha);
            vertex(light, matrix, cosA * inner, sinA * inner, color, alpha);
            // NO_CULL 已保证双面可见，不再提交重合的反面，避免重复混合影响透明排序。
        }
    }

    private static void star(PoseStack pose, VertexConsumer light, float x, float z, float size,
            int color, float alpha) {
        line(pose, light, x - size, z, x + size, z, size * 0.18F, color, alpha);
        line(pose, light, x, z - size, x, z + size, size * 0.18F, color, alpha);
    }

    /** 使用关闭背面剔除的 POSITION_COLOR 四边形，俯视、平视和仰视均可见。 */
    private static void line(PoseStack pose, VertexConsumer light, float x0, float z0, float x1, float z1,
            float width, int color, float alpha) {
        if (alpha <= 0.001F) return;
        float dx = x1 - x0;
        float dz = z1 - z0;
        float length = Mth.sqrt(dx * dx + dz * dz);
        if (length < 0.0001F) return;
        float nx = -dz / length * width * 0.5F;
        float nz = dx / length * width * 0.5F;
        PoseStack.Pose matrix = pose.last();
        vertex(light, matrix, x0 + nx, z0 + nz, color, alpha);
        vertex(light, matrix, x1 + nx, z1 + nz, color, alpha);
        vertex(light, matrix, x1 - nx, z1 - nz, color, alpha);
        vertex(light, matrix, x0 - nx, z0 - nz, color, alpha);
    }

    private static void vertex(VertexConsumer light, PoseStack.Pose pose, float x, float z, int color, float alpha) {
        light.addVertex(pose, x, 0, z).setColor((color >> 16) & 255, (color >> 8) & 255, color & 255,
                (int) (Mth.clamp(alpha, 0, 1) * 255));
    }

    @Override
    public AABB getRenderBoundingBox(DisplayPedestalBlockEntity pedestal) {
        // 诞生冲击环最大半径 7.4 格，不能沿用一格方块的裁剪盒，否则转身时整场演出会消失。
        if (pedestal.isRitualActive() && ritualTheme(pedestal.getRitualType()) != null) {
            return new AABB(pedestal.getBlockPos()).inflate(8, 7, 8);
        }
        return new AABB(pedestal.getBlockPos()).inflate(0.3D, 1.0D, 0.3D);
    }
}
