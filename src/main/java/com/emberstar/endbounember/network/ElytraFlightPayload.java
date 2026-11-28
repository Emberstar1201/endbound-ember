package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.ElytraSlotUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 客户端使用饰品鞘翅尝试起飞时发送的空包；是否起飞完全由服务端复核。 */
public record ElytraFlightPayload() implements CustomPacketPayload {
    public static final Type<ElytraFlightPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "elytra_flight"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ElytraFlightPayload> STREAM_CODEC =
            StreamCodec.unit(new ElytraFlightPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, ElytraFlightPayload::handle);
    }

    private static void handle(ElytraFlightPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            // 先清除客户端预测留下的飞行标记，再以服务端保存的装备与状态重新判断。
            // 即使网络包被伪造，没有可用鞘翅、正在地面、水中或带有飘浮效果时也不能起飞。
            player.stopFallFlying();
            if (ElytraSlotUtil.canStartFallFlying(player)) {
                player.startFallFlying();
            }
        });
    }
}
