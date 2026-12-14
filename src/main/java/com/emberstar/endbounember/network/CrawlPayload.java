package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.CrawlKeyClient;
import com.emberstar.endbounember.world.Crawling;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 客户端发送开关请求，服务端回传实际接受的开关状态。 */
public record CrawlPayload(boolean enabled) implements CustomPacketPayload {
    public static final Type<CrawlPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "crawl_toggle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CrawlPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, CrawlPayload::enabled, CrawlPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playBidirectional(TYPE, STREAM_CODEC, (payload, context) -> {
            if (context.flow().isServerbound()) {
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) Crawling.request(player, payload.enabled());
                });
            } else {
                context.enqueueWork(() -> CrawlKeyClient.applyServerState(payload.enabled()));
            }
        });
    }
}
