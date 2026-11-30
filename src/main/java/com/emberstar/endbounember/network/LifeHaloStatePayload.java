package com.emberstar.endbounember.network;

import java.util.List;
import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.LifeHaloPetMemory;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 生命光环状态与生命回响列表的双向 UI 同步载荷。 */
public record LifeHaloStatePayload(int kind, int dew, int activeTicks, int dewCooldownTicks,
        int revivalCooldownTicks, int channelTicks, List<EchoEntry> echoes) implements CustomPacketPayload {
    public static final int STATE = 0;
    public static final int ECHOES = 1;

    public static final Type<LifeHaloStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "life_halo_state"));

    private static final StreamCodec<FriendlyByteBuf, EchoEntry> ECHO_CODEC = StreamCodec.of(
            (buffer, echo) -> {
                buffer.writeUUID(echo.id());
                buffer.writeUtf(echo.name(), 256);
                buffer.writeUtf(echo.dimension(), 256);
                buffer.writeVarInt(echo.x());
                buffer.writeVarInt(echo.y());
                buffer.writeVarInt(echo.z());
            },
            buffer -> new EchoEntry(buffer.readUUID(), buffer.readUtf(256), buffer.readUtf(256),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));

    public static final StreamCodec<RegistryFriendlyByteBuf, LifeHaloStatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeByte(payload.kind());
                if (payload.kind() == ECHOES) {
                    buffer.writeCollection(payload.echoes(), ECHO_CODEC::encode);
                    return;
                }
                buffer.writeVarInt(payload.dew());
                buffer.writeVarInt(payload.activeTicks());
                buffer.writeVarInt(payload.dewCooldownTicks());
                buffer.writeVarInt(payload.revivalCooldownTicks());
                buffer.writeVarInt(payload.channelTicks());
            },
            buffer -> {
                int kind = buffer.readUnsignedByte();
                if (kind == ECHOES) {
                    return new LifeHaloStatePayload(kind, 0, 0, 0, 0, 0,
                            buffer.readList(ECHO_CODEC::decode));
                }
                return new LifeHaloStatePayload(STATE, buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), List.of());
            });

    public LifeHaloStatePayload {
        echoes = List.copyOf(echoes);
    }

    @Override
    public Type<LifeHaloStatePayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, LifeHaloStatePayload::handle);
    }

    public static void handle(LifeHaloStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) {
                com.emberstar.endbounember.client.LifeHaloSkillHud.apply(payload);
            }
        });
    }

    public static void send(ServerPlayer player, int dew, int activeTicks, int dewCooldownTicks,
            int revivalCooldownTicks, int channelTicks) {
        PacketDistributor.sendToPlayer(player,
                new LifeHaloStatePayload(STATE, dew, activeTicks, dewCooldownTicks,
                        revivalCooldownTicks, channelTicks, List.of()));
    }

    public static void sendEchoes(ServerPlayer player, List<LifeHaloPetMemory.EchoInfo> echoes) {
        List<EchoEntry> entries = echoes.stream().limit(100)
                .map(echo -> new EchoEntry(echo.id(), echo.name(), echo.dimension(), echo.x(), echo.y(), echo.z()))
                .toList();
        PacketDistributor.sendToPlayer(player,
                new LifeHaloStatePayload(ECHOES, 0, 0, 0, 0, 0, entries));
    }

    /** 网络层 EchoInfo 镜像，避免序列化客户端屏幕对象。 */
    public record EchoEntry(UUID id, String name, String dimension, int x, int y, int z) {
    }
}
