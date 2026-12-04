package com.emberstar.endbounember.network;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.FoodStatsClient;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 服务端向当前玩家同步 HUD 需要的食物值和饱和度。 */
public record FoodStatsPayload(int food, float saturation) implements CustomPacketPayload {
    public static final Type<FoodStatsPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "food_stats"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FoodStatsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FoodStatsPayload::food,
            ByteBufCodecs.FLOAT, FoodStatsPayload::saturation,
            FoodStatsPayload::new);

    private static final Map<UUID, Snapshot> LAST_SENT = new HashMap<>();

    @Override
    public Type<FoodStatsPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, FoodStatsPayload::handle);
    }

    public static void handle(FoodStatsPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> FoodStatsClient.update(packet.food, packet.saturation));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var foodData = player.getFoodData();
        Snapshot current = new Snapshot(foodData.getFoodLevel(), foodData.getSaturationLevel());
        if (!current.equals(LAST_SENT.get(player.getUUID()))) {
            PacketDistributor.sendToPlayer(player, new FoodStatsPayload(current.food, current.saturation));
            LAST_SENT.put(player.getUUID(), current);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LAST_SENT.clear();
    }

    private record Snapshot(int food, float saturation) {
    }
}
