package com.emberstar.endbounember.network;

import com.emberstar.endbounember.client.MeteorClient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One transient world-space streak; nearby observers receive the same position and motion. */
public record MeteorPayload(double x, double y, double z, double vx, double vy, double vz,
                            long appearanceSeed, long startsAt) implements CustomPacketPayload {
    public static final Type<MeteorPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("endbound_ember", "meteor"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MeteorPayload> CODEC = new StreamCodec<>() {
        public MeteorPayload decode(RegistryFriendlyByteBuf b) {
            return new MeteorPayload(b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readLong(), b.readLong());
        }
        public void encode(RegistryFriendlyByteBuf b, MeteorPayload p) {
            b.writeDouble(p.x); b.writeDouble(p.y); b.writeDouble(p.z);
            b.writeDouble(p.vx); b.writeDouble(p.vy); b.writeDouble(p.vz);
            b.writeLong(p.appearanceSeed); b.writeLong(p.startsAt);
        }
    };
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE, CODEC, (packet, context) -> context.enqueueWork(() -> MeteorClient.receive(packet)));
    }
}
