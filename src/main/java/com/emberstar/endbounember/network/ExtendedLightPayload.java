package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.PenetratingLight;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.DataLayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public record ExtendedLightPayload(long section, byte[] data) implements CustomPacketPayload {
    public static final Type<ExtendedLightPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "extended_light"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ExtendedLightPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, ExtendedLightPayload::section,
            ByteBufCodecs.byteArray(DataLayer.SIZE), ExtendedLightPayload::data,
            ExtendedLightPayload::new);

    @Override
    public Type<ExtendedLightPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) -> Client.apply(payload, context.player()));
    }

    private static final class Client {
        private static void apply(ExtendedLightPayload payload, Player player) {
            if (player.level() instanceof ClientLevel level
                    && (payload.data.length == DataLayer.SIZE || payload.data.length == 0)) {
                level.queueLightUpdate(() -> {
                    SectionPos pos = SectionPos.of(payload.section);
                    if (level.getChunkSource().getChunkForLighting(pos.x(), pos.z()) != null) {
                        PenetratingLight.from(level.getLightEngine()).receiveLayer(payload.section, payload.data);
                        level.setSectionDirtyWithNeighbors(pos.x(), pos.y(), pos.z());
                    }
                });
            }
        }
    }

    @SubscribeEvent
    public static void onChunkSent(ChunkWatchEvent.Sent event) {
        PenetratingLight light = PenetratingLight.from(event.getLevel().getLightEngine());
        for (int y = event.getLevel().getMinSection(); y < event.getLevel().getMaxSection(); y++) {
            long section = SectionPos.asLong(event.getPos().x, y, event.getPos().z);
            DataLayer data = light.getLayer(section);
            if (data != null) {
                PacketDistributor.sendToPlayer(event.getPlayer(), new ExtendedLightPayload(section, data.getData()));
            }
        }
    }
}
