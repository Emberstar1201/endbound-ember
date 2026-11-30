package com.emberstar.endbounember.network;

import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;
import com.emberstar.endbounember.world.LifeHaloSkills;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 客户端主动技能请求；记录选择仅作为请求参数，由服务端重新校验。 */
public record LifeHaloSkillPayload(int action, UUID recordId) implements CustomPacketPayload {
    public static final int DEW_REVIVAL = 0;
    public static final int OPEN_ECHOES = 1;
    public static final int REVIVE_ECHO = 2;

    public static final Type<LifeHaloSkillPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "life_halo_skill"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LifeHaloSkillPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.action());
                buffer.writeBoolean(payload.recordId() != null);
                if (payload.recordId() != null) buffer.writeUUID(payload.recordId());
            },
            buffer -> new LifeHaloSkillPayload(buffer.readVarInt(),
                    buffer.readBoolean() ? buffer.readUUID() : null));

    @Override
    public Type<LifeHaloSkillPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, LifeHaloSkillPayload::handle);
    }

    public static void handle(LifeHaloSkillPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (payload.action() < DEW_REVIVAL || payload.action() > REVIVE_ECHO) return;
            if (context.player() instanceof ServerPlayer player
                    && StardustWitchHaloEvents.wearingLifeHalo(player)) {
                LifeHaloSkills.handle(player, payload.action(), payload.recordId());
            }
        });
    }

    public static void send(int action) {
        PacketDistributor.sendToServer(new LifeHaloSkillPayload(action, null));
    }

    public static void sendRevival(UUID recordId) {
        PacketDistributor.sendToServer(new LifeHaloSkillPayload(REVIVE_ECHO, recordId));
    }
}
