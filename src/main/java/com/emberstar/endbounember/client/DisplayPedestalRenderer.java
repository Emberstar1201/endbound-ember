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
    private static final float HALO_BEAM_HEIGHT = 128.0F;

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
    private static final RitualTheme NECRO_THEME = new RitualTheme(0x348C92, 0x91E8E4, 0xD4F9EC);

    private static RitualTheme ritualTheme(DisplayPedestalBlockEntity.RitualType type) {
        // 所有仪式共用代码生成的法阵材质，召唤只复用地面绘制，不套用产物动画。
        return switch (type) {
            case HALO -> HALO_THEME;
            case AMULET -> AMULET_THEME;
            case ANAHITA -> ANAHITA_THEME;
            case LIFE_STAR, ENHANCED_LIFE_STAR, LIFE_HALO -> LIFE_THEME;
            case OCEAN_STAR -> OCEAN_THEME;
            case VOID_STAR -> VOID_THEME;
            case HEROBRINE -> NECRO_THEME;
        };
    }

    // 透明光效使用粒子着色器和对应顶点格式，避免被光影解释为实体材质 G-buffer。
    static final RenderType RITUAL_LIGHT = RenderType.create(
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
        // 召唤的末影水晶保留原悬浮演出，仅把地面法阵登记给矢量绘制阶段。
        if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.HEROBRINE) theme = null;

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
        if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.HALO
                || pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.LIFE_HALO) {
            renderHaloAscension(pedestal, elapsed, theme, pose, buffers.getBuffer(RITUAL_LIGHT));
        }
        if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.HEROBRINE) {
            renderNecroGround(pose, buffers.getBuffer(RITUAL_LIGHT), elapsed, duration);
            return;
        }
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
        boolean amuletRite = pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.AMULET
                || pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.ANAHITA;
        boolean octagram = lifeStar || pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.HALO;
        float groundAlpha = fade * (1 - hush * 0.8F);
        if (theme == HALO_THEME) groundAlpha *= 1 - smooth((elapsed - swap + 100) / 70);
        float trace = smooth(elapsed / 50);
        if (octagram) {
            // 生命之星保留光环的正八芒星，方向叶片仍按材料台坐标独立映射。
            renderHaloGround(pose, light, radius, elapsed, swap, spin, groundAlpha, theme);
            if (theme == HALO_THEME) {
                renderHaloCompass(pose, light, elapsed, swap, spin, groundAlpha);
                renderHaloConstellations(pose, light, radius, elapsed, swap, spin, groundAlpha);
            }
        } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.OCEAN_STAR) {
            renderOceanGround(pose, light, radius, elapsed, swap, groundAlpha, theme);
        } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.VOID_STAR) {
            renderVoidGround(pose, light, radius, elapsed, swap, groundAlpha, theme);
        } else {
            // 只替换外围底纹；下方八芒星的连线、转速和显现方式保持原样。
            renderSealFrame(pose, light, radius, -spin * 0.2F, trace, theme, groundAlpha, false);
            ring(pose, light, radius * 0.32F, 0.018F, 0, trace, theme.accent(), 0.35F * groundAlpha);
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
                float sourceY = source.getY() - center.getY() + 1.35F;
                float coreY = HOVER_HEIGHT + 1.65F * charge - 0.055F;
                boolean outer = dx * dx + dz * dz >= 16.0F;
                // 中心开始凝聚（swap - 100）时，材料台的光束开始慢慢熄灭。
                float beamAlpha = 1 - smooth((elapsed - (swap - 100)) / 80);
                if (outer) {
                    // 外侧四方四份普通星尘先依次点亮并朝天射出光束，再沿四条引星桥汇入内圈对应的虚无星尘。
                    int order = ringSector(dx, dz, 4);
                    renderHaloPedestalBeam(pose, light, dx, dz, sourceY, elapsed,
                            10 + order * 8, order, true, beamAlpha);
                    float linkAlpha = groundAlpha * (1 - smooth((elapsed - 300 - order * 18) / 130));
                    renderOuterStarLink(pose, light, dx, dz, sourceY, elapsed, order, linkAlpha);
                    renderStarRibbon(pose, light, dx, dz, sourceY, coreY, elapsed, order, groundAlpha, true);
                } else {
                    // 内圈八份虚无星尘接住引星后依次点亮并射出光束，星流再沿各自的弧度汇入核心。
                    int order = ringSector(dx, dz, 8);
                    renderHaloPedestalBeam(pose, light, dx, dz, sourceY, elapsed,
                            118 + order * 6, order, false, beamAlpha);
                    renderStarRibbon(pose, light, dx, dz, sourceY, coreY, elapsed, order, groundAlpha, false);
                }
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
            // 两种护符只保留材料台向核心汇入的输送线，不再在材料台上绘制圆环套十字的标记。
            if (amuletRite) continue;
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
        } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.AMULET) {
            renderDawnRitual(pose, light, elapsed, swap, duration, height, theme);
        } else if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.ANAHITA) {
            renderAnahitaSonnet(pose, light, buffers, elapsed, swap, duration, height, theme);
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

    /** 晨曦护符仪式：暖金地平线、三层朝阳弧与扇形晨光，另有四张发光书页绕核心翻飞。 */
    private static void renderDawnRitual(PoseStack pose, VertexConsumer light,
            float elapsed, float swap, float duration, float height, RitualTheme theme) {
        float afterglow = Math.max(1F, duration - swap);
        float appear = smooth(elapsed / 55);
        float charge = smooth(elapsed / (swap - 20));
        // 晨日在材料替换前后收拢，余辉阶段只剩扩散的日光与书页淡出。
        float dawn = appear * (1 - smooth((elapsed - swap + 4) / Math.min(44F, afterglow)));
        float release = elapsed < swap ? 0
                : smooth((elapsed - swap + 2) / 12)
                        * (1 - smooth((elapsed - swap - 6) / Math.max(1F, afterglow - 6)));
        float horizonAlpha = 0.6F * dawn + 0.7F * release;
        pose.pushPose();
        pose.translate(0.5D, height - 0.32D, 0.5D);
        faceCamera(pose);
        if (horizonAlpha > 0.004F) {
            line(pose, light, -1.55F, 0F, 1.55F, 0F, 0.085F, theme.primary(), 0.12F * horizonAlpha);
            line(pose, light, -1.35F, 0F, 1.35F, 0F, 0.026F, theme.secondary(), 0.8F * horizonAlpha);
            float opening = smooth((elapsed - 12) / Math.max(1F, swap - 70));
            for (int layer = 0; layer < 3; layer++) {
                // 每层左右两段四分之一弧从地平线两端向天顶合拢，连成一轮初升的朝阳。
                float fraction = 0.25F * opening * (1F - layer * 0.16F);
                if (fraction <= 0.002F) continue;
                float radius = 0.74F + layer * 0.21F + release * 0.3F;
                float brightness = 1F - layer * 0.2F;
                float leftRotation = Mth.PI - TAU * fraction;
                ring(pose, light, radius, 0.05F, 0F, fraction, theme.primary(), 0.12F * dawn * brightness);
                ring(pose, light, radius, 0.05F, leftRotation, fraction,
                        theme.primary(), 0.12F * dawn * brightness);
                ring(pose, light, radius, 0.022F, 0F, fraction, theme.accent(), 0.78F * dawn * brightness);
                ring(pose, light, radius, 0.022F, leftRotation, fraction,
                        theme.accent(), 0.78F * dawn * brightness);
            }
            // 九道扇形晨光从晨日边缘向天空舒展，随蓄力伸长、随余辉扩散。
            float rayAlpha = dawn * (0.4F + 0.32F * charge) + 0.55F * release;
            float reach = 0.18F + 0.2F * charge + 0.45F * release;
            for (int ray = 0; ray < 9; ray++) {
                float a = Mth.PI * (0.14F + ray * 0.72F / 8F);
                float root = 0.78F + 0.03F * (ray & 1) + release * 0.28F;
                float tip = root + reach * ((ray & 1) == 0 ? 1F : 0.68F);
                float dx = Mth.cos(a), dz = Mth.sin(a);
                line(pose, light, dx * root, dz * root, dx * tip, dz * tip,
                        0.018F, (ray & 1) == 0 ? theme.secondary() : theme.accent(), 0.5F * rayAlpha);
            }
        }
        float sunRise = 0.1F * charge + 0.12F * release;
        pose.pushPose();
        pose.translate(0D, 0D, sunRise);
        fourPointStar(pose, light, 0F, 0F, 0.16F + 0.14F * charge, theme.accent(),
                0.85F * dawn + 0.7F * release);
        ring(pose, light, 0.34F + 0.12F * charge, 0.016F, elapsed * 0.01F, 0.5F,
                theme.secondary(), 0.52F * dawn);
        pose.popPose();
        pose.popPose();

        // 四张晨曦书页绕核心缓慢上浮，像被晨风翻开的诗页。
        for (int page = 0; page < 4; page++) {
            float show = smooth((elapsed - 28 - page * 14) / 38)
                    * (1 - smooth((elapsed - swap) / afterglow));
            if (show <= 0.004F) continue;
            float angle = page * TAU / 4 + elapsed * 0.011F;
            float progress = Mth.clamp(elapsed / swap, 0, 1);
            float lift = 0.28F + 0.5F * progress + 0.07F * Mth.sin(elapsed * 0.06F + page * 1.9F);
            pose.pushPose();
            pose.translate(0.5D + Mth.cos(angle) * 1.72F, height - 0.25D + lift,
                    0.5D + Mth.sin(angle) * 1.72F);
            pose.mulPose(Axis.YP.rotation(-angle + Mth.PI * 0.5F));
            pose.mulPose(Axis.XP.rotation(0.35F + 0.12F * Mth.sin(elapsed * 0.045F + page)));
            float halfW = 0.29F;
            float halfD = 0.20F;
            line(pose, light, -halfW, -halfD, halfW, -halfD, 0.018F, theme.secondary(), 0.72F * show);
            line(pose, light, halfW, -halfD, halfW, halfD, 0.018F, theme.secondary(), 0.72F * show);
            line(pose, light, halfW, halfD, -halfW, halfD, 0.018F, theme.secondary(), 0.72F * show);
            line(pose, light, -halfW, halfD, -halfW, -halfD, 0.018F, theme.secondary(), 0.72F * show);
            line(pose, light, 0F, -halfD, 0F, halfD, 0.014F, theme.secondary(), 0.5F * show);
            for (int row = 0; row < 3; row++) {
                float z = -halfD + 0.09F + row * 0.055F;
                line(pose, light, -halfW + 0.07F, z, halfW - 0.07F - row * 0.04F, z,
                        0.013F, theme.accent(), (0.55F - row * 0.1F) * show);
            }
            pose.popPose();
        }
    }

    /** 阿娜希塔护符仪式：十四戒律化作十四行诗分两列逐行浮现，外圈十四道紫金书脊随诗行升起。 */
    private static void renderAnahitaSonnet(PoseStack pose, VertexConsumer light, MultiBufferSource buffers,
            float elapsed, float swap, float duration, float height, RitualTheme theme) {
        // 诗行与书脊在替换产物前淡尽，随后由通用诞生动画接过核心。
        float hold = 1 - smooth((elapsed - (swap - 34)) / 28);
        if (hold <= 0.004F) return;
        var font = Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(0.5D, height + 0.12D, 0.5D);
        pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        pose.scale(-0.025F, -0.025F, 0.025F);
        for (int i = 0; i < 14; i++) {
            float appear = smooth((elapsed - 62 - i * 11) / 24);
            float alpha = appear * hold;
            if (alpha <= 0.004F) continue;
            String key = "endbound_ember.anahita_disciplines."
                    + (i == 4 ? "peace_be_with_you" : Integer.toString(i + 1)) + ".name";
            var lineText = net.minecraft.network.chat.Component.translatable(key);
            int column = i / 7;
            int row = i % 7;
            float centerX = column == 0 ? -78F : 78F;
            float x = centerX + (column == 0 ? 1F : -1F) * (1F - appear) * 26F;
            float y = -36F + row * 12F + (1F - appear) * 13F;
            int baseColor = column == 0 ? theme.primary() : theme.secondary();
            int color = baseColor | ((int) (255 * alpha) << 24);
            font.drawInBatch(lineText, x - font.width(lineText) / 2F, y, color, true,
                    pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL,
                    0, LightTexture.FULL_BRIGHT);
        }
        float titleAlpha = smooth((elapsed - 232) / 30) * hold;
        if (titleAlpha > 0.004F) {
            var title = net.minecraft.network.chat.Component
                    .translatable("endbound_ember.anahita_disciplines.title")
                    .append(" · ")
                    .append(net.minecraft.network.chat.Component
                            .translatable("entity.endbound_ember.anahita.passive.sonnet"));
            int titleColor = theme.accent() | ((int) (255 * titleAlpha) << 24);
            font.drawInBatch(title, -font.width(title) / 2F, -62F, titleColor, true,
                    pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL,
                    0, LightTexture.FULL_BRIGHT);
        }
        pose.popPose();

        // 十四根书脊光柱与诗行同步升起，紫金交替，顶端各悬一点诗光。
        for (int i = 0; i < 14; i++) {
            float appear = smooth((elapsed - 62 - i * 11) / 22);
            float alpha = appear * hold;
            if (alpha <= 0.004F) continue;
            float angle = i * TAU / 14 - elapsed * 0.0012F + Mth.PI / 14;
            float px = 0.5F + Mth.cos(angle) * 2.25F;
            float pz = 0.5F + Mth.sin(angle) * 2.25F;
            float top = 0.35F + (1.35F + 0.35F * (i & 1)) * smooth((elapsed - 62 - i * 11) / 26);
            int spineColor = (i & 1) == 0 ? theme.primary() : theme.secondary();
            streak(pose, light, px, 0.12F, pz, px, top, pz, 0.07F, spineColor, 0.1F * alpha);
            streak(pose, light, px, 0.12F, pz, px, top, pz, 0.024F, theme.accent(), 0.7F * alpha);
            pose.pushPose();
            pose.translate(px, top, pz);
            faceCamera(pose);
            fourPointStar(pose, light, 0F, 0F, 0.09F + 0.05F * appear,
                    (i & 1) == 0 ? theme.secondary() : theme.primary(), 0.75F * alpha);
            pose.popPose();
        }
    }

    /** 末段先收拢光环，再从核心上方向天空释放；与法阵和物品共用同步时钟。 */
    private static void renderHaloAscension(DisplayPedestalBlockEntity pedestal, float elapsed, RitualTheme theme,
            PoseStack pose, VertexConsumer light) {
        float swap = pedestal.getRitualType().swapTick();
        float age = elapsed - swap;
        float charge = smooth((age + 100) / 100);
        float chargeAlpha = charge * (1 - smooth(age / 8));
        float release = pedestal.isRitualSwapped() ? smooth(age / 3) * (1 - smooth((age - 26) / 50)) : 0;
        release *= 1 - smooth((elapsed - pedestal.getRitualDuration() + 12) / 12);
        if (chargeAlpha < 0.004F && release < 0.004F) return;
        float settle = smooth(age / (pedestal.getRitualDuration() - swap));
        float coreHeight = HOVER_HEIGHT + 1.65F * smooth(elapsed / (swap - 20)) * (1 - settle);
        pose.pushPose();
        pose.translate(0.5D, coreHeight + 0.65D, 0.5D);
        if (chargeAlpha > 0.004F) {
            for (int layer = 0; layer < 3; layer++) {
                pose.pushPose();
                pose.translate(0, layer * 0.45F * (1 - charge), 0);
                float radius = (0.9F + layer * 0.2F) * (1 - charge) + 0.16F;
                ring(pose, light, radius, 0.055F, 0, 1, theme.primary(), 0.12F * chargeAlpha);
                ring(pose, light, radius, 0.018F, 0, 1, theme.secondary(), 0.65F * chargeAlpha);
                pose.popPose();
            }
            for (int strand = 0; strand < 4; strand++) {
                float x = 0, y = 0, z = 0;
                for (int segment = 0; segment <= 12; segment++) {
                    float t = segment / 12F;
                    float angle = strand * TAU / 4 + elapsed * 0.07F + t * Mth.PI;
                    float radius = (0.65F * (1 - charge) + 0.12F) * (1 - t);
                    float nx = Mth.cos(angle) * radius;
                    float ny = t * (1 + charge * 1.5F);
                    float nz = Mth.sin(angle) * radius;
                    if (segment > 0) streak(pose, light, x, y, z, nx, ny, nz,
                            0.025F, theme.accent(), chargeAlpha * (1 - t * 0.7F));
                    x = nx;
                    y = ny;
                    z = nz;
                }
            }
        }
        if (release > 0.004F) {
            // 三层多边形柱面与逐顶点渐隐构成光芯和柔光，不使用信标纹理或专用光束管线。
            float rise = smooth(age / 18);
            float height = HALO_BEAM_HEIGHT * rise;
            float pulse = 1 + 0.045F * Mth.sin(age * 0.45F);
            renderAscensionColumn(pose, light, height, 0.62F * pulse, theme.primary(), 0.09F * release);
            renderAscensionColumn(pose, light, height, 0.28F * pulse, theme.secondary(), 0.28F * release);
            renderAscensionColumn(pose, light, height, 0.085F * pulse, 0xFFFFFF, 0.75F * release);
            for (int wave = 0; wave < 3; wave++) {
                float travel = (age - wave * 9) / 32;
                if (travel <= 0 || travel >= 1) continue;
                pose.pushPose();
                pose.translate(0, HALO_BEAM_HEIGHT * smooth(travel), 0);
                float alpha = Mth.sin(travel * Mth.PI) * release;
                ring(pose, light, 0.65F + travel * 0.15F, 0.035F, 0, 1, theme.secondary(), alpha * 0.65F);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private static void renderAscensionColumn(PoseStack pose, VertexConsumer light, float height,
            float radius, int color, float alpha) {
        if (height < 0.01F) return;
        int bands = Math.max(1, Mth.ceil(height / 8));
        PoseStack.Pose matrix = pose.last();
        for (int band = 0; band < bands; band++) {
            for (int side = 0; side < 16; side++) {
                for (int corner = 0; corner < 4; corner++) {
                    float t = (band + (corner < 2 ? 0 : 1)) / (float) bands;
                    float angle = ((side + (corner == 1 || corner == 2 ? 1 : 0)) % 16) * TAU / 16;
                    float edge = smooth((t - 0.82F) / 0.18F);
                    float width = radius * (1 - edge * 0.35F);
                    light.addVertex(matrix, Mth.cos(angle) * width, height * t, Mth.sin(angle) * width)
                            .setColor((color >> 16) & 255, (color >> 8) & 255, color & 255,
                                    (int) (255 * alpha * (1 - edge)))
                            .setUv(0.5F, 0.5F)
                            .setLight(LightTexture.FULL_BRIGHT);
                }
            }
        }
    }

    private static void renderLifeHaloRitual(DisplayPedestalBlockEntity pedestal, float elapsed,
            PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer light = buffers.getBuffer(RITUAL_LIGHT);
        float swap = pedestal.getRitualType().swapTick();
        float charge = smooth(elapsed / (swap - 20));
        // 强化生命之星在仪式中的悬浮高度，与展示台物品渲染使用同一条曲线。
        float coreY = HOVER_HEIGHT + 1.65F * charge;
        float appear = smooth(elapsed / 55);
        // 地面法阵在凝聚阶段淡出，把视线让给核心与汇聚的光球。
        float quiet = 1 - smooth((elapsed - 455) / 45);
        float growth = smooth((elapsed - 35) / 190);
        float alive = appear * quiet;
        pose.pushPose();
        pose.translate(0.5D, 0.065D, 0.5D);
        // 独立双层法阵取代材料台与核心之间的连线，中心展示区域保持留白。
        float trace = smooth(elapsed / 70);
        float rotation = elapsed * 0.0015F;
        renderSealFrame(pose, light, 5.35F, rotation, trace, LIFE_THEME, alive, false);
        // 外环与次环上反向巡行的亮弧，让法阵在显现后保持运转感。
        float sweep = elapsed * 0.012F;
        float sweepAlpha = alive * smooth((elapsed - 45) / 35);
        ring(pose, light, 5.35F, 0.075F, -sweep, 0.15F, LIFE_THEME.secondary(), 0.42F * sweepAlpha);
        ring(pose, light, 4.98F, 0.042F, sweep * 0.65F, 0.1F, LIFE_THEME.accent(), 0.34F * sweepAlpha);
        ring(pose, light, 1.05F, 0.025F, 0, trace, LIFE_THEME.secondary(), 0.4F * alive);
        float starAlpha = appear * (1 - smooth((elapsed - swap) / (pedestal.getRitualDuration() - swap)));
        // 通用八芒星法阵：每笔跨三个顶点闭合；20 tick 起笔、间隔 9 tick、历时 36 tick，在 120 tick 前完整显现。
        for (int edge = 0; edge < 8; edge++) {
            int from = edge * 3 % 8;
            int to = (from + 3) % 8;
            float fromAngle = from * TAU / 8 - Mth.PI / 2;
            float toAngle = to * TAU / 8 - Mth.PI / 2;
            float x = Mth.cos(fromAngle) * 4.7F;
            float z = Mth.sin(fromAngle) * 4.7F;
            float draw = smooth((elapsed - 20 - edge * 9) / 36);
            if (draw <= 0.0005F) continue;
            float endX = Mth.lerp(draw, x, Mth.cos(toAngle) * 4.7F);
            float endZ = Mth.lerp(draw, z, Mth.sin(toAngle) * 4.7F);
            line(pose, light, x, z, endX, endZ, 0.075F, LIFE_THEME.primary(), 0.35F * starAlpha);
            line(pose, light, x, z, endX, endZ, 0.026F, LIFE_THEME.secondary(), 0.8F * starAlpha);
            if (draw < 1) {
                // 正在绘制的笔尖光点，让每一笔的走向清晰可见。
                star(pose, light, endX, endZ, 0.16F, 0xF1FFDA, 0.75F * starAlpha);
            }
        }
        for (int petal = 0; petal < 8; petal++) {
            float angle = petal * TAU / 8 + rotation;
            renderLifeLeaf(pose, light, Mth.cos(angle) * 1.2F, Mth.sin(angle) * 1.2F,
                    angle, 0.65F, 0.24F, trace, LIFE_THEME.primary(), LIFE_THEME.secondary(), 0.5F * alive);
        }
        // 藤叶停在祭坛外缘，立体部分向外舒展，中央与材料展示区始终留空。
        for (int vine = 0; vine < 8; vine++) {
            float angle = vine * TAU / 8 + Mth.PI / 8;
            float wake = smooth((elapsed - 55 - vine * 9) / 150);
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
        // 缓慢的生命涟漪与服务端每两秒一次的生长、治疗脉冲同相；双环错相扩张，强化生命能量向外传播的感觉。
        if (elapsed >= 80 && elapsed < 480) {
            float pulse = ((elapsed - 80) % 40) / 40;
            float wave = Mth.sin(pulse * Mth.PI) * alive;
            float radius = 0.65F + 8.35F * pulse;
            ring(pose, light, radius, 0.045F, 0, 1, LIFE_THEME.secondary(), 0.34F * wave);
            if (pulse > 0.12F) {
                float lag = (pulse - 0.12F) / 0.88F;
                ring(pose, light, 0.65F + 8.35F * lag, 0.02F, 0, 1, LIFE_THEME.accent(), 0.22F * wave);
            }
        }
        for (int leaf = 0; leaf < 16; leaf++) {
            float angle = leaf * TAU / 16 + 0.08F * Mth.sin(elapsed * 0.008F);
            float radius = 4.2F + 0.14F * Mth.sin(leaf * 2.4F);
            renderLifeLeaf(pose, light, Mth.cos(angle) * radius, Mth.sin(angle) * radius,
                    angle + Mth.PI / 2, 0.5F, 0.2F, growth,
                    LIFE_THEME.primary(), LIFE_THEME.secondary(), 0.6F * alive);
        }
        pose.popPose();

        // 第二幕：八座材料台分四批向强化生命之星射出光束。
        renderLifeHaloBeams(pedestal, elapsed, coreY, pose, light);
        // 第三幕：漫天能量光球螺旋汇入核心，并在 520 tick 前凝聚成光环。
        renderLifeHaloConvergence(elapsed, coreY, swap, pose, light);

        float settle = smooth((elapsed - swap) / (pedestal.getRitualDuration() - swap));
        float height = HOVER_HEIGHT + 1.65F * smooth(elapsed / (swap - 20)) * (1 - settle);
        float bloom = pedestal.isRitualSwapped() ? smooth((elapsed - swap) / 24) * (1 - settle) : 0;
        float crown = smooth((elapsed - 160) / 140) * alive + bloom;
        pose.pushPose();
        pose.translate(0.5D, height + 0.38D, 0.5D);
        // 开放的叶冠只画轮廓，上射光柱从冠顶起步，不包裹展示物品。
        for (int leaf = 0; leaf < 12; leaf++) {
            float angle = leaf * TAU / 12 + elapsed * 0.0025F;
            float radius = 0.82F + 0.12F * Mth.sin(elapsed * 0.035F);
            renderLifeLeaf(pose, light, Mth.cos(angle) * radius, Mth.sin(angle) * radius,
                    angle + 0.55F, 0.45F + 0.14F * bloom, 0.18F,
                    growth, LIFE_THEME.secondary(), 0xF1FFDA, 0.7F * crown);
        }
        ring(pose, light, 0.8F, 0.022F, elapsed * 0.003F, 1, LIFE_THEME.primary(), 0.3F * crown);
        pose.popPose();

        // 凝聚完成：两层光环自核心升起并向外扩散，作为光环涌现的视觉信号。
        if (elapsed >= swap && elapsed < swap + 70) {
            float age = elapsed - swap;
            for (int halo = 0; halo < 2; halo++) {
                float t = Mth.clamp((age - halo * 14) / 46F, 0, 1);
                if (t <= 0) continue;
                float radius = 0.5F + 1.5F * smooth(t);
                float alpha = Mth.sin(t * Mth.PI) * (1 - t * 0.35F);
                pose.pushPose();
                pose.translate(0.5D, coreY + 0.42D + halo * 0.24D + t * 0.55D, 0.5D);
                float spin = (halo == 0 ? 1 : -1) * age * 0.008F;
                ring(pose, light, radius, 0.09F, spin, 0.86F, LIFE_THEME.primary(), 0.16F * alpha);
                ring(pose, light, radius, 0.028F, spin, 0.86F, 0xF1FFDA, 0.78F * alpha);
                pose.popPose();
            }
        }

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

    /** 材料台分四批射出光束：八个方位按对向两两分组，每组相隔 30 tick 依次开火。 */
    private static void renderLifeHaloBeams(DisplayPedestalBlockEntity pedestal, float elapsed, float coreY,
            PoseStack pose, VertexConsumer light) {
        if (elapsed < 118 || elapsed > 258) return;
        BlockPos center = pedestal.getBlockPos();
        float itemY = HOVER_HEIGHT + 1.65F * smooth(elapsed / (pedestal.getRitualType().swapTick() - 20));
        float targetX = 0.5F;
        float targetZ = 0.5F;
        for (BlockPos source : pedestal.getAltarPedestals()) {
            float dx = source.getX() - center.getX();
            float dz = source.getZ() - center.getZ();
            int batch = ringSector(dx, dz, 8) % 4;
            float age = elapsed - (120 + batch * 30);
            if (age < 0 || age > 44) continue;
            float startX = dx + 0.5F;
            float startY = itemY;
            float startZ = dz + 0.5F;
            float head = smooth(age / 8);
            float tail = smooth((age - 5) / 14);
            float alpha = smooth(age / 3) * (1 - smooth((age - 26) / 18));
            if (alpha <= 0.003F) continue;
            float hx = Mth.lerp(head, startX, targetX);
            float hy = Mth.lerp(head, startY, coreY);
            float hz = Mth.lerp(head, startZ, targetZ);
            float ax = Mth.lerp(tail, startX, targetX);
            float ay = Mth.lerp(tail, startY, coreY);
            float az = Mth.lerp(tail, startZ, targetZ);
            // 三层光束：宽而淡的外晕、中等亮度的主体与近白细芯。
            streak(pose, light, ax, ay, az, hx, hy, hz, 0.24F, LIFE_THEME.primary(), 0.16F * alpha);
            streak(pose, light, ax, ay, az, hx, hy, hz, 0.09F, LIFE_THEME.secondary(), 0.55F * alpha);
            streak(pose, light, ax, ay, az, hx, hy, hz, 0.035F, 0xF1FFDA, 0.9F * alpha);
            renderLifeOrb(pose, light, hx, hy, hz, 0.1F, 0xF1FFDA, alpha);
            if (age < 14) {
                // 材料端射出瞬间的星芒。
                pose.pushPose();
                pose.translate(startX, startY, startZ);
                faceCamera(pose);
                fourPointStar(pose, light, 0, 0, 0.2F * (1 - age / 14F), 0xF1FFDA, alpha);
                pose.popPose();
            }
            if (age >= 8 && age < 32) {
                // 光束命中核心后荡开的水平涟漪。
                float impact = (age - 8) / 24F;
                pose.pushPose();
                pose.translate(targetX, coreY, targetZ);
                ring(pose, light, 0.18F + 1.35F * smooth(impact), 0.035F, 0, 1,
                        LIFE_THEME.secondary(), 0.5F * (1 - impact) * alpha);
                pose.popPose();
            }
        }
    }

    /** 能量光球从四周螺旋汇入强化生命之星，核心在 500~520 tick 凝聚并于替换瞬间释放。 */
    private static void renderLifeHaloConvergence(float elapsed, float coreY, float swap,
            PoseStack pose, VertexConsumer light) {
        float centerX = 0.5F;
        float centerZ = 0.5F;
        if (elapsed >= 246 && elapsed < 500) {
            for (int i = 0; i < 60; i++) {
                float h1 = hash01(i * 7 + 1);
                float h2 = hash01(i * 7 + 2);
                float h3 = hash01(i * 7 + 3);
                float h4 = hash01(i * 7 + 4);
                float h5 = hash01(i * 7 + 5);
                float period = 52F + h1 * 32F;
                float flight = 30F + h2 * 12F;
                float startAngle = h3 * TAU;
                float startRadius = 4.3F + h4 * 4.8F;
                float startHeight = 0.35F + h5 * 3.9F;
                // 大部分光球同向旋入，少量反向以增加层次。
                float direction = (i & 3) == 3 ? -1F : 1F;
                float swirl = direction * (1.05F + h3 * 1.35F);
                int color = (i % 4 == 0) ? 0xF1FFDA : LIFE_THEME.secondary();
                for (float spawn = 248F + h1 * period; spawn <= 476F; spawn += period) {
                    float t = (elapsed - spawn) / flight;
                    if (t <= 0 || t >= 1) continue;
                    float ease = t * t * (3 - 2 * t);
                    float radius = (startRadius - 0.12F) * (1 - ease) + 0.12F;
                    float angle = startAngle + swirl * (0.25F + 0.75F * t);
                    float x = centerX + Mth.cos(angle) * radius;
                    float z = centerZ + Mth.sin(angle) * radius;
                    float y = Mth.lerp(ease, startHeight, coreY) + Mth.sin(t * Mth.PI) * 0.6F;
                    float alpha = smooth(t / 0.12F) * (0.5F + 0.5F * t);
                    float size = (0.045F + 0.06F * t) * (0.8F + 0.4F * h5);
                    renderLifeOrb(pose, light, x, y, z, size, color, alpha);
                }
            }
        }
        // 420~520 tick：向核心收拢的聚能环，表现力量正在凝聚。
        if (elapsed >= 420 && elapsed < swap) {
            float gather = smooth((elapsed - 440) / (swap - 440));
            pose.pushPose();
            pose.translate(centerX, coreY, centerZ);
            for (int layer = 0; layer < 3; layer++) {
                float cycle = ((elapsed - 420) / 26F + layer / 3F) % 1F;
                float radius = (2.1F - 1.75F * cycle) * (1 - 0.25F * gather);
                float alpha = Mth.sin(cycle * Mth.PI) * (0.35F + 0.45F * gather);
                ring(pose, light, radius, 0.04F, elapsed * 0.03F + layer * 2.1F, 0.72F,
                        LIFE_THEME.secondary(), alpha);
            }
            pose.popPose();
        }
        // 460~520 tick：核心星芒随凝聚不断提亮。
        if (elapsed >= 460 && elapsed < swap) {
            float gather = smooth((elapsed - 460) / (swap - 460));
            pose.pushPose();
            pose.translate(centerX, coreY, centerZ);
            faceCamera(pose);
            float size = 0.1F + 0.58F * gather;
            float pulse = 0.85F + 0.15F * Mth.sin(elapsed * 0.45F);
            fourPointStar(pose, light, 0, 0, size * 2.0F * pulse, LIFE_THEME.secondary(), 0.25F * gather);
            fourPointStar(pose, light, 0, 0, size * pulse, LIFE_THEME.accent(), 0.8F * gather);
            fourPointStar(pose, light, 0, 0, size * 0.36F, 0xFFFFFF, gather);
            pose.popPose();
        }
        // 520 tick：凝聚完成，核心环形冲击波向外扩散。
        if (elapsed >= swap && elapsed < swap + 36) {
            float t = (elapsed - swap) / 36F;
            float fade = (1 - t) * (1 - t);
            float radius = 0.35F + 4.2F * (1 - (1 - t) * (1 - t));
            pose.pushPose();
            pose.translate(centerX, coreY, centerZ);
            ring(pose, light, radius, 0.15F, 0, 1, LIFE_THEME.secondary(), 0.18F * fade);
            ring(pose, light, radius, 0.04F, 0, 1, 0xF1FFDA, 0.85F * fade);
            faceCamera(pose);
            ring(pose, light, radius * 0.9F, 0.05F, 0, 1, LIFE_THEME.secondary(), 0.5F * fade);
            fourPointStar(pose, light, 0, 0, 0.55F * (1 - t) + 0.08F, 0xF1FFDA, fade);
            pose.popPose();
        }
    }

    /** 面向相机的能量光球：外晕 + 内核 + 十字星芒，构成可透视的能量球体。 */
    private static void renderLifeOrb(PoseStack pose, VertexConsumer light, float x, float y, float z,
            float size, int color, float alpha) {
        if (alpha <= 0.003F || size <= 0.001F) return;
        pose.pushPose();
        pose.translate(x, y, z);
        faceCamera(pose);
        orbDisc(pose, light, size * 1.9F, 10, color, alpha * 0.16F);
        orbDisc(pose, light, size * 1.05F, 8, color, alpha * 0.42F);
        orbDisc(pose, light, size * 0.45F, 6, 0xF1FFDA, alpha * 0.9F);
        fourPointStar(pose, light, 0, 0, size * 2.4F, color, alpha * 0.4F);
        pose.popPose();
    }

    /** 低面数实心圆盘，绘制在调用方给定的局部 XZ 平面，用于光球的柔光层。 */
    private static void orbDisc(PoseStack pose, VertexConsumer light, float radius, int segments,
            int color, float alpha) {
        if (radius <= 0.0005F || alpha <= 0.003F) return;
        PoseStack.Pose matrix = pose.last();
        float step = TAU / segments;
        for (int i = 0; i < segments; i++) {
            float a = i * step;
            float b = (i + 1) * step;
            float cosA = Mth.cos(a);
            float sinA = Mth.sin(a);
            float cosB = Mth.cos(b);
            float sinB = Mth.sin(b);
            vertex(light, matrix, 0, 0, 0.5F, 0.5F, color, alpha);
            vertex(light, matrix, cosA * radius, sinA * radius, 0.5F, 0.5F, color, alpha);
            vertex(light, matrix, cosB * radius, sinB * radius, 0.5F, 0.5F, color, alpha);
            vertex(light, matrix, 0, 0, 0.5F, 0.5F, color, alpha);
        }
    }

    /** 稳定的 0~1 伪随机数，用于布置光球的初始方位、半径与节奏，避免每帧抖动。 */
    private static float hash01(int seed) {
        int x = seed * 0x9E3779B9;
        x ^= x >>> 16;
        x *= 0x85EBCA6B;
        x ^= x >>> 13;
        x *= 0xC2B2AE35;
        x ^= x >>> 16;
        return (x >>> 8) * (1.0F / 16777216.0F);
    }

    /** 星尘光环的四道地面弧轨位于外侧星尘之间，收束时缩短并旋入八芒星外缘。 */
    private static void renderHaloCompass(PoseStack pose, VertexConsumer light,
            float elapsed, float swap, float spin, float alpha) {
        float closing = smooth((elapsed - (swap - 200)) / 160);
        for (int order = 0; order < 4; order++) {
            float appear = smooth((elapsed - 22 - order * 9) / 42);
            if (appear <= 0.001F) continue;
            float center = Mth.PI / 4 + order * Mth.PI / 2 + spin * 0.06F + closing * Mth.PI / 4;
            float fraction = 0.25F * appear * (1 - closing * 0.72F);
            if (fraction <= 0.002F) continue;
            float rotation = center - fraction * Mth.PI;
            float radius = 4.08F - closing * 0.72F;
            ring(pose, light, radius, 0.06F, rotation, fraction, STARLIGHT, 0.12F * alpha * appear);
            ring(pose, light, radius, 0.018F, rotation, fraction, PALE_GOLD, 0.62F * alpha * appear);
        }
    }

    /** 四组错落的四角星逐颗连成星座，保持固定拓扑，避免每帧随机改变星图。 */
    private static void renderHaloConstellations(PoseStack pose, VertexConsumer light, float radius,
            float elapsed, float swap, float spin, float alpha) {
        if (alpha <= 0.002F) return;
        float closing = smooth((elapsed - (swap - 200)) / 160);
        pose.pushPose();
        // 与原有地面法阵错层，避免细线交叠处闪烁。
        pose.translate(0, 0.012D, 0);
        for (int group = 0; group < 4; group++) {
            float rotation = group * Mth.HALF_PI + spin * 0.045F;
            float previousX = 0, previousZ = 0;
            for (int node = 0; node < 6; node++) {
                int seed = group * 37 + node * 7;
                float appear = smooth((elapsed - 45 - group * 18 - node * 12) / 28);
                if (appear <= 0.002F) continue;
                float angle = rotation + (node - 2.5F) * 0.19F + (hash01(seed) - 0.5F) * 0.11F;
                float reach = radius * (0.87F + hash01(seed + 1) * 0.25F) * (1 - closing * 0.28F);
                float x = Mth.cos(angle) * reach;
                float z = Mth.sin(angle) * reach;
                float twinkle = 0.8F + 0.2F * Mth.sin(elapsed * 0.065F + seed);
                float opacity = alpha * appear;
                if (node > 0) {
                    // 连线从上一颗星向当前星延伸，主星亮起时恰好完成描边。
                    float endX = Mth.lerp(appear, previousX, x);
                    float endZ = Mth.lerp(appear, previousZ, z);
                    line(pose, light, previousX, previousZ, endX, endZ, 0.035F,
                            STARLIGHT, opacity * 0.16F);
                    line(pose, light, previousX, previousZ, endX, endZ, 0.011F,
                            PALE_GOLD, opacity * 0.65F);
                }
                float size = (node == 2 ? 0.17F : 0.075F + hash01(seed + 2) * 0.045F) * twinkle;
                fourPointStar(pose, light, x, z, size * 1.65F, STARLIGHT, opacity * 0.15F);
                fourPointStar(pose, light, x, z, size, PALE_GOLD, opacity * twinkle);
                previousX = x;
                previousZ = z;
            }
        }
        pose.popPose();
    }

    /**
     * 材料台除中心外不再绘制圆环四角星标记，改为依次点亮并朝天空射出细长光束；
     * 光束在中心开始凝聚后缓慢熄灭。
     */
    private static void renderHaloPedestalBeam(PoseStack pose, VertexConsumer light,
            float dx, float dz, float sourceY, float elapsed, float start, int order,
            boolean outer, float alpha) {
        float appear = smooth((elapsed - start) / 22);
        if (appear <= 0.002F || alpha <= 0.002F) return;
        float rise = smooth((elapsed - start) / 34);
        float pulse = 1.0F + 0.06F * Mth.sin(elapsed * 0.32F + order * 1.7F);
        float height = 28.0F * rise * pulse;
        int auraColor = outer ? PALE_GOLD : LILAC;
        int midColor = outer ? PALE_GOLD : STARLIGHT;
        int coreColor = outer ? 0xFFFFFF : STARLIGHT;
        pose.pushPose();
        pose.translate(dx, sourceY, dz);
        renderAscensionColumn(pose, light, height, 0.30F * pulse, auraColor, 0.10F * alpha * appear);
        renderAscensionColumn(pose, light, height, 0.15F * pulse, midColor, 0.24F * alpha * appear);
        renderAscensionColumn(pose, light, height, 0.052F * pulse, coreColor, 0.72F * alpha * appear);
        pose.popPose();
    }

    /** 从外侧星尘弯向内圈对应虚无星尘的引星桥，并带一颗沿桥前进的引星。 */
    private static void renderOuterStarLink(PoseStack pose, VertexConsumer light,
            float dx, float dz, float sourceY, float elapsed, int order, float alpha) {
        float growth = smooth((elapsed - 48 - order * 9) / 56);
        if (growth <= 0.002F || alpha <= 0.002F) return;
        float targetX = dx * 0.75F, targetZ = dz * 0.75F;
        float x = dx, y = sourceY, z = dz;
        for (int i = 1; i <= 14; i++) {
            float t = growth * i / 14F;
            float arc = 4 * t * (1 - t);
            float nx = Mth.lerp(t, dx, targetX);
            float nz = Mth.lerp(t, dz, targetZ);
            float ny = sourceY + 0.42F * arc;
            float pulse = 0.5F + 0.5F * Mth.cos(t * TAU - elapsed * 0.12F);
            streak(pose, light, x, y, z, nx, ny, nz, 0.048F, STARLIGHT, alpha * 0.16F);
            streak(pose, light, x, y, z, nx, ny, nz, 0.013F, PALE_GOLD, alpha * (0.35F + pulse * 0.55F));
            x = nx;
            y = ny;
            z = nz;
        }
        float travel = (elapsed * 0.015F + order * 0.25F) % 1F * growth;
        float arc = 4 * travel * (1 - travel);
        float cx = Mth.lerp(travel, dx, targetX);
        float cz = Mth.lerp(travel, dz, targetZ);
        pose.pushPose();
        pose.translate(cx, sourceY + 0.42F * arc, cz);
        faceCamera(pose);
        fourPointStar(pose, light, 0F, 0F, 0.075F, PALE_GOLD, alpha * growth);
        pose.popPose();
    }

    /** 按方位把环绕点映射为顺时针索引，使引星、节点与星流按次序对称点亮。 */
    private static int ringSector(float dx, float dz, int sectors) {
        return Math.floorMod(Math.round(Math.atan2(dz, dx) / (TAU / sectors)), sectors);
    }

    private static void renderStarRibbon(PoseStack pose, VertexConsumer light, float dx, float dz,
            float sourceY, float coreY, float tick, int index, float alpha, boolean outer) {
        float start = outer ? 236F + index * 14F : 140F + index * 8F;
        float growth = smooth((tick - start) / 95);
        if (growth <= 0.002F || alpha <= 0.002F) return;
        // 外侧星流用暖金外晕与近白内芯，与内圈虚无星尘的淡紫、星蓝双色相互交织。
        int auraColor = outer ? PALE_GOLD : LILAC;
        int coreColor = outer ? 0xFFFFFF : STARLIGHT;
        float auraWidth = outer ? 0.078F : 0.065F;
        float coreWidth = outer ? 0.018F : 0.016F;
        float bend = (outer ? -0.4F : 0.32F)
                + (outer ? 0.09F : 0.13F) * Mth.sin(tick * 0.032F + index);
        float x = dx, y = sourceY, z = dz;
        for (int i = 1; i <= 20; i++) {
            float t = growth * i / 20F;
            float arc = 4 * t * (1 - t);
            float nx = dx * (1 - t) - dz * bend * arc;
            float nz = dz * (1 - t) + dx * bend * arc;
            float ny = Mth.lerp(t, sourceY, coreY) + 1.3F * arc;
            float pulse = 0.5F + 0.5F * Mth.cos(t * TAU - tick * 0.11F);
            streak(pose, light, x, y, z, nx, ny, nz, auraWidth, auraColor, alpha * 0.19F);
            streak(pose, light, x, y, z, nx, ny, nz, coreWidth, coreColor,
                    alpha * (0.25F + pulse * 0.7F));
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

    /** 虚空保留断裂感，以四段双环和四道内侵裂隙形成留白清晰的封印。 */
    private static void renderVoidGround(PoseStack pose, VertexConsumer light, float radius, float elapsed,
            float swap, float alpha, RitualTheme theme) {
        if (alpha <= 0.001F) return;
        float size = Math.min(radius, 3.15F);
        float open = smooth((elapsed - 16) / 75);
        float closing = smooth((elapsed - swap + 44) / 44);
        float spread = 1 - 0.78F * closing;
        float spin = -elapsed * 0.004F;
        renderSealFrame(pose, light, size * spread, spin, open, theme, alpha, true);
        for (int i = 0; i < 4; i++) {
            float angle = i * TAU / 4 + Mth.PI / 4 + spin;
            float r = size * 0.76F * spread;
            renderVoidRift(pose, light, Mth.cos(angle) * r, Mth.sin(angle) * r,
                    smooth((elapsed - 35 - i * 8) / 80), theme, 0.65F * alpha);
        }
        float fall = (elapsed / 95) % 1;
        float r = size * (0.17F + 0.45F * (1 - fall)) * spread;
        float fallAlpha = Mth.sin(fall * Mth.PI) * open * alpha;
        for (int arc = 0; arc < 4; arc++) {
            ring(pose, light, r, 0.022F, arc * TAU / 4 + spin, 0.12F,
                    theme.secondary(), 0.6F * fallAlpha);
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

    /** 海洋法阵以双环和四枚卷浪围合潮汐，中央仅保留一道外扩涟漪。 */
    private static void renderOceanGround(PoseStack pose, VertexConsumer light, float radius, float elapsed,
            float swap, float alpha, RitualTheme theme) {
        if (alpha <= 0.001F) return;
        float size = Math.min(radius, 3.15F);
        float open = smooth((elapsed - 16) / 75);
        float closing = smooth((elapsed - swap + 36) / 36);
        float spread = 1 - 0.65F * closing;

        renderSealFrame(pose, light, size * spread, -elapsed * 0.001F, open, theme, alpha, false);
        // 只保留一道外扩涟漪与四枚卷浪，避免螺旋和多层水环淹没法阵轮廓。
        float wave = (elapsed / 105) % 1;
        float r = size * (0.2F + 0.6F * wave) * spread;
        float waveAlpha = Mth.sin(wave * Mth.PI) * open * alpha;
        ring(pose, light, r, 0.024F, 0, 1, theme.secondary(), 0.5F * waveAlpha);
        for (int i = 0; i < 4; i++) {
            float angle = i * TAU / 4;
            float waveRadius = size * 0.62F * spread;
            renderOceanWave(pose, light, Mth.cos(angle) * waveRadius, Mth.sin(angle) * waveRadius,
                    angle + Mth.PI / 2, size * 0.16F * spread,
                    smooth((elapsed - 20 - i * 10) / 65), theme, 0.75F * alpha);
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

    /** 光环与生命之星共用的终幕星图：保留正八芒星，外围几何封印随星图一起闭合。 */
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

        // 外围收束为双环与八枚几何刻印，沿用原收拢时序；上方八芒星完全不变。
        renderSealFrame(pose, light, size * 0.96F * spread, spin * 0.18F,
                smooth((elapsed - 160) / 180), theme, sceneAlpha, false);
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

    /** 简洁封印外框：双细环、八个菱形刻印和方位短线，不依赖预绘制法阵贴图。 */
    private static void renderSealFrame(PoseStack pose, VertexConsumer light, float radius, float rotation,
            float reveal, RitualTheme theme, float alpha, boolean broken) {
        if (radius <= 0.001F || reveal <= 0.001F || alpha <= 0.001F) return;
        int arcs = broken ? 4 : 1;
        float extent = broken ? 0.20F : 1;
        for (int arc = 0; arc < arcs; arc++) {
            float start = rotation + arc * TAU / arcs;
            ring(pose, light, radius, 0.028F, start, extent * reveal,
                    theme.secondary(), 0.7F * alpha);
            ring(pose, light, radius * 0.90F, 0.016F, start, extent * reveal,
                    theme.primary(), 0.6F * alpha);
        }
        for (int mark = 0; mark < 8; mark++) {
            float angle = rotation + (mark + 0.5F) * TAU / 8;
            float wake = smooth(reveal * 8 - mark) * alpha;
            float dx = Mth.cos(angle), dz = Mth.sin(angle);
            float cx = dx * radius * 0.95F, cz = dz * radius * 0.95F;
            float radial = radius * 0.028F, tangent = radius * 0.019F;
            float x0 = cx + dx * radial, z0 = cz + dz * radial;
            float x1 = cx - dz * tangent, z1 = cz + dx * tangent;
            float x2 = cx - dx * radial, z2 = cz - dz * radial;
            float x3 = cx + dz * tangent, z3 = cz - dx * tangent;
            line(pose, light, x0, z0, x1, z1, 0.016F, theme.accent(), 0.65F * wake);
            line(pose, light, x1, z1, x2, z2, 0.016F, theme.accent(), 0.65F * wake);
            line(pose, light, x2, z2, x3, z3, 0.016F, theme.accent(), 0.65F * wake);
            line(pose, light, x3, z3, x0, z0, 0.016F, theme.accent(), 0.65F * wake);
            line(pose, light, dx * radius, dz * radius, dx * radius * 1.035F, dz * radius * 1.035F,
                    0.02F, theme.secondary(), 0.6F * wake);
        }
    }

    /** 召唤底纹改为客户端连续几何：双环、四个内向三角封印和空心核心。 */
    private static void renderNecroGround(PoseStack pose, VertexConsumer light, float elapsed, float duration) {
        float reveal = smooth(elapsed / 60);
        float alpha = reveal * (1 - smooth((elapsed - duration + 30) / 30));
        if (alpha <= 0.001F) return;
        pose.pushPose();
        pose.translate(0.5D, 0.06D, 0.5D);
        renderSealFrame(pose, light, 2.75F, elapsed * 0.003F, reveal, NECRO_THEME, alpha, false);
        ring(pose, light, 1.1F, 0.023F, 0, reveal, NECRO_THEME.secondary(), 0.5F * alpha);
        for (int i = 0; i < 4; i++) {
            float angle = Mth.PI / 4 + i * TAU / 4;
            float dx = Mth.cos(angle), dz = Mth.sin(angle);
            float ax = dx * 2.15F - dz * 0.25F, az = dz * 2.15F + dx * 0.25F;
            float bx = dx * 2.15F + dz * 0.25F, bz = dz * 2.15F - dx * 0.25F;
            float tx = dx * 1.45F, tz = dz * 1.45F;
            float wake = smooth((elapsed - 25 - i * 10) / 45) * alpha;
            line(pose, light, ax, az, bx, bz, 0.025F, NECRO_THEME.secondary(), wake);
            line(pose, light, bx, bz, tx, tz, 0.025F, NECRO_THEME.secondary(), wake);
            line(pose, light, tx, tz, ax, az, 0.025F, NECRO_THEME.secondary(), wake);
        }
        pose.popPose();
    }

    private static float smooth(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** 领域暗核半径，同时用于后处理引力透镜，保证球体与透镜缩放一致。 */
    static float voidCoreRadius(float radius, float gather) {
        return Math.max(0.45F, radius * 0.12F) * (1.0F - smooth(gather));
    }

    /**
     * 星尘光环「万象归零」的虚无坍缩领域，全部使用仪式共用的矢量绘制层。
     * 局部原点即领域中心；age 为持续 tick；gather 0→1 为向中心收束，burst 0→1 为收束后的四面八方炸散。
     */
    static void renderVoidDomain(PoseStack pose, MultiBufferSource buffers, float radius, float age,
            float gather, float burst) {
        if (radius <= 0.01F) return;
        VertexConsumer light = buffers.getBuffer(RITUAL_LIGHT);
        if (burst > 0.0F || gather >= 1.0F) {
            renderVoidBurst(pose, light, radius, burst);
            return;
        }
        float reveal = smooth(age / 24.0F);
        renderVoidBody(pose, buffers, light, radius, age, reveal, Math.max(0.0F, gather));
    }

    /** 展开后的领域本体；收束阶段 base 与暗核同步缩向中心，旋速与聚能星亮度升高。 */
    private static void renderVoidBody(PoseStack pose, MultiBufferSource buffers, VertexConsumer light,
            float radius, float age, float reveal, float gather) {
        float shrink = 1.0F - smooth(gather);
        float base = radius * shrink;
        float fade = 1.0F - 0.45F * gather;
        float spin = age * 0.006F + smooth(gather) * smooth(gather) * 5.0F;

        if (base > 0.02F) {
            // 地面封印：主封印断环 + 反向闭锁内环 + 分段旋转弧线
            pose.pushPose();
            pose.translate(0.0D, 0.05D, 0.0D);
            renderSealFrame(pose, light, base, spin, reveal, VOID_THEME, 0.85F * fade, true);
            renderSealFrame(pose, light, base * 0.72F, -spin * 1.6F, reveal, VOID_THEME, 0.42F * fade, false);
            for (int arc = 0; arc < 6; arc++) {
                ring(pose, light, base * 0.9F, Math.max(0.03F, base * 0.008F),
                        arc * TAU / 6.0F - spin * 0.7F, 0.13F, VOID_THEME.accent(), 0.55F * fade * reveal);
            }
            pose.popPose();

            // 仪式同款半球星幕扩展为完整球体，随领域一起向核心收束。
            renderVoidMist(pose, light, base, age, fade * reveal);
        }

        // 暗核只保留黑球，不再绘制外围吸积星带。
        float coreRadius = voidCoreRadius(radius, gather) * reveal;
        if (coreRadius > 0.01F) {
            pose.pushPose();
            StardustBlackHoleRenderer.renderCore(pose, buffers, coreRadius);
            pose.popPose();
        }

        // 收束时的聚能星：参考星辰光环终幕，星芒由宽收窄并不断提亮，能量环收紧到一点
        if (gather > 0.001F) {
            pose.pushPose();
            faceCamera(pose);
            float unit = Math.max(1.0F, radius * 0.14F);
            float energy = smooth((gather - 0.1F) / 0.3F);
            float size = (0.34F - 0.305F * smooth((gather - 0.72F) / 0.28F)) * unit;
            float inward = base * 1.6F;
            if (inward > 0.01F) {
                for (int arc = 0; arc < 4; arc++) {
                    ring(pose, light, inward, Math.max(0.03F, radius * 0.008F),
                            arc * TAU / 4.0F + spin * 2.0F, 0.22F, PALE_GOLD, 0.7F * energy);
                }
            }
            for (int i = 1; i <= 5; i++) {
                line(pose, light, -size, 0, size, 0, size * i * 0.17F, PALE_GOLD, energy * 0.12F / i);
                fourPointStar(pose, light, 0, 0, size * (1 + i * 0.17F), PALE_GOLD, energy * 0.18F);
            }
            line(pose, light, -size, 0, size, 0, Math.max(0.02F, 0.03F * unit), 0xFFFFFF, energy);
            fourPointStar(pose, light, 0, 0, size, PALE_GOLD, energy);
            pose.popPose();
        }
    }

    /** 仪式半球星幕扩展到上下两个半球，保留同款闪烁星芒和局部星座连线。 */
    private static void renderVoidMist(PoseStack pose, VertexConsumer light, float base, float age, float alpha) {
        if (base <= 0.02F || alpha <= 0.002F) return;
        float spin = age * 0.003F;
        // 星幕浓度调节：每个半球 216 颗星，与仪式相同；亮度系数调大更明显。
        int starsPerHemisphere = 216;
        float starAlpha = alpha * 1.0F;
        float unit = base / 5.4F;
        for (int hemisphere = 0; hemisphere < 2; hemisphere++) {
            float sign = hemisphere == 0 ? 1.0F : -1.0F;
            float px = 0.0F, py = 0.0F, pz = 0.0F;
            for (int i = 0; i < starsPerHemisphere; i++) {
                float latitude = (i * 97 % starsPerHemisphere + 0.5F) / starsPerHemisphere;
                float angle = (i % 5 == 0 ? i / 25 * 1.57F + i % 25 * 0.057F : i * 2.39996F)
                        + spin + hemisphere * 1.17F;
                float radial = base * Mth.sqrt(1.0F - latitude * latitude);
                float x = Mth.cos(angle) * radial;
                float y = sign * latitude * base;
                float z = Mth.sin(angle) * radial;
                if (i % 5 == 0 && i < 100) {
                    if (i % 25 != 0) {
                        streak(pose, light, px, py, pz, x, y, z, 0.012F * unit,
                                LILAC, starAlpha * 0.4F);
                    }
                    px = x;
                    py = y;
                    pz = z;
                }
                pose.pushPose();
                pose.translate(x, y, z);
                faceCamera(pose);
                float twinkle = 0.72F + 0.27F * Mth.sin(age * 0.08F + i + hemisphere * 2.4F);
                float size = (0.032F + i % 7 * 0.009F) * unit;
                fourPointStar(pose, light, 0.0F, 0.0F, size,
                        i % 5 == 0 ? PALE_GOLD : STARLIGHT, starAlpha * twinkle);
                pose.popPose();
            }
        }

        // 星尘从圆环及内部持续向上飘，固定序列与同步时钟保证旁观者看到相同的轨迹。
        int dustCount = 112;
        for (int i = 0; i < dustCount; i++) {
            float lifetime = 90.0F + i % 7 * 10.0F;
            float rise = (age / lifetime + i * 0.618034F) % 1.0F;
            float opacity = alpha * smooth(rise / 0.12F) * (1.0F - smooth((rise - 0.72F) / 0.28F));
            float height = base * (0.38F + (i * 17 % 31) / 30.0F * 0.50F);
            float y = 0.12F + rise * height;
            float rim = i % 3 != 0 ? 0.88F + (i % 9) * 0.012F : 0.24F + (i % 11) * 0.052F;
            float orbit = base * rim * Mth.sqrt(Math.max(0.0F, 1.0F - rise * rise * 0.68F));
            float angle = i * 2.39996F + age * (0.002F + i % 4 * 0.0007F)
                    + Mth.sin(rise * TAU + i) * 0.045F;
            int color = switch (i % 5) {
                case 0 -> 0x579BFF;
                case 1 -> 0x65DFFF;
                case 2 -> STARLIGHT;
                case 3 -> LILAC;
                default -> PALE_GOLD;
            };
            float size = base * (0.005F + i % 4 * 0.0015F)
                    * (0.85F + 0.15F * Mth.sin(age * 0.12F + i));
            pose.pushPose();
            pose.translate(Mth.cos(angle) * orbit, y, Mth.sin(angle) * orbit);
            faceCamera(pose);
            fourPointStar(pose, light, 0.0F, 0.0F, size * 2.1F, color, opacity * 0.16F);
            fourPointStar(pose, light, 0.0F, 0.0F, size, color, opacity * 0.90F);
            fourPointStar(pose, light, 0.0F, 0.0F, size * 0.30F, 0xFFFFFF, opacity * 0.70F);
            pose.popPose();
        }
    }

    /** 坍缩终幕：聚能一点后朝四面八方炸开，球形冲击波壳 + 放射光线 + 全向星屑与星芒爆闪。 */
    private static void renderVoidBurst(PoseStack pose, VertexConsumer light, float radius, float burst) {
        float b = Mth.clamp(burst, 0.0F, 1.0F);
        float fade = 1.0F - smooth(b);
        if (fade <= 0.002F) return;
        float unit = Math.max(1.0F, radius * 0.14F);

        // 中心爆闪：沿用星辰光环展开的星芒，涨大后迅速消散
        pose.pushPose();
        faceCamera(pose);
        float flash = smooth(b / 0.2F);
        float size = (0.035F + 0.9F * flash) * unit;
        float span = size + 3.2F * smooth(b / 0.3F) * unit * 0.85F;
        float flashAlpha = 1.0F - smooth(b / 0.75F);
        for (int i = 1; i <= 5; i++) {
            line(pose, light, -span, 0, span, 0, size * i * 0.17F, PALE_GOLD, flashAlpha * 0.12F / i);
            fourPointStar(pose, light, 0, 0, size * (1 + i * 0.17F), PALE_GOLD, flashAlpha * 0.18F);
        }
        line(pose, light, -span, 0, span, 0, Math.max(0.02F, 0.03F * unit), 0xFFFFFF, flashAlpha);
        fourPointStar(pose, light, 0, 0, size, PALE_GOLD, flashAlpha);
        pose.popPose();

        // 主冲击波：不断扩大的球面经纬壳，让炸散读作一个球体而不是几圈平面环
        float ease = 1.0F - (1.0F - b) * (1.0F - b) * (1.0F - b);
        float waveRadius = radius * (0.05F + 0.95F * ease);
        float waveWidth = Math.max(0.045F, radius * 0.014F);
        float shellAlpha = fade * smooth(b / 0.12F);
        if (shellAlpha > 0.002F) {
            for (int lat = -3; lat <= 3; lat++) {
                float ratio = lat / 4.0F;
                float ringRadius = waveRadius * Mth.sqrt(Math.max(0.0F, 1.0F - ratio * ratio));
                pose.pushPose();
                pose.translate(0.0D, waveRadius * ratio, 0.0D);
                for (int arc = 0; arc < 2; arc++) {
                    ring(pose, light, ringRadius, waveWidth,
                            arc * Mth.PI + lat * 0.35F + b * 1.2F, 0.28F,
                            lat == 0 ? STARLIGHT : VOID_THEME.accent(),
                            shellAlpha * (lat == 0 ? 0.85F : 0.45F));
                }
                pose.popPose();
            }
            for (int meridian = 0; meridian < 6; meridian++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotation(meridian * TAU / 6.0F + b * 1.6F));
                pose.mulPose(Axis.XP.rotation(Mth.HALF_PI));
                for (int arc = 0; arc < 2; arc++) {
                    ring(pose, light, waveRadius, waveWidth * 0.85F,
                            arc * Mth.PI + meridian * 0.5F, 0.24F,
                            VOID_THEME.secondary(), shellAlpha * 0.4F);
                }
                pose.popPose();
            }
        }

        // 延迟的内层冲击环：滞后一拍向外扩散，增加层次感
        float delayed = Mth.clamp((b - 0.16F) / 0.84F, 0.0F, 1.0F);
        if (delayed > 0.001F && delayed < 0.999F) {
            float innerEase = 1.0F - (1.0F - delayed) * (1.0F - delayed);
            float innerRadius = radius * 0.62F * (0.08F + 0.92F * innerEase);
            float innerFade = (1.0F - smooth(delayed)) * 0.7F;
            for (int plane = 0; plane < 3; plane++) {
                pose.pushPose();
                if (plane == 1) pose.mulPose(Axis.XP.rotation(Mth.HALF_PI));
                else if (plane == 2) pose.mulPose(Axis.ZP.rotation(Mth.HALF_PI));
                ring(pose, light, innerRadius, waveWidth * 0.8F, 0.0F, 1.0F,
                        plane == 0 ? STARLIGHT : LILAC, innerFade * 0.65F);
                pose.popPose();
            }
        }

        // 全向放射光线：从中心朝球面各方向射出，消散前补齐爆散的体积感
        float rayFade = 1.0F - smooth(b / 0.72F);
        if (rayFade > 0.002F) {
            int rays = 26;
            for (int i = 0; i < rays; i++) {
                float lat = 1.0F - 2.0F * (i + 0.5F) / rays;
                float ringR = Mth.sqrt(Math.max(0.0F, 1.0F - lat * lat));
                float angle = i * 2.39996F + b * 0.35F;
                float dx = Mth.cos(angle) * ringR;
                float dy = lat;
                float dz = Mth.sin(angle) * ringR;
                float near = radius * 0.1F * ease;
                float far = radius * (0.28F + 0.62F * ease)
                        * (0.75F + 0.25F * (((i * 7) % 5) / 4.0F));
                streak(pose, light, dx * near, dy * near, dz * near, dx * far, dy * far, dz * far,
                        Math.max(0.022F, radius * 0.007F),
                        i % 3 == 0 ? PALE_GOLD : STARLIGHT, rayFade * 0.55F);
            }
        }

        // 四面八方迸散的星屑拖尾：斐波那契球面均匀取向，越向外越淡
        int shards = 128;
        for (int i = 0; i < shards; i++) {
            float lat = 1.0F - 2.0F * (i + 0.5F) / shards;
            float ringR = Mth.sqrt(Math.max(0.0F, 1.0F - lat * lat));
            float delay = (i % 10) * 0.014F;
            float t = Mth.clamp((b - delay) / (1.0F - delay), 0.0F, 1.0F);
            if (t <= 0.001F) continue;
            float e = 1.0F - (1.0F - t) * (1.0F - t);
            float reach = 0.7F + 0.3F * (((i * 37) % 17) / 16.0F);
            float angle = i * 2.39996F + t * (0.45F + (i % 5) * 0.05F);
            float dx = Mth.cos(angle) * ringR;
            float dy = lat;
            float dz = Mth.sin(angle) * ringR;
            float head = radius * (0.04F + 0.96F * reach * e);
            float tailLength = radius * (0.30F - 0.16F * t);
            float tail = Math.max(0.0F, head - tailLength);
            if (head - tail < 0.01F) continue;
            float opacity = (1.0F - smooth(t)) * (i % 3 == 0 ? 1.0F : 0.8F);
            int color = (i % 6 == 0) ? PALE_GOLD : (i % 2 == 0 ? STARLIGHT : LILAC);
            streak(pose, light, dx * tail, dy * tail, dz * tail, dx * head, dy * head, dz * head,
                    Math.max(0.026F, radius * 0.009F), color, opacity);
            // 内层细亮线：拖尾前段更亮，避免远看只是一片糊状色块
            float mid = tail + (head - tail) * 0.45F;
            streak(pose, light, dx * mid, dy * mid, dz * mid, dx * head, dy * head, dz * head,
                    Math.max(0.012F, radius * 0.004F), 0xFFFFFF, opacity * 0.55F);
            if (i % 3 == 0) {
                pose.pushPose();
                pose.translate(dx * head, dy * head, dz * head);
                faceCamera(pose);
                fourPointStar(pose, light, 0.0F, 0.0F, 0.085F * unit * (0.5F + 0.6F * (1.0F - t)),
                        i % 9 == 0 ? 0xFFFFFF : PALE_GOLD, opacity);
                pose.popPose();
            }
        }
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
    public boolean shouldRender(DisplayPedestalBlockEntity pedestal, Vec3 camera) {
        if (pedestal.isRitualActive()
                && (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.HALO
                || pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.LIFE_HALO)) {
            // 按相机到高柱包围盒的距离判断，抬头或飞到柱身旁时不因远离底座而消失。
            AABB bounds = getRenderBoundingBox(pedestal);
            double x = Mth.clamp(camera.x, bounds.minX, bounds.maxX);
            double y = Mth.clamp(camera.y, bounds.minY, bounds.maxY);
            double z = Mth.clamp(camera.z, bounds.minZ, bounds.maxZ);
            return camera.distanceToSqr(x, y, z) < (double) getViewDistance() * getViewDistance();
        }
        return BlockEntityRenderer.super.shouldRender(pedestal, camera);
    }

    @Override
    public AABB getRenderBoundingBox(DisplayPedestalBlockEntity pedestal) {
        // 按最大波纹范围扩展裁剪盒，避免转身时仍在视野边缘的仪式突然消失。
        if (pedestal.isRitualActive() && ritualTheme(pedestal.getRitualType()) != null) {
            int radius = pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.LIFE_HALO ? 10 : 8;
            AABB bounds = new AABB(pedestal.getBlockPos()).inflate(radius, 7, radius);
            if (pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.HALO
                    || pedestal.getRitualType() == DisplayPedestalBlockEntity.RitualType.LIFE_HALO) {
                return bounds.expandTowards(0, HALO_BEAM_HEIGHT, 0);
            }
            return bounds;
        }
        ItemStack stack = pedestal.getStoredItem();
        if (stack.is(EndboundEmber.STARDUST_WITCH_HALO.get()) || stack.is(EndboundEmber.LIFE_HALO.get())) {
            return new AABB(pedestal.getBlockPos()).inflate(4.0D);
        }
        return new AABB(pedestal.getBlockPos()).inflate(0.3D, 1.0D, 0.3D);
    }
}
