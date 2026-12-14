package com.emberstar.endbounember.client;

import org.lwjgl.glfw.GLFW;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.CrawlPayload;
import com.emberstar.endbounember.world.Crawling;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class CrawlKeyClient {
    public static final KeyMapping TOGGLE_KEY = new KeyMapping(
            "key.endbound_ember.crawl_toggle", GLFW.GLFW_KEY_UNKNOWN, "key.categories.endbound_ember");

    private static LocalPlayer trackedPlayer;
    private static ClientLevel trackedLevel;
    private static boolean active;

    private CrawlKeyClient() {
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_KEY);
    }

    private static void updateContext(Minecraft minecraft) {
        if (trackedPlayer != minecraft.player || trackedLevel != minecraft.level) {
            if (active && trackedPlayer != null) Crawling.releasePose(trackedPlayer);
            active = false;
            trackedPlayer = minecraft.player;
            trackedLevel = minecraft.level;
            while (TOGGLE_KEY.consumeClick()) { }
        }
    }

    private static void predict(boolean enabled) {
        if (trackedPlayer == null) return;
        if (enabled && Crawling.canCrawl(trackedPlayer)
                && (trackedPlayer.getForcedPose() == null
                    || (active && trackedPlayer.getForcedPose() == Pose.SWIMMING))) {
            active = true;
            Crawling.forceCrawl(trackedPlayer);
        } else {
            if (active) Crawling.releasePose(trackedPlayer);
            active = false;
        }
    }

    public static void applyServerState(boolean enabled) {
        updateContext(Minecraft.getInstance());
        predict(enabled);
    }

    @SubscribeEvent
    public static void beforePlayerTick(PlayerTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getEntity() != minecraft.player) return;
        updateContext(minecraft);
        if (active && (!Crawling.canCrawl(trackedPlayer) || trackedPlayer.getForcedPose() != Pose.SWIMMING)) {
            predict(false);
            PacketDistributor.sendToServer(new CrawlPayload(false));
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        updateContext(minecraft);
        if (minecraft.player == null || minecraft.level == null || minecraft.screen != null) {
            while (TOGGLE_KEY.consumeClick()) { }
            return;
        }
        while (TOGGLE_KEY.consumeClick()) {
            boolean requested = !active;
            predict(requested);
            PacketDistributor.sendToServer(new CrawlPayload(requested));
        }
    }
}
