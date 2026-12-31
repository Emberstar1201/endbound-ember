package com.emberstar.endbounember.network;

import com.emberstar.endbounember.client.LunarClient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record LunarStatePayload(String event, long day) implements CustomPacketPayload {
    public static final Type<LunarStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("endbound_ember", "lunar_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LunarStatePayload> CODEC = new StreamCodec<>() {
        public LunarStatePayload decode(RegistryFriendlyByteBuf buffer) { return new LunarStatePayload(buffer.readUtf(16), buffer.readLong()); }
        public void encode(RegistryFriendlyByteBuf buffer, LunarStatePayload value) { buffer.writeUtf(value.event, 16); buffer.writeLong(value.day); }
    };
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) ->
                context.enqueueWork(() -> LunarClient.receive(packet.event, packet.day)));
    }
}
