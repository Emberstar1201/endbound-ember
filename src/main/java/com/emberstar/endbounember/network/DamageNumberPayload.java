package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.HurtNumberDisplay;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端把最终生效的伤害结果发给客户端，由客户端渲染飘字。
 * 不直接用位置向量（不同 tick 目标可能已经移动），只传实体 ID。
 */
public record DamageNumberPayload(int targetId, float amount, int flags) implements CustomPacketPayload {
    public static final Type<DamageNumberPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "damage_number"));

    /** 伤害类型位标记，用来决定颜色与特效。 */
    public static final int FLAG_CRIT = 1 << 0;
    public static final int FLAG_HEAL = 1 << 1;
    public static final int FLAG_ENVIRONMENT = 1 << 2;

    public static final StreamCodec<RegistryFriendlyByteBuf, DamageNumberPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, value) -> {
                buffer.writeVarInt(value.targetId);
                buffer.writeFloat(value.amount);
                buffer.writeVarInt(value.flags);
            },
            buffer -> new DamageNumberPayload(buffer.readVarInt(), buffer.readFloat(), buffer.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, DamageNumberPayload::handle);
    }

    public static void handle(DamageNumberPayload packet, IPayloadContext context) {
        // NeoForge 21.1.262 的默认网络处理器已在主线程执行。
        HurtNumberDisplay.spawn(packet);
    }
}
