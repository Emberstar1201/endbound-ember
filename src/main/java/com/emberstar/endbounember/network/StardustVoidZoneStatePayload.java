package com.emberstar.endbounember.network;

import java.util.List;
import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.StardustVoidZoneClient;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 同步领域完整快照，客户端根据服务端游戏时间连续演出，无需逐粒子发包。 */
public record StardustVoidZoneStatePayload(ResourceLocation dimension, List<Zone> zones)
        implements CustomPacketPayload {
    public record Zone(UUID owner, Vec3 center, int radius, long startedAt, int duration) {}

    public static final Type<StardustVoidZoneStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "stardust_void_zone_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StardustVoidZoneStatePayload> STREAM_CODEC =
            StreamCodec.of((buffer, packet) -> {
                buffer.writeResourceLocation(packet.dimension());
                buffer.writeCollection(packet.zones(), (out, zone) -> {
                    out.writeUUID(zone.owner());
                    out.writeVec3(zone.center());
                    out.writeVarInt(zone.radius());
                    out.writeLong(zone.startedAt());
                    out.writeVarInt(zone.duration());
                });
            }, buffer -> new StardustVoidZoneStatePayload(buffer.readResourceLocation(),
                    buffer.readList(in -> new Zone(in.readUUID(), in.readVec3(), in.readVarInt(),
                            in.readLong(), in.readVarInt()))));

    public StardustVoidZoneStatePayload {
        zones = List.copyOf(zones);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, StardustVoidZoneStatePayload::handle);
    }

    private static void handle(StardustVoidZoneStatePayload packet, IPayloadContext context) {
        context.enqueueWork(() -> StardustVoidZoneClient.apply(packet));
    }
}
