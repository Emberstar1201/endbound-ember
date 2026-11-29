package com.emberstar.endbounember.network;

import java.util.List;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.TimeFreezeClient;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 服务端发送完整维度范围快照；即使施法者不在实体追踪距离内，也能正确冻结。 */
public record TimeStopStatePayload(ResourceLocation dimension, int radius, List<ChunkPos> centers)
        implements CustomPacketPayload {
    public static final Type<TimeStopStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "time_stop_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TimeStopStatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, value) -> {
                buffer.writeResourceLocation(value.dimension());
                buffer.writeVarInt(value.radius());
                buffer.writeCollection(value.centers(), (out, pos) -> out.writeLong(pos.toLong()));
            },
            buffer -> new TimeStopStatePayload(buffer.readResourceLocation(), buffer.readVarInt(),
                    buffer.readList(in -> new ChunkPos(in.readLong()))));

    public TimeStopStatePayload {
        centers = List.copyOf(centers);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(TimeStopStatePayload packet, IPayloadContext context) {
        context.enqueueWork(() -> TimeFreezeClient.apply(packet));
    }
}
