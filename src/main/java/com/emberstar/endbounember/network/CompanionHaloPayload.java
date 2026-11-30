package com.emberstar.endbounember.network;

import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.TrinketEffects;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 服务端 → 客户端：同步同伴光环外观，0 为无光环，1 为星尘，2 为时光，3 为生命。 */
public record CompanionHaloPayload(int entityId, UUID uuid, byte halo) implements CustomPacketPayload {
    public static final Type<CompanionHaloPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "companion_halo"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CompanionHaloPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, CompanionHaloPayload::entityId,
                    UUIDUtil.STREAM_CODEC, CompanionHaloPayload::uuid,
                    ByteBufCodecs.BYTE, CompanionHaloPayload::halo,
                    CompanionHaloPayload::new);

    private static final String CLIENT_HALO = "EndboundEmberCompanionHalo";
    private static final String LAST_SENT_HALO = "EndboundEmberCompanionHaloLastSent";

    @Override
    public Type<CompanionHaloPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, CompanionHaloPayload::handle);
    }

    public static void handle(CompanionHaloPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            Entity entity = context.player().level().getEntity(packet.entityId());
            if (entity instanceof LivingEntity living && living.getUUID().equals(packet.uuid())) {
                living.getPersistentData().putByte(CLIENT_HALO, packet.halo());
            }
        });
    }

    /** 客户端仅使用服务端同步的外观状态；服务端仍读取实际穿戴。 */
    public static int getHalo(LivingEntity entity) {
        return entity.level().isClientSide()
                ? entity.getPersistentData().getByte(CLIENT_HALO)
                : readServerHalo(entity);
    }

    private static byte readServerHalo(LivingEntity entity) {
        // 类型优先级固定为时光、生命、星尘；生命类型只参与外观同步，不授予其他光环技能。
        if (StardustWitchHaloEvents.wearingTimeHalo(entity)) {
            return 2;
        }
        if (StardustWitchHaloEvents.wearingLifeHalo(entity)) {
            return 3;
        }
        if (StardustWitchHaloEvents.wearingStardustHalo(entity)) {
            return 1;
        }
        return 0;
    }

    @EventBusSubscriber(modid = EndboundEmber.MODID)
    public static final class Events {
        private Events() {
        }

        @SubscribeEvent
        public static void onEntityTick(EntityTickEvent.Post event) {
            if (!(event.getEntity() instanceof LivingEntity entity)
                    || entity.level().isClientSide()
                    || entity instanceof Player
                    || !TrinketEffects.isSupportedWearer(entity)) {
                return;
            }
            byte halo = readServerHalo(entity);
            CompoundTag data = entity.getPersistentData();
            if (data.contains(LAST_SENT_HALO) && data.getByte(LAST_SENT_HALO) == halo) {
                return;
            }
            data.putByte(LAST_SENT_HALO, halo);
            PacketDistributor.sendToPlayersTrackingEntity(entity,
                    new CompanionHaloPayload(entity.getId(), entity.getUUID(), halo));
        }

        @SubscribeEvent
        public static void onStartTracking(PlayerEvent.StartTracking event) {
            if (!(event.getEntity() instanceof ServerPlayer player)
                    || !(event.getTarget() instanceof LivingEntity entity)
                    || entity instanceof Player
                    || !TrinketEffects.isSupportedWearer(entity)) {
                return;
            }
            PacketDistributor.sendToPlayer(player,
                    new CompanionHaloPayload(entity.getId(), entity.getUUID(), readServerHalo(entity)));
        }
    }
}
