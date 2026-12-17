package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.TalentWebClient;
import com.emberstar.endbounember.item.TalentWeb;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class TalentWebPayload {
    public static final int ACTION_QUERY = 0;
    public static final int ACTION_UNLOCK = 1;
    public static final int ACTION_RESET = 2;
    public static final int ACTION_CREATE = 3;
    public static final int ACTION_SWITCH = 4;

    private TalentWebPayload() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToServer(Request.TYPE, Request.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        handleRequest(player, payload);
                        context.reply(state(player));
                    }
                })
                .playToClient(State.TYPE, State.CODEC, (payload, context) -> context.enqueueWork(() ->
                        TalentWebClient.sync(payload.unlocked(), payload.current(), payload.count(),
                                payload.schemes(), payload.points())));
    }

    private static void handleRequest(ServerPlayer player, Request payload) {
        switch (payload.action()) {
            case ACTION_UNLOCK -> TalentWeb.unlock(player, payload.value());
            case ACTION_RESET -> TalentWeb.reset(player);
            case ACTION_CREATE -> TalentWeb.createScheme(player);
            case ACTION_SWITCH -> TalentWeb.switchScheme(player, payload.value());
            default -> {
                // ACTION_QUERY 只需要返回当前状态。
            }
        }
    }

    private static State state(ServerPlayer player) {
        return new State(TalentWeb.unlocked(player), TalentWeb.current(player),
                TalentWeb.count(player), TalentWeb.schemes(player), TalentWeb.points(player));
    }

    public record Request(int action, int value) implements CustomPacketPayload {
        private static final Type<Request> TYPE = new Type<Request>(
                ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "talent_web_request"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Request::action,
                ByteBufCodecs.VAR_INT, Request::value,
                Request::new);

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    private record State(long unlocked, int current, int count, long[] schemes, int points) implements CustomPacketPayload {
        private static final Type<State> TYPE = new Type<State>(
                ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "talent_web_state"));
        private static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of(
                (buf, state) -> {
                    buf.writeLong(state.unlocked());
                    buf.writeVarInt(state.current());
                    buf.writeVarInt(state.count());
                    for (int i = 0; i < state.count(); i++) buf.writeLong(state.schemes()[i]);
                    buf.writeVarInt(state.points());
                },
                buf -> {
                    long unlocked = buf.readLong();
                    int current = buf.readVarInt();
                    int count = buf.readVarInt();
                    long[] schemes = new long[TalentWeb.MAX_SCHEMES];
                    for (int i = 0; i < count; i++) schemes[i] = buf.readLong();
                    int points = buf.readVarInt();
                    return new State(unlocked, current, count, schemes, points);
                });

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }
}
