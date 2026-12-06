package com.emberstar.endbounember.network;

import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.enchantment.FreeWillEnchantments;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public record EternalSparkMarkPayload(int entityId, UUID uuid, boolean marked) implements CustomPacketPayload {
    private static final String CLIENT_MARK = "EndboundEmberEternalSparkVisual";
    public static final Type<EternalSparkMarkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "eternal_spark_mark"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EternalSparkMarkPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, EternalSparkMarkPayload::entityId,
                    UUIDUtil.STREAM_CODEC, EternalSparkMarkPayload::uuid,
                    ByteBufCodecs.BOOL, EternalSparkMarkPayload::marked,
                    EternalSparkMarkPayload::new);

    @Override
    public Type<EternalSparkMarkPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, EternalSparkMarkPayload::handle);
    }

    private static void handle(EternalSparkMarkPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            // 校验 UUID，避免实体 ID 被复用时把旧标记显示在新实体身上。
            if (context.player().level().getEntity(packet.entityId()) instanceof LivingEntity entity
                    && entity.getUUID().equals(packet.uuid())) {
                entity.getPersistentData().putBoolean(CLIENT_MARK, packet.marked());
            }
        });
    }

    public static boolean isMarkedOnClient(LivingEntity entity) {
        return entity.getPersistentData().getBoolean(CLIENT_MARK);
    }

    public static void sync(LivingEntity entity) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, snapshot(entity));
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof LivingEntity entity
                && FreeWillEnchantments.hasEternalSparkMark(entity)) {
            PacketDistributor.sendToPlayer(player, snapshot(entity));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && FreeWillEnchantments.hasEternalSparkMark(player)) {
            PacketDistributor.sendToPlayer(player, snapshot(player));
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, snapshot(player));
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, snapshot(player));
        }
    }

    private static EternalSparkMarkPayload snapshot(LivingEntity entity) {
        return new EternalSparkMarkPayload(entity.getId(), entity.getUUID(), FreeWillEnchantments.hasEternalSparkMark(entity));
    }
}
