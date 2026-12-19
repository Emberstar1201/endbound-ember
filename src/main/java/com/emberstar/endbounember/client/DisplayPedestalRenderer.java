package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.block.DisplayPedestalBlockEntity;
import com.emberstar.endbounember.compat.IrisCompat;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 展示台渲染器：把展示中的物品悬浮在台面中心上方，缓慢自转并上下浮动。
 * <p>
 * 产物仪式使用主题法阵、星轨、收束与诞生演出，按服务端同步的仪式起始时间计算。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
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
    /** 生命之星以墨绿描绘八芒星与藤茎，浅绿勾勒叶片、叶脉与星点。 */
    private static final RitualTheme LIFE_THEME = new RitualTheme(0x1B6046, 0xADE8A1, 0xADE8A1);
    private static final net.minecraft.network.chat.Component LIFE_RUNES =
            net.minecraft.network.chat.Component.literal("vita").withStyle(style -> style.withFont(
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("alt")));
    private static final RitualTheme OCEAN_THEME = new RitualTheme(0x387FDB, 0x67E5EC, 0xD3FCFF);
    private static final RitualTheme VOID_THEME = new RitualTheme(0x4B217F, 0xB367FF, 0xE3C4FF);

    private static RitualTheme ritualTheme(DisplayPedestalBlockEntity.RitualType type) {
        // 召唤不产生物品，继续使用原有演出；所有产物共用星盘与诞生光效的同一套配色。
        return switch (type) {
            case HALO -> HALO_THEME;
            case AMULET -> AMULET_THEME;
            case ANAHITA -> ANAHITA_THEME;
            case LIFE_STAR, ENHANCED_LIFE_STAR, LIFE_HALO -> LIFE_THEME;
            case OCEAN_STAR -> OCEAN_THEME;
            case VOID_STAR -> VOID_THEME;
            case HEROBRINE -> null;
        };
    }

    // 透明光效使用粒子着色器和对应顶点格式，避免被光影解释为实体材质 G-buffer。
    private static final RenderType RITUAL_LIGHT = RenderType.create(
            "endbound_ember_ritual_light", DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS,
            65536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getParticleShader))
                    .setTextureState(new RenderStateShard.TextureStateShard(
                            ResourceLocation.withDefaultNamespace("textures/misc/white.png"), false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final Map<DisplayPedestalBlockEntity, Float> RITUALS = new LinkedHashMap<>();

    @SubscribeEvent
    public static void beforeFrame(RenderFrameEvent.Pre event) {
        RITUALS.clear();
    }

    @SubscribeEvent
    public static void renderRituals(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES
                || RITUALS.isEmpty() || IrisCompat.isRenderingShadowPass()) return;
        // 此阶段仍绑定原版粒子目标（或光影自己的透明目标），不能手动切回主帧缓冲。
        try (ByteBufferBuilder geometry = new ByteBufferBuilder(65536);
                ByteBufferBuilder text = new ByteBufferBuilder(4096)) {
            var fixed = new LinkedHashMap<RenderType, ByteBufferBuilder>();
            fixed.put(RITUAL_LIGHT, geometry);
            var buffers = MultiBufferSource.immediateWithBuffers(fixed, text);
            Vec3 camera = event.getCamera().getPosition();
            PoseStack pose = new PoseStack();
            for (var entry : RITUALS.entrySet()) {
                DisplayPedestalBlockEntity pedestal = entry.getKey();
                if (pedestal.isRemoved() || pedestal.getLevel() != Minecraft.getInstance().level
                        || !pedestal.isRitualActive()) continue;
                RitualTheme theme = ritualTheme(pedestal.getRitualType());
                if (theme == null) continue;
                BlockPos pos = pedestal.getBlockPos();
                pose.pushPose();
                pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
                renderProductRitual(pedestal, entry.getValue(), theme, pose, buffers);
                pose.popPose();
            }
            buffers.endBatch();
        } finally {
            RITUALS.clear();
        }
    }

    @Override
    public void render(DisplayPedestalBlockEntity pedestal, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int packedLight, int packedOverlay) {
        Level level = pedestal.getLevel();
        if (level == null) return;
        RitualTheme theme = pedestal.isRitualActive() ? ritualTheme(pedestal.getRitualType()) : null;
        // 先读取整数 tick 再叠加插值，星盘与所有产物核心共用这一个同步时刻。
        float elapsed = pedestal.isRitualActive() ? Math.max(0, pedestal.getRitualElapsed(0) + partialTick) : -1;
        if (theme != null && !IrisCompat.isRenderingShadowPass()) RITUALS.put(pedestal, elapsed);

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
            if (theme == HALO_THEME) {
                HaloRitualPost.submit(pedestal, elapsed, height);
                // 等服务端确认替换再展开光环，避免网络延迟时旧材料重新出现。
                scale *= pedestal.isRitualSwapped() ? smooth((elapsed - swap) / 16)
                        : 1 - smooth((elapsed - swap + 68) / 38);
                if (scale < 0.001F) return;
            }
            if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.LIFE_HALO) {
                HaloRitualPost.submit(pedestal, elapsed, height);
                spin = (float) (time * SPIN_SPEED) + 360 * smooth(elapsed / swap) + 360 * settle;
            }
            tilt = 0;
        }
        float displayWeight = pedestal.isRitualActive()
                ? smooth((elapsed - pedestal.getRitualDuration() + 40) / 40) : 1;
        HaloRitualPost.submitDisplay(pedestal, height, displayWeight);
        pose.pushPose();
        pose.translate(0.5D, height, 0.5D);
        pose.mulPose(Axis.YP.rotationDegrees(spin % 360));
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        pose.scale(scale, scale, scale);
        // 方块被破坏时，原版会用裂纹贴花缓冲区重新渲染方块实体；物品模型使用的 cutout/solid
        // 渲染类型会接受该贴花，导致悬浮物品位置出现破坏纹路。这里改用未经贴花包裹的全局
        // 缓冲区绘制物品，正常渲染阶段与破坏阶段写出的仍是同一批次，因此不影响显示顺序。
        MultiBufferSource itemBuffers = Minecraft.getInstance().renderBuffers().bufferSource();
        // 所有产物仪式的核心全亮显示，阴暗环境下也能看清成型；不透传方块破坏裂痕。
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, theme != null ? LightTexture.FULL_BRIGHT : packedLight,
                OverlayTexture.NO_OVERLAY, pose, itemBuffers, level, 0);
        pose.popPose();
    }

    /** 所有图形仅由同步时钟计算；中途进入范围的旁观者直接看到当前阶段，不会重播开场。 */
    private static void renderProductRitual(DisplayPedestalBlockEntity pedestal, float elapsed, RitualTheme theme,
            PoseStack pose, MultiBufferSource buffers) {
        float swap = pedestal.getRitualType().swapTick();
        float duration = pedestal.getRitualDuration();
        if (elapsed >= duration) return;
        if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.LIFE_HALO) {
            renderLifeHaloRitual(pedestal, elapsed, pose, buffers);
            return;
        }
        float appear = smooth(elapsed / 40);
        float settle = smooth((elapsed - swap) / (duration - swap));
        float fade = appear * (1 - settle);
        float charge = smooth(elapsed / (swap - 20));
        float hush = elapsed < swap ? smooth((elapsed - swap + 20) / 20)
                : 1 - smooth((elapsed - swap) / 14);
        // 虚空星轨沿反方向运转，其余仪式保持原有方向与速度。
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
        boolean lifeStar = pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.LIFE_STAR
                || pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.ENHANCED_LIFE_STAR;
        boolean octagram = lifeStar || pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.HALO;
        float groundAlpha = fade * (1 - hush * 0.8F);
        if (theme == HALO_THEME) groundAlpha *= 1 - smooth((elapsed - swap + 100) / 70);
        float trace = smooth(elapsed / 50);
        if (octagram) {
            // 生命之星直接复用光环的正八芒星与三层断弧，方向叶片仍按材料台坐标独立映射。
            renderHaloGround(pose, light, radius, elapsed, swap, spin, groundAlpha, theme);
        } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.OCEAN_STAR) {
            renderOceanGround(pose, light, radius, elapsed, swap, groundAlpha, theme);
        } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.VOID_STAR) {
            renderVoidGround(pose, light, radius, elapsed, swap, groundAlpha, theme);
        } else {
            // 其他产物仪式沿用原有星盘底纹与对应主题刻线。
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
            // 未使用专属法阵的产物继续描绘星盘内的主题纹样。
            switch (pedestal.getRitualType()) {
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
        }
        int index = 0;
        for (BlockPos source : pedestal.getAltarPedestals()) {
            // 材料结算后同步淡去源头标记，不让已经清空的材料台继续向核心输送能量。
            int sourceIndex = index++;
            float wake = smooth((elapsed - 12 - sourceIndex * 5) / 18) * groundAlpha
                    * (1 - smooth((elapsed - swap) / 10));
            if (lifeStar) {
                wake = smooth((elapsed - 6 - sourceIndex * 3) / 12.0F) * groundAlpha
                        * (1 - smooth((elapsed - swap) / 10));
            }
            if (octagram) {
                // 八方向的材料标记与叶片保留到终幕，在第 480～500 tick 随八芒星一起淡去。
                wake *= 1 - smooth((elapsed - (swap - 40)) / 20);
            }
            float dx = source.getX() - center.getX();
            float dz = source.getZ() - center.getZ();
            if (theme == HALO_THEME) {
                wake = smooth((elapsed - 16 - sourceIndex * 11) / 16) * groundAlpha;
                if (wake <= 0.001F) continue;
            }
            if (theme == HALO_THEME) {
                renderStarRibbon(pose, light, dx, dz, source.getY() - center.getY() + 1.35F,
                        HOVER_HEIGHT + 1.65F * charge - 0.055F, elapsed, sourceIndex, wake);
                continue;
            } else if (lifeStar) {
                float stemGrowth = smooth((elapsed - 12 - sourceIndex * 3) / 64.0F);
                renderLifeStem(pose, light, dx, dz, stemGrowth, theme, 0.72F * wake);
            } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.OCEAN_STAR) {
                float flowGrowth = smooth((elapsed - 18 - sourceIndex * 4) / 68);
                renderOceanCurrent(pose, light, dx, dz, flowGrowth, theme, 0.7F * wake);
            } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.VOID_STAR) {
                float riftGrowth = smooth((elapsed - 18 - sourceIndex * 4) / 68);
                renderVoidRift(pose, light, dx, dz, riftGrowth, theme, 0.8F * wake);
            } else {
                line(pose, light, dx, dz, dx * (1 - trace), dz * (1 - trace),
                        0.02F, theme.secondary(), 0.3F * wake);
            }
            pose.pushPose();
            pose.translate(dx, source.getY() - center.getY() + 1.4D, dz);
            if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.VOID_STAR) {
                for (int arc = 0; arc < 3; arc++) {
                    ring(pose, light, 0.38F, 0.022F, -spin * 3 + arc * TAU / 3,
                            0.21F, theme.accent(), 0.65F * wake);
                }
            } else {
                ring(pose, light, 0.38F, 0.022F, -spin * 3, 1, theme.accent(), 0.65F * wake);
            }
            if (lifeStar) {
                for (int leaf = 0; leaf < 4; leaf++) {
                    float angle = leaf * TAU / 4 + Mth.PI / 4;
                    renderLifeLeaf(pose, light, Mth.cos(angle) * 0.04F, Mth.sin(angle) * 0.04F,
                            angle, 0.22F, 0.075F, 1, theme.secondary(), theme.accent(), 0.65F * wake);
                }
            } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.OCEAN_STAR) {
                renderOceanWave(pose, light, 0, 0, -spin, 0.27F, 1, theme, 0.85F * wake);
            } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.VOID_STAR) {
                line(pose, light, -0.12F, -0.22F, 0.045F, -0.06F,
                        0.025F, theme.secondary(), 0.8F * wake);
                line(pose, light, 0.045F, -0.06F, -0.045F, 0.06F,
                        0.025F, theme.accent(), 0.8F * wake);
                line(pose, light, -0.045F, 0.06F, 0.12F, 0.22F,
                        0.025F, theme.secondary(), 0.8F * wake);
            } else {
                star(pose, light, 0, 0, 0.18F, theme.secondary(), 0.65F * wake);
            }
            pose.popPose();
        }
        pose.popPose();

        // 星尘光环独立控制终幕，避免静默后再次绘制通用诞生环。
        float height = HOVER_HEIGHT + 1.65F * charge * (1 - settle);
        float orbitAlpha = fade * smooth((elapsed - 35) / 65);
        float orbitRadius = (1.25F + 0.35F * charge) * (1 - hush * 0.84F);
        if (theme == HALO_THEME) {
            renderStarfall(pose, light, height, elapsed, swap);
            float opacity = smooth((elapsed - swap - 16) / 20) * (1 - smooth((elapsed - swap - 84) / 24));
            if (opacity > 0.02F && pedestal.isRitualSwapped()) {
                var font = Minecraft.getInstance().font;
                var text = net.minecraft.network.chat.Component.translatable("endbound_ember.ritual.stardust_farewell");
                pose.pushPose();
                pose.translate(0.5D, height + 1.05D, 0.5D);
                pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
                pose.scale(-0.018F, -0.018F, 0.018F);
                font.drawInBatch(text, -font.width(text) / 2F, 0, PALE_GOLD | ((int) (255 * opacity) << 24),
                        false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL,
                        0, LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
            return;
        }
        if (lifeStar) {
            renderLifeCrown(pose, light, height, elapsed, fade, theme);
        } else {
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
        }
        if (elapsed >= swap && (!lifeStar || pedestal.isRitualSwapped())) {
            renderProductBirth(elapsed - swap, duration - swap, theme, pose, light);
        }
    }

    private static void renderLifeHaloRitual(DisplayPedestalBlockEntity pedestal, float elapsed,
            PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer light = buffers.getBuffer(RITUAL_LIGHT);
        float swap = pedestal.getRitualType().swapTick();
        float appear = smooth(elapsed / 65);
        float quiet = 1 - smooth((elapsed - 440) / 60);
        float growth = smooth((elapsed - 40) / 240);
        float alive = appear * quiet;
        pose.pushPose();
        pose.translate(0.5D, 0.065D, 0.5D);
        // 独立双层法阵取代材料台与核心之间的连线，中心展示区域保持留白。
        float trace = smooth(elapsed / 100);
        float rotation = elapsed * 0.0015F;
        ring(pose, light, 5.35F, 0.035F, rotation, trace, LIFE_THEME.secondary(), 0.65F * alive);
        ring(pose, light, 4.95F, 0.025F, -rotation, trace, LIFE_THEME.primary(), 0.75F * alive);
        ring(pose, light, 1.05F, 0.025F, 0, trace, LIFE_THEME.secondary(), 0.4F * alive);
        float starAlpha = appear * (1 - smooth((elapsed - swap) / (pedestal.getRitualDuration() - swap)));
        // 每次跨三个顶点闭合为正八芒星，固定朝向，不恢复材料台到核心的辐射连线。
        for (int edge = 0; edge < 8; edge++) {
            int from = edge * 3 % 8;
            int to = (from + 3) % 8;
            float fromAngle = from * TAU / 8 - Mth.PI / 2;
            float toAngle = to * TAU / 8 - Mth.PI / 2;
            float x = Mth.cos(fromAngle) * 4.7F;
            float z = Mth.sin(fromAngle) * 4.7F;
            float draw = smooth((elapsed - 30 - edge * 12) / 45);
            float endX = Mth.lerp(draw, x, Mth.cos(toAngle) * 4.7F);
            float endZ = Mth.lerp(draw, z, Mth.sin(toAngle) * 4.7F);
            line(pose, light, x, z, endX, endZ, 0.075F, LIFE_THEME.primary(), 0.35F * starAlpha);
            line(pose, light, x, z, endX, endZ, 0.026F, LIFE_THEME.secondary(), 0.8F * starAlpha);
        }
        for (int mark = 0; mark < 48; mark++) {
            float angle = mark * TAU / 48 + rotation;
            float wake = smooth((trace - mark / 48.0F) * 12);
            float inner = mark % 4 == 0 ? 5.02F : 5.17F;
            line(pose, light, Mth.cos(angle) * inner, Mth.sin(angle) * inner,
                    Mth.cos(angle) * 5.29F, Mth.sin(angle) * 5.29F, 0.022F,
                    LIFE_THEME.secondary(), 0.55F * alive * wake);
        }
        for (int petal = 0; petal < 8; petal++) {
            float angle = petal * TAU / 8 + rotation;
            renderLifeLeaf(pose, light, Mth.cos(angle) * 1.2F, Mth.sin(angle) * 1.2F,
                    angle, 0.65F, 0.24F, trace, LIFE_THEME.primary(), LIFE_THEME.secondary(), 0.5F * alive);
        }
        // 藤叶停在祭坛外缘，立体部分向外舒展，中央与材料展示区始终留空。
        for (int vine = 0; vine < 8; vine++) {
            float angle = vine * TAU / 8 + Mth.PI / 8;
            float wake = smooth((elapsed - 65 - vine * 10) / 165);
            float radius = 4.65F;
            pose.pushPose();
            pose.translate(Mth.cos(angle) * radius, 0, Mth.sin(angle) * radius);
            pose.mulPose(Axis.YP.rotation(-angle));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            float length = (1.1F + 0.24F * Mth.sin(vine * 1.7F)) * wake;
            float previousX = 0, previousZ = 0;
            for (int segment = 1; segment <= 16; segment++) {
                float t = segment / 16.0F;
                float x = 0.16F * Mth.sin(t * Mth.PI * 1.5F + elapsed * 0.012F) * t;
                float z = -length * t;
                line(pose, light, previousX, previousZ, x, z, 0.026F,
                        LIFE_THEME.primary(), 0.6F * alive);
                previousX = x;
                previousZ = z;
            }
            for (int leaf = 0; leaf < 4; leaf++) {
                float t = 0.22F + leaf * 0.19F;
                float leafGrowth = smooth((wake - t * 0.65F) / 0.35F);
                float x = 0.16F * Mth.sin(t * Mth.PI * 1.5F + elapsed * 0.012F) * t;
                renderLifeLeaf(pose, light, x, -length * t,
                        -Mth.PI / 2 + ((leaf & 1) == 0 ? 0.95F : -0.95F),
                        0.42F, 0.18F, leafGrowth, LIFE_THEME.secondary(), 0xE5FFD5, 0.65F * alive);
            }
            pose.popPose();
        }
        // 缓慢的生命涟漪与服务端每两秒一次的生长、治疗脉冲同相。
        if (elapsed >= 80 && elapsed < 480) {
            float pulse = ((elapsed - 80) % 40) / 40;
            float radius = 0.65F + 8.35F * pulse;
            ring(pose, light, radius, 0.045F, 0, 1, LIFE_THEME.secondary(),
                    0.3F * Mth.sin(pulse * Mth.PI) * alive);
        }
        for (int leaf = 0; leaf < 16; leaf++) {
            float angle = leaf * TAU / 16 + 0.08F * Mth.sin(elapsed * 0.008F);
            float radius = 4.2F + 0.14F * Mth.sin(leaf * 2.4F);
            renderLifeLeaf(pose, light, Mth.cos(angle) * radius, Mth.sin(angle) * radius,
                    angle + Mth.PI / 2, 0.5F, 0.2F, growth,
                    LIFE_THEME.primary(), LIFE_THEME.secondary(), 0.6F * alive);
        }
        pose.popPose();

        float settle = smooth((elapsed - swap) / (pedestal.getRitualDuration() - swap));
        float height = HOVER_HEIGHT + 1.65F * smooth(elapsed / (swap - 20)) * (1 - settle);
        float bloom = pedestal.isRitualSwapped() ? smooth((elapsed - swap) / 24) * (1 - settle) : 0;
        float crown = smooth((elapsed - 160) / 140) * alive + bloom;
        pose.pushPose();
        pose.translate(0.5D, height + 0.38D, 0.5D);
        // 开放的叶冠只画轮廓，不绘制包裹物品的实心花苞或光柱。
        for (int leaf = 0; leaf < 12; leaf++) {
            float angle = leaf * TAU / 12 + elapsed * 0.0025F;
            float radius = 0.82F + 0.12F * Mth.sin(elapsed * 0.035F);
            renderLifeLeaf(pose, light, Mth.cos(angle) * radius, Mth.sin(angle) * radius,
                    angle + 0.55F, 0.45F + 0.14F * bloom, 0.18F,
                    growth, LIFE_THEME.secondary(), 0xF1FFDA, 0.7F * crown);
        }
        ring(pose, light, 0.8F, 0.022F, elapsed * 0.003F, 1, LIFE_THEME.primary(), 0.3F * crown);
        pose.popPose();

        if (elapsed >= swap && pedestal.isRitualSwapped()) {
            float rebirth = (elapsed - swap) / (pedestal.getRitualDuration() - swap);
            for (int wave = 0; wave < 2; wave++) {
                float t = Mth.clamp((rebirth - wave * 0.16F) / (1 - wave * 0.16F), 0, 1);
                float radius = 0.75F + 8.25F * smooth(t);
                float alpha = Mth.sin(t * Mth.PI) * (1 - t);
                pose.pushPose();
                pose.translate(0.5D, 0.12D + wave * 0.25D, 0.5D);
                ring(pose, light, radius, 0.12F, 0, 1, LIFE_THEME.primary(), 0.12F * alpha);
                ring(pose, light, radius, 0.032F, 0, 1, LIFE_THEME.secondary(), 0.75F * alpha);
                for (int leaf = 0; leaf < 12; leaf++) {
                    float angle = leaf * TAU / 12 + wave * 0.2F;
                    renderLifeLeaf(pose, light, Mth.cos(angle) * radius, Mth.sin(angle) * radius,
                            angle, 0.32F, 0.13F, 1, LIFE_THEME.secondary(), 0xF1FFDA, alpha);
                }
                pose.popPose();
            }
        }
        float runeAlpha = 0.65F * Mth.clamp(alive * growth + bloom, 0, 1);
        if (runeAlpha > 0.02F) {
            var font = Minecraft.getInstance().font;
            int color = LIFE_THEME.secondary() | ((int) (255 * runeAlpha) << 24);
            for (int rune = 0; rune < 16; rune++) {
                float angle = rune * TAU / 16 - elapsed * 0.002F;
                float y = 0.55F + 0.16F * Mth.sin(elapsed * 0.035F + rune * 1.7F);
                pose.pushPose();
                pose.translate(0.5D + Mth.cos(angle) * 5.7F, y, 0.5D + Mth.sin(angle) * 5.7F);
                pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
                pose.scale(-0.024F, -0.024F, 0.024F);
                font.drawInBatch(LIFE_RUNES, -font.width(LIFE_RUNES) / 2F, -font.lineHeight / 2F,
                        color, false, pose.last().pose(), buffers,
                        net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
        }
    }

    private static void renderStarRibbon(PoseStack pose, VertexConsumer light, float dx, float dz,
            float sourceY, float coreY, float tick, int index, float alpha) {
        float growth = smooth((tick - 140 - index * 8) / 95);
        float bend = 0.32F + 0.13F * Mth.sin(tick * 0.032F + index);
        float x = dx, y = sourceY, z = dz;
        for (int i = 1; i <= 20 && growth > 0; i++) {
            float t = growth * i / 20;
            float arc = 4 * t * (1 - t);
            float nx = dx * (1 - t) - dz * bend * arc;
            float nz = dz * (1 - t) + dx * bend * arc;
            float ny = Mth.lerp(t, sourceY, coreY) + 1.3F * arc;
            float pulse = 0.5F + 0.5F * Mth.cos(t * TAU - tick * 0.11F);
            streak(pose, light, x, y, z, nx, ny, nz, 0.065F, LILAC, alpha * 0.19F);
            streak(pose, light, x, y, z, nx, ny, nz, 0.016F, STARLIGHT, alpha * (0.25F + pulse * 0.7F));
            x = nx;
            y = ny;
            z = nz;
        }
    }

    // 将线段所在的竖直平面旋转到绘图平面，沿用双面发光四边形。
    private static void streak(PoseStack pose, VertexConsumer light, float x, float y, float z,
            float ex, float ey, float ez, float width, int color, float alpha) {
        if (alpha < 0.004F) return;
        float dx = ex - x, dz = ez - z;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(-dz, dx)));
        pose.mulPose(Axis.XP.rotation(-Mth.HALF_PI));
        line(pose, light, 0, 0, Mth.sqrt(dx * dx + dz * dz), ey - y, width, color, alpha);
        pose.popPose();
    }

    private static void faceCamera(PoseStack pose) {
        pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        pose.mulPose(Axis.XP.rotation(-Mth.HALF_PI));
    }

    private static void renderStarfall(PoseStack pose, VertexConsumer light, float height, float tick, float swap) {
        pose.pushPose();
        pose.translate(0.5D, height, 0.5D);
        if (tick < swap - 20) renderFirmament(pose, light, tick, height);
        if (tick > 140 && tick < swap - 40) {
            for (int layer = 0; layer < 3; layer++) {
                float alpha = smooth((tick - 140 - layer * 32) / 78);
                pose.pushPose();
                pose.mulPose(Axis.YP.rotation(layer * TAU / 3 + Math.min(tick, 520) * 0.006F));
                pose.mulPose(Axis.XP.rotation(0.55F + layer * 0.36F));
                for (int j = 0; j < 24; j++) {
                    float fall = smooth((tick - 520 - layer * 30 - (j * 7 % 24)) / 34);
                    float r = (1.25F + layer * 0.32F) * (1 - fall);
                    float a = j * TAU / 24 + tick * (layer == 1 ? -0.022F : 0.017F) + fall * 0.9F;
                    float opacity = alpha * (1 - fall);
                    float arc = (1 - fall) / 24;
                    ring(pose, light, r, 0.13F, a, arc, LILAC, opacity * 0.12F);
                    ring(pose, light, r, 0.026F, a, arc, layer == 1 ? PALE_GOLD : STARLIGHT, opacity);
                    if (j % 6 == 0) fourPointStar(pose, light, Mth.cos(a) * r, Mth.sin(a) * r, 0.14F, PALE_GOLD, opacity);
                }
                pose.popPose();
            }
        }
        float age = tick - swap;
        if (age >= 0) {
            float wave = smooth(age / 35);
            ring(pose, light, wave * 6, 0.09F, 0, 1, STARLIGHT, 0.65F * (1 - wave));
            for (int i = 0; i < 56; i++) {
                float t = Mth.clamp((age - i % 16) / 64, 0, 1);
                float a = i * 2.4F + t * 0.85F;
                float r = (1.3F + i % 8 * 0.43F) * smooth(t * 2);
                pose.pushPose();
                pose.translate(Mth.cos(a) * r, 2.6F * Mth.sin(t * Mth.PI) - t, Mth.sin(a) * r);
                faceCamera(pose);
                fourPointStar(pose, light, 0, 0, 0.035F + 0.025F * Mth.sin(a * 3), PALE_GOLD, Mth.sin(t * Mth.PI));
                pose.popPose();
            }
        }
        if (tick > swap - 65 && age < 34) {
            faceCamera(pose);
            float alpha = smooth((tick - (swap - 65)) / 35) * (1 - smooth(age / 34));
            float size = 0.34F - 0.305F * smooth((tick - (swap - 10)) / 8) + 0.88F * smooth(age / 6);
            float span = size + 3.2F * smooth(age / 8);
            for (int i = 1; i <= 5; i++) {
                line(pose, light, -span, 0, span, 0, size * i * 0.17F, PALE_GOLD, alpha * 0.12F / i);
                fourPointStar(pose, light, 0, 0, size * (1 + i * 0.17F), PALE_GOLD, alpha * 0.18F);
            }
            line(pose, light, -span, 0, span, 0, 0.028F, 0xFFFFFF, alpha);
            fourPointStar(pose, light, 0, 0, size, PALE_GOLD, alpha);
        }
        pose.popPose();
    }

    private static void renderFirmament(PoseStack pose, VertexConsumer light, float tick, float height) {
        // 用固定序列分布星座，旁观者中途进入时也能看到同一颗星坠落。
        float spin = Math.min(tick, 520) * 0.003F;
        float links = smooth((tick - 90) / 110) * (1 - smooth((tick - 520) / 48));
        float haze = smooth((tick - 150) / 105) * (1 - smooth((tick - 520) / 70));
        if (haze > 0) {
            pose.pushPose();
            pose.translate(0, 1.1F, 0);
            pose.mulPose(Axis.YP.rotation(spin));
            pose.mulPose(Axis.XP.rotation(0.38F));
            for (int i = 0; i < 12; i++) {
                float angle = i * 2.4F + spin * (i % 3 + 1);
                ring(pose, light, 4.2F + 0.28F * Mth.sin(angle), 0.95F, angle, 0.32F, LILAC, 0.018F * haze);
                ring(pose, light, 4.1F + 0.25F * Mth.cos(angle), 0.48F, angle, 0.24F, STARLIGHT, 0.016F * haze);
            }
            pose.popPose();
        }
        for (int i = 0; i < 4; i++) {
            float t = (tick - 180 - i * 85) / 44;
            if (t <= 0 || t >= 1) continue;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(i * 2.4F));
            for (int j = 0; j < 9; j++) {
                float x = 8 * t - 4 - j * 0.17F;
                streak(pose, light, x, 2.7F - x * 0.32F, 2, x + 0.18F, 2.64F - x * 0.32F, 2,
                        0.035F, STARLIGHT, (1 - j / 9F) * Mth.sin(t * Mth.PI));
            }
            pose.popPose();
        }
        float px = 0, py = 0, pz = 0;
        for (int i = 0; i < 216; i++) {
            float appear = smooth((tick - i % 90) / 46);
            float fall = smooth((tick - 520 - i * 37 % 84) / 40);
            if (appear == 0 || fall >= 1) continue;
            float rise = smooth((tick - 78 - i % 90) / 100);
            float latitude = (i * 97 % 216) / 216F;
            float a = (i % 5 == 0 ? i / 25 * 1.57F + i % 25 * 0.057F : i * 2.39996F)
                    + spin + fall * 0.42F;
            float r = Mth.lerp(rise, 2 + i % 17 * 0.12F, 5.4F * Mth.sqrt(1 - latitude * latitude));
            float y = Mth.lerp(rise, 0.12F + (tick - i % 90) * 0.012F - height, latitude * 4.65F - 0.35F);
            float x = Mth.cos(a) * r, z = Mth.sin(a) * r;
            float tail = Math.min(1, 1 - fall + 0.24F * Mth.sin(fall * Mth.PI));
            if (fall > 0) streak(pose, light, x * tail, y * tail, z * tail,
                    x * (1 - fall), y * (1 - fall), z * (1 - fall), 0.018F, STARLIGHT, 0.65F * (1 - fall));
            x *= 1 - fall;
            y *= 1 - fall;
            z *= 1 - fall;
            if (i % 5 == 0 && i < 100) {
                if (i % 25 != 0) streak(pose, light, px, py, pz, x, y, z, 0.012F, LILAC, links * 0.4F * appear);
                px = x;
                py = y;
                pz = z;
            }
            pose.pushPose();
            pose.translate(x, y, z);
            faceCamera(pose);
            float twinkle = 0.72F + 0.27F * Mth.sin(tick * 0.08F + i);
            float size = 0.032F + i % 7 * 0.009F;
            fourPointStar(pose, light, 0, 0, size, i % 5 == 0 ? PALE_GOLD : STARLIGHT, appear * twinkle * (1 - fall));
            pose.popPose();
        }
    }

    /** 虚空法阵由悬离的碎片、向内侵蚀的裂隙与不断坠入中心的断环构成。 */
    private static void renderVoidGround(PoseStack pose, VertexConsumer light, float radius, float elapsed,
            float swap, float alpha, RitualTheme theme) {
        if (alpha <= 0.001F) return;
        float size = Math.min(radius, 3.15F);
        float open = smooth((elapsed - 16) / 75);
        float closing = smooth((elapsed - swap + 44) / 44);
        float spread = 1 - 0.78F * closing;
        float spin = -elapsed * 0.004F;

        // 错位的尖角碎片留出明确断口，不组成完整的星盘外框。
        for (int shard = 0; shard < 12; shard++) {
            float angle = shard * TAU / 12 + spin * 0.5F;
            float offset = (shard & 1) == 0 ? 0.02F : -0.02F;
            float outer = size * (0.94F + offset) * spread;
            float inner = size * (0.83F - offset) * spread;
            float leftX = Mth.cos(angle - 0.1F) * outer;
            float leftZ = Mth.sin(angle - 0.1F) * outer;
            float rightX = Mth.cos(angle + 0.1F) * outer;
            float rightZ = Mth.sin(angle + 0.1F) * outer;
            float tipX = Mth.cos(angle + 0.04F) * inner;
            float tipZ = Mth.sin(angle + 0.04F) * inner;
            float wake = smooth((elapsed - 10 - shard * 3) / 42) * alpha;
            line(pose, light, leftX, leftZ, rightX, rightZ, 0.04F, theme.primary(), 0.9F * wake);
            line(pose, light, leftX, leftZ, tipX, tipZ, 0.025F, theme.secondary(), 0.75F * wake);
            line(pose, light, tipX, tipZ, rightX, rightZ, 0.016F, theme.accent(), 0.55F * wake);
        }

        // 裂隙与材料连线错开半个方位，从破碎外框逐节侵入中央。
        for (int i = 0; i < 8; i++) {
            float angle = i * TAU / 8 + Mth.PI / 8 + spin * 0.25F;
            float r = size * 0.78F * spread;
            float growth = smooth((elapsed - 35 - i * 4) / 80);
            renderVoidRift(pose, light, Mth.cos(angle) * r, Mth.sin(angle) * r,
                    growth, theme, 0.72F * alpha);
        }

        // 断环只向内坠落，进入空心裂口时隐去，与海洋向外扩散的水波相反。
        for (int band = 0; band < 3; band++) {
            float fall = (elapsed / 95 + band / 3.0F) % 1;
            float r = size * (0.17F + 0.5F * (1 - fall)) * spread;
            float fallAlpha = Mth.sin(fall * Mth.PI) * open * alpha;
            for (int arc = 0; arc < 3; arc++) {
                float angle = arc * TAU / 3 + band * 0.37F + spin;
                ring(pose, light, r, 0.09F, angle, 0.16F, theme.primary(), 0.22F * fallAlpha);
                ring(pose, light, r, 0.023F, angle, 0.16F, theme.secondary(), 0.72F * fallAlpha);
            }
        }
    }

    /** 用折断的双层裂痕连接材料与核心，描画末端只沿当前线段推进。 */
    private static void renderVoidRift(PoseStack pose, VertexConsumer light, float dx, float dz,
            float growth, RitualTheme theme, float alpha) {
        float distance = Mth.sqrt(dx * dx + dz * dz);
        if (distance <= 0.001F || growth <= 0.001F || alpha <= 0.001F) return;
        float previousX = dx, previousZ = dz;
        for (int i = 1; i <= 8; i++) {
            float segment = Mth.clamp(growth * 8 - (i - 1), 0, 1);
            if (segment <= 0) break;
            float t = i / 8.0F;
            float r = distance * (1 - 0.86F * t);
            float offset = ((i & 1) == 0 ? 1 : -1) * distance * 0.055F * Mth.sin(t * Mth.PI);
            float targetX = dx / distance * r - dz / distance * offset;
            float targetZ = dz / distance * r + dx / distance * offset;
            float x = Mth.lerp(segment, previousX, targetX);
            float z = Mth.lerp(segment, previousZ, targetZ);
            line(pose, light, previousX, previousZ, x, z, 0.08F, theme.primary(), 0.35F * alpha);
            line(pose, light, previousX, previousZ, x, z, 0.023F, theme.secondary(), alpha);
            if (segment < 1) break;
            previousX = targetX;
            previousZ = targetZ;
        }
    }

    /** 海洋法阵以八道卷浪围合潮汐，三股螺旋海流向中央汇聚。 */
    private static void renderOceanGround(PoseStack pose, VertexConsumer light, float radius, float elapsed,
            float swap, float alpha, RitualTheme theme) {
        if (alpha <= 0.001F) return;
        float size = Math.min(radius, 3.15F);
        float open = smooth((elapsed - 16) / 75);
        float closing = smooth((elapsed - swap + 36) / 36);
        float spread = 1 - 0.65F * closing;

        // 水波由中心向外扩散，波头、波尾均淡出，循环时不会突然跳回中心。
        for (int i = 0; i < 3; i++) {
            float wave = (elapsed / 105 + i / 3.0F) % 1;
            float r = size * (0.2F + 0.68F * wave) * spread;
            float waveAlpha = Mth.sin(wave * Mth.PI) * open * alpha;
            ring(pose, light, r, 0.09F, 0, 1, theme.primary(), 0.12F * waveAlpha);
            ring(pose, light, r, 0.025F, 0, 1, theme.secondary(), 0.62F * waveAlpha);
        }

        for (int i = 0; i < 8; i++) {
            float angle = i * TAU / 8;
            float r = size * 0.76F * spread;
            float growth = smooth((elapsed - 20 - i * 5) / 65);
            renderOceanWave(pose, light, Mth.cos(angle) * r, Mth.sin(angle) * r,
                    angle + Mth.PI / 2, size * 0.18F * spread, growth,
                    theme, 0.82F * alpha);
        }

        for (int arm = 0; arm < 3; arm++) {
            float extent = smooth((elapsed - 45 - arm * 10) / 80);
            float previousX = 0, previousZ = 0;
            for (int i = 0; i <= 40; i++) {
                float t = Math.min(i / 40.0F, extent);
                float angle = arm * TAU / 3 - elapsed * 0.008F + t * TAU * 0.7F;
                float r = size * (0.64F - 0.48F * t) * spread;
                float x = Mth.cos(angle) * r, z = Mth.sin(angle) * r;
                if (i > 0) {
                    line(pose, light, previousX, previousZ, x, z, 0.032F,
                            theme.secondary(), 0.6F * alpha);
                }
                previousX = x;
                previousZ = z;
                if (t >= extent) break;
            }
        }
    }

    /** 一道向内翻卷的浪峰，亮色浪尖沿曲线生长。 */
    private static void renderOceanWave(PoseStack pose, VertexConsumer light, float originX, float originZ,
            float angle, float size, float growth, RitualTheme theme, float alpha) {
        if (growth <= 0.001F || alpha <= 0.001F) return;
        float dx = Mth.cos(angle), dz = Mth.sin(angle);
        float previousX = 0, previousZ = 0;
        for (int i = 0; i <= 28; i++) {
            float t = Math.min(i / 28.0F, growth);
            float curl = -Mth.PI / 2 + t * TAU * 1.15F;
            float r = size * (1 - 0.83F * t);
            float u = Mth.cos(curl) * r, v = Mth.sin(curl) * r;
            float x = originX + dx * u - dz * v;
            float z = originZ + dz * u + dx * v;
            if (i > 0) {
                line(pose, light, previousX, previousZ, x, z, 0.065F,
                        theme.primary(), 0.28F * alpha);
                line(pose, light, previousX, previousZ, x, z, 0.025F,
                        t > 0.55F ? theme.accent() : theme.secondary(), alpha);
            }
            previousX = x;
            previousZ = z;
            if (t >= growth) break;
        }
    }

    /** 材料与核心之间的双股弯曲水流，替代笔直的星盘刻线。 */
    private static void renderOceanCurrent(PoseStack pose, VertexConsumer light, float dx, float dz,
            float growth, RitualTheme theme, float alpha) {
        float distance = Mth.sqrt(dx * dx + dz * dz);
        if (distance <= 0.001F || growth <= 0.001F || alpha <= 0.001F) return;
        float angle = (float) Mth.atan2(dz, dx);
        for (int strand = 0; strand < 2; strand++) {
            float previousX = dx, previousZ = dz;
            for (int i = 1; i <= 28; i++) {
                float t = Math.min(i / 28.0F, growth);
                float bend = Mth.sin(t * Mth.PI);
                float a = angle + 0.55F * bend;
                float r = Mth.lerp(t, distance, 0.5F) + strand * 0.09F * bend;
                float x = Mth.cos(a) * r, z = Mth.sin(a) * r;
                line(pose, light, previousX, previousZ, x, z, strand == 0 ? 0.03F : 0.014F,
                        strand == 0 ? theme.primary() : theme.accent(), alpha);
                previousX = x;
                previousZ = z;
                if (t >= growth) break;
            }
        }
    }

    /** 光环与生命之星共用的终幕星图：正八芒星与三层断弧展开后，一起向核心闭合。 */
    private static void renderHaloGround(PoseStack pose, VertexConsumer light, float radius, float elapsed,
            float swap, float spin, float alpha, RitualTheme theme) {
        float size = Math.min(radius, 3.15F);
        float closing = smooth((elapsed - (swap - 200)) / 160);
        float spread = 1 - 0.82F * closing;
        float curtain = 1 - smooth((elapsed - (swap - 40)) / 20);
        float sceneAlpha = alpha * curtain;
        if (sceneAlpha <= 0.001F) return;
        float starRadius = size * 0.82F * spread;

        // 非光环主题的八枚主星等半径分布，固定指向四边与四角的展示台。
        if (theme != HALO_THEME) {
            for (int i = 0; i < 8; i++) {
                float angle = i * TAU / 8 - Mth.PI / 2;
                float x = Mth.cos(angle) * starRadius;
                float z = Mth.sin(angle) * starRadius;
                float wake = smooth((elapsed - i * 18) / 28);
                float starSize = 0.16F * (1 - 0.45F * closing);
                star(pose, light, x, z, starSize, theme.accent(), 0.9F * sceneAlpha * wake);
                float diagonal = starSize * 0.58F;
                line(pose, light, x - diagonal, z - diagonal, x + diagonal, z + diagonal,
                        0.016F, theme.secondary(), 0.65F * sceneAlpha * wake);
                line(pose, light, x - diagonal, z + diagonal, x + diagonal, z - diagonal,
                        0.016F, theme.secondary(), 0.65F * sceneAlpha * wake);
            }
        }

        // 每次跨过三个顶点，沿 0→3→6→1→4→7→2→5→0 闭合为正八芒星。
        for (int i = 0; i < 8; i++) {
            int from = i * 3 % 8;
            int to = (from + 3) % 8;
            float fromAngle = from * TAU / 8 - Mth.PI / 2;
            float toAngle = to * TAU / 8 - Mth.PI / 2;
            float fromX = Mth.cos(fromAngle) * starRadius;
            float fromZ = Mth.sin(fromAngle) * starRadius;
            float toX = Mth.cos(toAngle) * starRadius;
            float toZ = Mth.sin(toAngle) * starRadius;
            float trace = theme == HALO_THEME ? smooth((elapsed - 10 - i * 14) / 28)
                    : smooth((elapsed - 80 - i * 14) / 48);
            line(pose, light, fromX, fromZ,
                    fromX + (toX - fromX) * trace,
                    fromZ + (toZ - fromZ) * trace,
                    0.026F, theme.primary(), 0.64F * sceneAlpha);
        }

        // 断弧逐层展开并保持缓慢错位旋转；它们不是三个完整同心圆，而是一件正在合拢的星冠。
        for (int layer = 0; layer < 3; layer++) {
            float reveal = smooth((elapsed - 160 - layer * 30) / 180);
            int arcs = 8 - layer * 2;
            float arcFraction = (0.065F + layer * 0.045F) * reveal;
            float r = size * (0.96F - layer * 0.23F) * spread;
            float direction = (layer & 1) == 0 ? 1 : -1;
            int color = layer == 0 ? theme.primary() : layer == 1 ? theme.secondary() : theme.accent();
            for (int arc = 0; arc < arcs; arc++) {
                float midpoint = arc * TAU / arcs + layer * 0.19F + spin * 0.35F * direction;
                ring(pose, light, r, 0.035F - layer * 0.005F,
                        midpoint - TAU * arcFraction * 0.5F, arcFraction,
                        color, (0.8F - layer * 0.08F) * sceneAlpha);
            }
        }
    }

    /** 两层错位叶片分别指向四边与四角，保留八方向叶冠，并跟随光环时序收束。 */
    private static void renderLifeCrown(PoseStack pose, VertexConsumer light, float height,
            float elapsed, float alpha, RitualTheme theme) {
        float growth = smooth((elapsed - 150) / 70.0F);
        float closing = smooth((elapsed - EndboundEmber.LIFE_STAR_RITUAL_CONVERGE_TICK)
                / (float) (EndboundEmber.LIFE_STAR_RITUAL_QUIET_TICK - 20
                        - EndboundEmber.LIFE_STAR_RITUAL_CONVERGE_TICK));
        float curtain = 1 - smooth((elapsed - EndboundEmber.LIFE_STAR_RITUAL_QUIET_TICK + 20) / 20.0F);
        float crownAlpha = alpha * growth * curtain;
        if (crownAlpha <= 0.001F) return;
        float spread = 1 - 0.72F * closing;
        float breath = 1.0F + 0.035F * Mth.sin(elapsed * 0.06F);
        pose.pushPose();
        pose.translate(0.5D, height + 0.24D, 0.5D);
        for (int layer = 0; layer < 2; layer++) {
            float layerHeight = layer * 0.12F * spread;
            float rotation = layer * Mth.PI / 4.0F;
            for (int leaf = 0; leaf < 4; leaf++) {
                float angle = rotation + leaf * TAU / 4.0F;
                float rootRadius = (0.16F + layer * 0.04F) * spread;
                pose.pushPose();
                pose.translate(0, layerHeight, 0);
                float rootX = Mth.cos(angle) * rootRadius;
                float rootZ = Mth.sin(angle) * rootRadius;
                renderLifeLeaf(pose, light, rootX, rootZ, angle,
                        0.42F * breath * spread, 0.14F * spread, 1.0F,
                        layer == 0 ? theme.secondary() : theme.primary(),
                        theme.accent(), crownAlpha * (layer == 0 ? 0.86F : 0.72F));
                pose.popPose();
            }
        }
        pose.popPose();
    }

    /** 沿叶片主脉绘制弯曲叶缘、叶脉，并以生长进度逐段展开。 */
    private static void renderLifeLeaf(PoseStack pose, VertexConsumer light, float originX, float originZ,
            float angle, float length, float width, float growth, int edgeColor, int veinColor, float alpha) {
        float extent = Mth.clamp(growth, 0, 1);
        if (extent <= 0.001F) return;
        int segments = Math.max(1, Mth.ceil(10 * extent));
        float previousLeftX = originX, previousLeftZ = originZ;
        float previousRightX = originX, previousRightZ = originZ;
        float previousMidX = originX, previousMidZ = originZ;
        float dx = Mth.cos(angle), dz = Mth.sin(angle);
        float nx = -dz, nz = dx;
        for (int i = 1; i <= segments; i++) {
            float t = extent * i / segments;
            float bend = length * 0.06F * Mth.sin(t * Mth.PI);
            float centerX = originX + dx * length * t + nx * bend;
            float centerZ = originZ + dz * length * t + nz * bend;
            float halfWidth = width * 0.5F * Mth.sin(t * Mth.PI);
            float leftX = centerX + nx * halfWidth;
            float leftZ = centerZ + nz * halfWidth;
            float rightX = centerX - nx * halfWidth;
            float rightZ = centerZ - nz * halfWidth;
            line(pose, light, previousLeftX, previousLeftZ, leftX, leftZ,
                    0.018F, edgeColor, alpha);
            line(pose, light, previousRightX, previousRightZ, rightX, rightZ,
                    0.018F, edgeColor, alpha);
            line(pose, light, previousMidX, previousMidZ, centerX, centerZ,
                    0.012F, veinColor, 0.88F * alpha);
            previousLeftX = leftX;
            previousLeftZ = leftZ;
            previousRightX = rightX;
            previousRightZ = rightZ;
            previousMidX = centerX;
            previousMidZ = centerZ;
        }
        for (int i = 0; i < 3; i++) {
            float t = 0.34F + i * 0.24F;
            if (extent < t) continue;
            float bend = length * 0.06F * Mth.sin(t * Mth.PI);
            float centerX = originX + dx * length * t + nx * bend;
            float centerZ = originZ + dz * length * t + nz * bend;
            float halfWidth = width * 0.5F * Mth.sin(t * Mth.PI);
            line(pose, light, centerX - nx * halfWidth, centerZ - nz * halfWidth,
                    centerX + nx * halfWidth, centerZ + nz * halfWidth,
                    0.012F, veinColor, 0.72F * alpha);
        }
    }

    /** 从材料台向生命芽延伸弯曲藤茎，并在途中萌发侧叶。 */
    private static void renderLifeStem(PoseStack pose, VertexConsumer light, float dx, float dz,
            float growth, RitualTheme theme, float alpha) {
        float distance = Mth.sqrt(dx * dx + dz * dz);
        if (distance < 0.001F || growth <= 0.001F) return;
        float endRadius = 0.52F;
        float fullAngle = (float) Mth.atan2(-dz, -dx);
        int segments = 16;
        float previousX = dx, previousZ = dz;
        for (int i = 1; i <= segments; i++) {
            float t = growth * i / segments;
            float radial = distance + (endRadius - distance) * t;
            float sway = 0.08F * Mth.sin(t * Mth.PI * 2);
            float x = dx / distance * radial - dz / distance * sway;
            float z = dz / distance * radial + dx / distance * sway;
            line(pose, light, previousX, previousZ, x, z, 0.032F, theme.primary(), alpha);
            previousX = x;
            previousZ = z;
        }
        if (growth > 0.35F) {
            for (int side = -1; side <= 1; side += 2) {
                float t = 0.48F;
                float radial = distance + (endRadius - distance) * t;
                float x = dx / distance * radial - dz / distance * (0.08F * Mth.sin(t * Mth.PI * 2));
                float z = dz / distance * radial + dx / distance * (0.08F * Mth.sin(t * Mth.PI * 2));
                renderLifeLeaf(pose, light, x, z, fullAngle + side * 0.85F,
                        0.34F, 0.14F, smooth((growth - 0.35F) / 0.5F),
                        theme.secondary(), theme.accent(), alpha);
            }
        }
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
            vertex(light, matrix, cosA * outer, sinA * outer, 0, 0, color, alpha);
            vertex(light, matrix, cosA * inner, sinA * inner, 0, 1, color, alpha);
            vertex(light, matrix, cosB * inner, sinB * inner, 1, 1, color, alpha);
            vertex(light, matrix, cosB * outer, sinB * outer, 1, 0, color, alpha);
            // NO_CULL 已保证双面可见，不再提交重合的反面，避免重复混合影响透明排序。
        }
    }

    private static void star(PoseStack pose, VertexConsumer light, float x, float z, float size,
            int color, float alpha) {
        line(pose, light, x - size, z, x + size, z, size * 0.18F, color, alpha);
        line(pose, light, x, z - size, x, z + size, size * 0.18F, color, alpha);
    }

    /** 四角星：四个尖端沿坐标轴伸展，斜向收腰形成内凹星边，而非两根直线交叉。 */
    private static void fourPointStar(PoseStack pose, VertexConsumer light, float x, float z, float size,
            int color, float alpha) {
        if (alpha <= 0.001F || size <= 0.001F) return;
        float waist = size * 0.2F;
        PoseStack.Pose matrix = pose.last();
        // 四个象限各由一个四边形拼合：中心 → 轴尖 → 斜向内腰 → 相邻轴尖。
        vertex(light, matrix, x, z, 0, 0, color, alpha);
        vertex(light, matrix, x, z + size, 0, 1, color, alpha);
        vertex(light, matrix, x + waist, z + waist, 1, 1, color, alpha);
        vertex(light, matrix, x + size, z, 1, 0, color, alpha);

        vertex(light, matrix, x, z, 0, 0, color, alpha);
        vertex(light, matrix, x - size, z, 0, 1, color, alpha);
        vertex(light, matrix, x - waist, z + waist, 1, 1, color, alpha);
        vertex(light, matrix, x, z + size, 1, 0, color, alpha);

        vertex(light, matrix, x, z, 0, 0, color, alpha);
        vertex(light, matrix, x, z - size, 0, 1, color, alpha);
        vertex(light, matrix, x - waist, z - waist, 1, 1, color, alpha);
        vertex(light, matrix, x - size, z, 1, 0, color, alpha);

        vertex(light, matrix, x, z, 0, 0, color, alpha);
        vertex(light, matrix, x + size, z, 0, 1, color, alpha);
        vertex(light, matrix, x + waist, z - waist, 1, 1, color, alpha);
        vertex(light, matrix, x, z - size, 1, 0, color, alpha);
    }

    /** 双面粒子四边形保留线宽，不依赖实体法线与材质编码。 */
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
        vertex(light, matrix, x0 + nx, z0 + nz, 0, 0, color, alpha);
        vertex(light, matrix, x1 + nx, z1 + nz, 1, 0, color, alpha);
        vertex(light, matrix, x1 - nx, z1 - nz, 1, 1, color, alpha);
        vertex(light, matrix, x0 - nx, z0 - nz, 0, 1, color, alpha);
    }

    private static void vertex(VertexConsumer light, PoseStack.Pose pose, float x, float z,
            float u, float v, int color, float alpha) {
        light.addVertex(pose, x, 0, z)
                .setColor((color >> 16) & 255, (color >> 8) & 255, color & 255,
                        (int) (Mth.clamp(alpha, 0, 1) * 255))
                .setUv(u, v)
                .setLight(LightTexture.FULL_BRIGHT);
    }

    @Override
    public AABB getRenderBoundingBox(DisplayPedestalBlockEntity pedestal) {
        // 按最大波纹范围扩展裁剪盒，避免转身时仍在视野边缘的仪式突然消失。
        if (pedestal.isRitualActive() && ritualTheme(pedestal.getRitualType()) != null) {
            int radius = pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.LIFE_HALO ? 10 : 8;
            return new AABB(pedestal.getBlockPos()).inflate(radius, 7, radius);
        }
        ItemStack stack = pedestal.getStoredItem();
        if (stack.is(EndboundEmber.STARDUST_WITCH_HALO.get()) || stack.is(EndboundEmber.LIFE_HALO.get())) {
            return new AABB(pedestal.getBlockPos()).inflate(4.0D);
        }
        return new AABB(pedestal.getBlockPos()).inflate(0.3D, 1.0D, 0.3D);
    }
}
