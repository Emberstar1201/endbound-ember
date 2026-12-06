package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.ClientMusicPlayer;
import com.emberstar.endbounember.client.HerobrineBossMusicClient;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 服务端同步 Boss 配乐交接状态，并通知客户端开始或恢复专属音乐。 */
public record BossMusicStatePayload(int track) implements CustomPacketPayload {
    public static final int NONE = 0;
    public static final int HEROBRINE = 1;
    public static final int ANAHITA = 2;
    public static final Type<BossMusicStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "boss_music_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BossMusicStatePayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, BossMusicStatePayload::track, BossMusicStatePayload::new);

    @Override
    public Type<BossMusicStatePayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE, STREAM_CODEC, BossMusicStatePayload::handle);
    }

    private static void handle(BossMusicStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (payload.track() == NONE) {
                HerobrineBossMusicClient.pause();
                ClientMusicPlayer.setBossMusicActive(false);
            } else {
                ClientMusicPlayer.setBossMusicActive(true);
                HerobrineBossMusicClient.startOrResume(payload.track());
            }
        });
    }
}
