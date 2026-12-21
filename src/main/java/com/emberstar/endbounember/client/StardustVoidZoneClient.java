package com.emberstar.endbounember.client;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.IrisCompat;
import com.emberstar.endbounember.network.StardustVoidZoneStatePayload;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** 万象归零领域的世界空间矢量演出，状态由服务端快照驱动。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class StardustVoidZoneClient {
    private static final int GATHER_TICKS = 20;
    private static final int BURST_TICKS = 32;
    private static final int CLOSE_TICKS = GATHER_TICKS + BURST_TICKS;
    private static final double MAX_RENDER_DISTANCE = 128.0D;
    private static final Map<UUID, VisualZone> ZONES = new LinkedHashMap<>();
    private static ResourceLocation currentDimension;

    private StardustVoidZoneClient() {
    }

    public static void apply(StardustVoidZoneStatePayload packet) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            ZONES.clear();
            currentDimension = null;
            return;
        }
        ResourceLocation dimension = level.dimension().location();
        if (!dimension.equals(packet.dimension())) return;
        if (!dimension.equals(currentDimension)) {
            ZONES.clear();
            currentDimension = dimension;
        }
        long gameTime = level.getGameTime();
        Set<UUID> present = new HashSet<>();
        for (StardustVoidZoneStatePayload.Zone zone : packet.zones()) {
            if (gameTime - zone.startedAt() >= zone.duration()) continue;
            present.add(zone.owner());
            VisualZone existing = ZONES.get(zone.owner());
            // 周期快照只用于纠偏，不能重置正在播放的展开/坍缩进度。
            if (existing != null && existing.startedAt == zone.startedAt()) continue;
            ZONES.put(zone.owner(), new VisualZone(zone));
        }
        for (VisualZone zone : ZONES.values()) {
            if (!present.contains(zone.owner) && zone.closingSince < 0) {
                zone.closingSince = gameTime;
            }
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            ZONES.clear();
            currentDimension = null;
            return;
        }
        ResourceLocation dimension = level.dimension().location();
        if (!dimension.equals(currentDimension)) {
            ZONES.clear();
            currentDimension = dimension;
            return;
        }
        long gameTime = level.getGameTime();
        ZONES.values().removeIf(zone -> zone.closingSince >= 0
                ? gameTime - zone.closingSince >= CLOSE_TICKS
                // 正常结束由移除快照触发坍缩；这里仅防止丢包时永久残留。
                : gameTime - zone.startedAt >= zone.duration + 200L);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES
                || ZONES.isEmpty() || IrisCompat.isRenderingShadowPass()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        long gameTime = level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        try (ByteBufferBuilder solid = new ByteBufferBuilder(65536);
                ByteBufferBuilder ring = new ByteBufferBuilder(16384);
                ByteBufferBuilder geometry = new ByteBufferBuilder(262144);
                ByteBufferBuilder text = new ByteBufferBuilder(4096)) {
            var fixed = new LinkedHashMap<RenderType, ByteBufferBuilder>();
            // 固定缓冲按插入顺序提交：先写深度球体，再画透镜环，最后叠加矢量刻线。
            fixed.put(StardustBlackHoleRenderer.SOLID_RENDER_TYPE, solid);
            fixed.put(StardustBlackHoleRenderer.RING_RENDER_TYPE, ring);
            fixed.put(DisplayPedestalRenderer.RITUAL_LIGHT, geometry);
            var buffers = MultiBufferSource.immediateWithBuffers(fixed, text);
            PoseStack pose = new PoseStack();
            for (VisualZone zone : ZONES.values()) {
                if (zone.center.distanceTo(camera) > MAX_RENDER_DISTANCE) continue;
                float age = Mth.clamp(gameTime - zone.startedAt + partial, 0.0F, zone.duration);
                float gather = 0.0F;
                float burst = 0.0F;
                boolean closing = zone.closingSince >= 0;
                if (closing) {
                    float closeAge = gameTime - zone.closingSince + partial;
                    if (closeAge >= CLOSE_TICKS) continue;
                    if (closeAge < GATHER_TICKS) {
                        gather = closeAge / GATHER_TICKS;
                    } else {
                        gather = 1.0F;
                        burst = Mth.clamp((closeAge - GATHER_TICKS) / BURST_TICKS, 0.0F, 1.0F);
                    }
                }
                pose.pushPose();
                pose.translate(zone.center.x - camera.x, zone.center.y - camera.y, zone.center.z - camera.z);
                DisplayPedestalRenderer.renderVoidDomain(pose, buffers, zone.radius, age, gather, burst);
                pose.popPose();
                if (burst <= 0.0F) {
                    float reveal = Mth.clamp(age / 24.0F, 0.0F, 1.0F);
                    float lensRadius = DisplayPedestalRenderer.voidCoreRadius(zone.radius, gather) * reveal;
                    if (lensRadius > 0.03F) {
                        float weight = 0.45F * (1.0F - gather) * reveal;
                        if (weight > 0.002F) HaloRitualPost.submitBlackHole(zone.center, lensRadius, weight);
                    }
                }
            }
            buffers.endBatch();
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ZONES.clear();
        currentDimension = null;
    }

    private static final class VisualZone {
        final UUID owner;
        final Vec3 center;
        final int radius;
        final long startedAt;
        final int duration;
        long closingSince = -1L;

        VisualZone(StardustVoidZoneStatePayload.Zone zone) {
            this.owner = zone.owner();
            this.center = zone.center();
            this.radius = zone.radius();
            this.startedAt = zone.startedAt();
            this.duration = zone.duration();
        }
    }
}
