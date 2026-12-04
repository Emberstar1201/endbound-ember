package com.emberstar.endbounember.client;

import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** 客户端缓存的服务端食物值与饱和度快照。 */
@EventBusSubscriber(modid = "endbound_ember", value = Dist.CLIENT)
public final class FoodStatsClient {
    private static UUID playerId;
    private static Level level;
    private static int food;
    private static float saturation;
    private static boolean valid;

    private FoodStatsClient() {
    }

    public static int foodLevel(Player player) {
        return isCurrent(player) ? food : player.getFoodData().getFoodLevel();
    }

    public static float saturation(Player player) {
        return isCurrent(player) ? saturation : player.getFoodData().getSaturationLevel();
    }

    public static void update(int foodLevel, float saturationLevel) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) return;
        playerId = minecraft.player.getUUID();
        level = minecraft.level;
        food = foodLevel;
        saturation = saturationLevel;
        valid = true;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    @SubscribeEvent
    public static void onDimensionChanged(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() == Minecraft.getInstance().player) reset();
    }

    @SubscribeEvent
    public static void onRespawn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() == Minecraft.getInstance().player) reset();
    }

    public static void reset() {
        playerId = null;
        level = null;
        valid = false;
    }

    private static boolean isCurrent(Player player) {
        Minecraft minecraft = Minecraft.getInstance();
        return valid && player == minecraft.player && playerId.equals(player.getUUID()) && level == minecraft.level;
    }
}
