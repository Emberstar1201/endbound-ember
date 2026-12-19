package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.block.DisplayPedestalBlockEntity;
import com.emberstar.endbounember.compat.IrisCompat;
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
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL30;

import java.io.IOException;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class HaloRitualPost {
    private static final int[] TICKS = {0, 140, 330, 384, 411, 466, 493, 520, 650, 679, 688, 800};
    private static final float[] EXPOSURE = {1, .92f, 1, .7f, 1.1f, .45f, 1.2f, .6f, .25f, .25f, 1.12f, 1};
    private static ShaderInstance shader;
    private static int sceneTexture, width, height;
    private static Vec3 center;
    private static double distance;
    private static float tick;
    private static boolean life;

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
                                && loaded.getUniform("Life") != null) {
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
        if (center == null) releaseTexture();
        center = null;
    }

    public static void submit(DisplayPedestalBlockEntity pedestal, float elapsed, float height) {
        Minecraft mc = Minecraft.getInstance();
        var type = pedestal.getRitualType();
        if ((type != DisplayPedestalBlockEntity.RitualType.HALO
                && type != DisplayPedestalBlockEntity.RitualType.LIFE_HALO)
                || shader == null || elapsed < 0 || elapsed >= pedestal.getRitualDuration()
                || pedestal.getLevel() != mc.level || IrisCompat.isShaderPackInUse()) return;
        Vec3 pos = Vec3.atBottomCenterOf(pedestal.getBlockPos()).add(0, height, 0);
        double d = pos.distanceTo(mc.gameRenderer.getMainCamera().getPosition());
        if (d >= 64 || (center != null && d >= distance)) return;
        center = pos;
        distance = d;
        tick = elapsed;
        life = type == DisplayPedestalBlockEntity.RitualType.LIFE_HALO;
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
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || center == null || shader == null) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (main.viewWidth <= 0 || main.viewHeight <= 0
                || GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != main.frameBufferId
                || GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) != main.frameBufferId) return;

        Vec3 delta = center.subtract(event.getCamera().getPosition());
        Vector4f clip = new Vector4f((float) delta.x, (float) delta.y, (float) delta.z, 1)
                .mul(event.getModelViewMatrix()).mul(event.getProjectionMatrix());
        float strength = (float) (1 - Mth.smoothstep(Mth.clamp((distance - 12) / 52, 0, 1)));
        float x = clip.w > .05f ? .5f + .5f * clip.x / clip.w : -10;
        float y = clip.w > .05f ? .5f + .5f * clip.y / clip.w : -10;
        shader.safeGetUniform("Center").set(x, y);
        shader.safeGetUniform("Life").set(life ? 1.0F : 0.0F);
        shader.safeGetUniform("Ritual").set(tick, life ? 1.0F : exposure(), strength,
                (float) main.viewWidth / main.viewHeight);
        draw(main.viewWidth, main.viewHeight);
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
