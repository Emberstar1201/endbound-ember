package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.FreeWillLawClient;
import com.emberstar.endbounember.item.FreeWillSwordLaws;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class FreeWillLawPayload {
    public static final int OPEN = -1;

    private FreeWillLawPayload() {}

    public record Request(int law) implements CustomPacketPayload {
        private static final Type<Request> TYPE = new Type<>(EndboundEmber.id("free_will_law_request"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Request::law, Request::new);
        @Override public Type<Request> type() { return TYPE; }
    }

    public record OpenWheel(int law) implements CustomPacketPayload {
        private static final Type<OpenWheel> TYPE = new Type<>(EndboundEmber.id("free_will_law_wheel"));
        private static final StreamCodec<RegistryFriendlyByteBuf, OpenWheel> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, OpenWheel::law, OpenWheel::new);
        @Override public Type<OpenWheel> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Request.TYPE, Request.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !FreeWillSwordLaws.available(player)) return;
            if (packet.law() == OPEN) PacketDistributor.sendToPlayer(player, new OpenWheel(FreeWillSwordLaws.law(player)));
            else FreeWillSwordLaws.select(player, packet.law());
        }));
        registrar.playToClient(OpenWheel.TYPE, OpenWheel.CODEC,
                (packet, context) -> context.enqueueWork(() -> FreeWillLawClient.open(packet.law())));
    }
}
