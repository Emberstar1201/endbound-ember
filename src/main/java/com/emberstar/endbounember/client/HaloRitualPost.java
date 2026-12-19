package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.block.DisplayPedestalBlockEntity;
import com.emberstar.endbounember.compat.IrisCompat;
import com.emberstar.endbounember.entity.StardustBlackHoleEntity;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class HaloRitualPost {
    private static final int[] TICKS = {0, 140, 330, 384, 411, 466, 493, 520, 650, 679, 688, 800};
    private static final float[] EXPOSURE = {1, .96f, 1, .82f, 1.06f, .68f, 1.1f, .8f, .56f, .56f, 1.08f, 1};
    private static ShaderInstance shader;
    private static int sceneTexture, width, height;
    private static Vec3 center;
    private static double distance;
    private static float tick;
    private static boolean life;
    private static boolean projected;
    private static float screenX, screenY, strength;
    private static final int BLACK_HOLE = 2, STARDUST_DISPLAY = 3, LIFE_DISPLAY = 4;
    private static final List<EffectSource> sources = new ArrayList<>();
    private static final List<ProjectedEffect> effects = new ArrayList<>();

    private record EffectSource(Vec3 center, float radius, float weight, double distance, int mode) {}
    private record ProjectedEffect(float x, float y, float radius, float weight, double distance, int mode) {}

    private HaloRitualPost() {}

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) {
        shader = null;
        releaseTexture();
        try {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "halo_ritual");
            event.registerShader(new ShaderInstance(event.getResourceProvider(), id, DefaultVertexFormat.POSITION),
                    loaded -> {
                        if (GL30.glGetProgrami(loaded.getId(), GL30.GL_LINK_STATUS) == GL30.GL_TRUE
                                && loaded.getUniform("Center") != null && loaded.getUniform("Ritual") != null
                                && loaded.getUniform("Life") != null && loaded.getUniform("Horizon") != null) {
                            shader = loaded;
                        }
                    });
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().warn("Halo ritual post-processing unavailable", e);
        }
    }

    private static void releaseTexture() {
        if (sceneTexture != 0) {
            GlStateManager._deleteTexture(sceneTexture);
            sceneTexture = 0;
        }
    }

    @SubscribeEvent
    public static void beforeFrame(RenderFrameEvent.Pre event) {
        if (center == null && sources.isEmpty()) releaseTexture();
        center = null;
        projected = false;
        sources.clear();
        effects.clear();
    }

    public static void submit(DisplayPedestalBlockEntity pedestal, float elapsed, float height) {
        Minecraft mc = Minecraft.getInstance();
        var type = pedestal.getRitualType();
        if ((type != DisplayPedestalBlockEntity.RitualType.HALO
                && type != DisplayPedestalBlockEntity.RitualType.LIFE_HALO)
                || shader == null || elapsed < 0 || elapsed >= pedestal.getRitualDuration()
                || pedestal.getLevel() != mc.level || IrisCompat.isRenderingShadowPass()) return;
        Vec3 pos = Vec3.atBottomCenterOf(pedestal.getBlockPos()).add(0, height, 0);
        double d = pos.distanceTo(mc.gameRenderer.getMainCamera().getPosition());
        if (d >= 64 || (center != null && d >= distance)) return;
        center = pos;
        distance = d;
        tick = elapsed;
        life = type == DisplayPedestalBlockEntity.RitualType.LIFE_HALO;
    }

    public static void submitBlackHole(Vec3 pos, float radius, float weight) {
        if (shader == null || radius <= .001f || IrisCompat.isRenderingShadowPass()) return;
        double d = pos.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        float distanceWeight = blackHoleDistanceWeight(d);
        if (distanceWeight <= .001f) return;
        sources.add(new EffectSource(pos, radius, weight * distanceWeight, d, BLACK_HOLE));
    }

    static void submitDisplay(DisplayPedestalBlockEntity pedestal, float height, float weight) {
        if (shader == null || weight <= .001f) return;
        var item = pedestal.getStoredItem();
        int mode;
        if (item.is(EndboundEmber.STARDUST_WITCH_HALO.get())) mode = STARDUST_DISPLAY;
        else if (item.is(EndboundEmber.LIFE_HALO.get())) mode = LIFE_DISPLAY;
        else return;

        Minecraft mc = Minecraft.getInstance();
        if (pedestal.getLevel() != mc.level || IrisCompat.isRenderingShadowPass()) return;
        Vec3 pos = Vec3.atBottomCenterOf(pedestal.getBlockPos()).add(0, height, 0);
        double d = pos.distanceTo(mc.gameRenderer.getMainCamera().getPosition());
        weight *= (float) (1 - Mth.smoothstep(Mth.clamp((d - 8) / 16, 0, 1)));
        if (weight <= .001f) return;
        var source = new EffectSource(pos, mode == LIFE_DISPLAY ? .85f : .65f, weight, d, mode);
        // 方块裂纹渲染也会调用展示台渲染器，同一台每帧只能提交一次。
        if (!sources.contains(source)) sources.add(source);
    }

    static float blackHoleDistanceWeight(double distance) {
        double fadeStart = StardustBlackHoleEntity.VISUAL_DISTANCE * 0.5D;
        return (float) (1.0D - Mth.smoothstep(Mth.clamp(
                (distance - fadeStart) / (StardustBlackHoleEntity.VISUAL_DISTANCE - fadeStart), 0.0D, 1.0D)));
    }

    private static float exposure() {
        for (int i = 1; i < TICKS.length; i++) {
            if (tick <= TICKS[i]) {
                float t = (tick - TICKS[i - 1]) / (TICKS[i] - TICKS[i - 1]);
                return Mth.lerp(t * t * (3 - 2 * t), EXPOSURE[i - 1], EXPOSURE[i]);
            }
        }
        return 1;
    }

    @SubscribeEvent
    public static void afterLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || shader == null
                || IrisCompat.isRenderingShadowPass()) return;
        float aspect = (float) Minecraft.getInstance().getMainRenderTarget().viewWidth
                / Math.max(1, Minecraft.getInstance().getMainRenderTarget().viewHeight);
        for (EffectSource source : sources) {
            Vec3 offset = source.center().subtract(event.getCamera().getPosition());
            Vector4f projectedCenter = new Vector4f((float) offset.x, (float) offset.y, (float) offset.z, 1)
                    .mul(event.getModelViewMatrix()).mul(event.getProjectionMatrix());
            if (projectedCenter.w <= .05f) continue;
            float x = .5f + .5f * projectedCenter.x / projectedCenter.w;
            float y = .5f + .5f * projectedCenter.y / projectedCenter.w;
            float radius = Mth.clamp(.5f * Math.abs(event.getProjectionMatrix().m11())
                    * source.radius() / projectedCenter.w, .0001f, 1.5f);
            float reach = source.mode() == BLACK_HOLE ? Mth.clamp(radius * 7.5f, .12f, 1.4f) : radius * 4;
            float outsideX = Math.max(Math.max(-x, x - 1), 0) * aspect;
            float outsideY = Math.max(Math.max(-y, y - 1), 0);
            float outside = (float) Math.sqrt(outsideX * outsideX + outsideY * outsideY);
            float weight = source.weight()
                    * (float) (1 - Mth.smoothstep(Mth.clamp(outside / reach, 0, 1)));
            if (weight > .001f) {
                effects.add(new ProjectedEffect(x, y, radius, weight, source.distance(), source.mode()));
            }
        }
        effects.sort(Comparator.comparingDouble(ProjectedEffect::distance).reversed());
        if (center == null) return;
        Vec3 delta = center.subtract(event.getCamera().getPosition());
        Vector4f clip = new Vector4f((float) delta.x, (float) delta.y, (float) delta.z, 1)
                .mul(event.getModelViewMatrix()).mul(event.getProjectionMatrix());
        if (clip.w <= .05f) return;
        screenX = .5f + .5f * clip.x / clip.w;
        screenY = .5f + .5f * clip.y / clip.w;
        float offscreen = Math.max(Math.max(-screenX, screenX - 1), Math.max(-screenY, screenY - 1));
        strength = (float) ((1 - Mth.smoothstep(Mth.clamp((distance - 12) / 52, 0, 1)))
                * (1 - Mth.smoothstep(Mth.clamp(offscreen / .25f, 0, 1))));
        projected = strength > .001f;
    }

    @SubscribeEvent
    public static void beforeGui(RenderGuiEvent.Pre event) {
        if ((!projected && effects.isEmpty()) || shader == null) return;
        boolean renderRitual = projected;
        projected = false;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        // 在光影最终合成之后处理主画面，不采样 G-buffer，也不扭曲随后绘制的 HUD。
        event.getGuiGraphics().flush();
        if (main.viewWidth <= 0 || main.viewHeight <= 0
                || GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != main.frameBufferId) {
            effects.clear();
            return;
        }
        float aspect = (float) main.viewWidth / main.viewHeight;
        int readFramebuffer = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            if (renderRitual) {
                shader.safeGetUniform("Center").set(screenX, screenY);
                shader.safeGetUniform("Life").set(life ? 1.0F : 0.0F);
                shader.safeGetUniform("Horizon").set(0.0F);
                shader.safeGetUniform("Ritual").set(tick, life ? 1.0F : exposure(), strength, aspect);
                draw(main.viewWidth, main.viewHeight);
            }
            // 远处先绘制，各光环与技能黑洞都读取上一遍的颜色副本。
            for (ProjectedEffect effect : effects) {
                shader.safeGetUniform("Center").set(effect.x(), effect.y());
                shader.safeGetUniform("Life").set((float) effect.mode());
                shader.safeGetUniform("Horizon").set(effect.radius());
                shader.safeGetUniform("Ritual").set(0.0F, 1.0F, effect.weight(), aspect);
                draw(main.viewWidth, main.viewHeight);
            }
        } finally {
            effects.clear();
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
        }
    }

    private static void draw(int w, int h) {
        boolean depth = GL30.glIsEnabled(GL30.GL_DEPTH_TEST);
        boolean blend = GL30.glIsEnabled(GL30.GL_BLEND);
        int program = GL30.glGetInteger(GL30.GL_CURRENT_PROGRAM);
        int unit = GlStateManager._getActiveTexture();
        RenderSystem.activeTexture(GL30.GL_TEXTURE0);
        int texture = GL30.glGetInteger(GL30.GL_TEXTURE_BINDING_2D);
        try {
            // 只复制颜色，避免同时读写主目标的颜色附件。
            if (sceneTexture == 0 || width != w || height != h) {
                if (sceneTexture == 0) sceneTexture = GlStateManager._genTexture();
                RenderSystem.bindTexture(sceneTexture);
                GL30.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_LINEAR);
                GL30.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_LINEAR);
                GL30.glCopyTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, 0, 0, w, h, 0);
                width = w;
                height = h;
            } else {
                RenderSystem.bindTexture(sceneTexture);
                GL30.glCopyTexSubImage2D(GL30.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
            }
            RenderSystem.disableDepthTest();
            RenderSystem.disableBlend();
            shader.setSampler("DiffuseSampler", sceneTexture);
            shader.apply();
            BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            quad.addVertex(0, 0, 0);
            quad.addVertex(1, 0, 0);
            quad.addVertex(1, 1, 0);
            quad.addVertex(0, 1, 0);
            BufferUploader.draw(quad.buildOrThrow());
        } finally {
            shader.clear();
            GlStateManager._glUseProgram(program);
            RenderSystem.bindTexture(texture);
            RenderSystem.activeTexture(unit);
            if (blend) RenderSystem.enableBlend();
            if (depth) RenderSystem.enableDepthTest();
        }
    }
}
