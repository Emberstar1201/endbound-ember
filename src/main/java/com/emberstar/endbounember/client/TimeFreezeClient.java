package com.emberstar.endbounember.client;

import java.util.HashMap;
import java.util.Map;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.TimeStopStatePayload;
import com.emberstar.endbounember.world.TimeStopAreas;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * 服务端权威的时停范围镜像；不再根据本地可见玩家的药水标记猜测范围。
 * 实体与粒子固定局部插值的思路参考 Time Stop Clock 4.7.0，
 * Copyright (c) 2025 Suel_ki，MIT 许可证全文见 THIRD-PARTY-NOTICES.md。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class TimeFreezeClient {
    private static final Map<ResourceLocation, TimeStopStatePayload> STATES = new HashMap<>();

    private TimeFreezeClient() {
    }

    public static void apply(TimeStopStatePayload state) {
        STATES.put(state.dimension(), state);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        STATES.clear();
    }

    public static boolean isEntityFrozen(Entity entity) {
        return !TimeStopAreas.isExempt(entity) && isFrozen(entity.blockPosition());
    }

    public static boolean isFrozen(BlockPos pos) {
        return withinArea(pos.getX(), pos.getZ());
    }

    public static boolean isFrozen(Vec3 pos) {
        return withinArea((int) Math.floor(pos.x), (int) Math.floor(pos.z));
    }

    private static boolean withinArea(int blockX, int blockZ) {
        var level = Minecraft.getInstance().level;
        if (level == null) return false;
        TimeStopStatePayload state = STATES.get(level.dimension().location());
        return state != null && TimeStopAreas.contains(state.centers(), state.radius(), blockX, blockZ);
    }
}
