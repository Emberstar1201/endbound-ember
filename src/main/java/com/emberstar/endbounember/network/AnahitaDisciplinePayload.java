package com.emberstar.endbounember.network;

import java.util.Map;
import java.util.WeakHashMap;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.AnahitaDisciplineClient;
import com.emberstar.endbounember.item.AnahitaDisciplineEvents;
import com.emberstar.endbounember.item.AnahitaFirstlightLiddellItem;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class AnahitaDisciplinePayload {
    private static final String CLIENT_MASK = "EndboundEmberAnahitaDisciplineMask";
    private static final Map<ServerPlayer, Session> EDITING = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> SENT = new WeakHashMap<>();
    private static int nextToken;

    private record Session(int token, ItemStack stack) {}

    public record Request(int token, int mask) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(id("discipline_request"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Request::token, ByteBufCodecs.VAR_INT, Request::mask, Request::new);
        @Override public Type<Request> type() { return TYPE; }
    }

    public record State(int entityId, java.util.UUID uuid, int token, int mask) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(id("discipline_state"));
        private static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, State::entityId, net.minecraft.core.UUIDUtil.STREAM_CODEC, State::uuid,
                ByteBufCodecs.VAR_INT, State::token, ByteBufCodecs.VAR_INT, State::mask, State::new);
        @Override public Type<State> type() { return TYPE; }
    }

    private AnahitaDisciplinePayload() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, path);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Request.TYPE, Request.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (packet.token() == -1 && packet.mask() == 0) {
                open(player);
                return;
            }
            Session session = EDITING.get(player);
            if (session == null || session.token() != packet.token()) return;
            EDITING.remove(player);
            if (!player.isAlive() || session.stack() != AnahitaFirstlightLiddellItem.disciplineAmulet(player)
                    || (packet.mask() & ~AnahitaFirstlightLiddellItem.ALL_DISCIPLINES) != 0) return;
            AnahitaFirstlightLiddellItem.setDisciplines(session.stack(), packet.mask());
            AnahitaDisciplineEvents.refresh(player);
            broadcast(player);
        }));
        registrar.playToClient(State.TYPE, State.CODEC, (packet, context) -> context.enqueueWork(() -> {
            Player local = context.player();
            var target = local.getId() == packet.entityId() ? local : local.level().getEntity(packet.entityId());
            if (!(target instanceof Player player) || !player.getUUID().equals(packet.uuid())) return;
            player.getPersistentData().putInt(CLIENT_MASK, packet.mask());
            if (packet.token() >= 0 && player == local) AnahitaDisciplineClient.open(packet.token(), packet.mask());
        }));
    }

    public static void open(ServerPlayer player) {
        ItemStack stack = AnahitaFirstlightLiddellItem.disciplineAmulet(player);
        if (!player.isAlive() || stack.isEmpty()) return;
        int token = nextToken++ & Integer.MAX_VALUE;
        EDITING.put(player, new Session(token, stack));
        PacketDistributor.sendToPlayer(player, state(player, token));
    }

    public static int clientMask(Player player) {
        return player.getPersistentData().getInt(CLIENT_MASK);
    }

    private static State state(ServerPlayer player, int token) {
        return new State(player.getId(), player.getUUID(), token, AnahitaFirstlightLiddellItem.activeDisciplineMask(player));
    }

    private static void broadcast(ServerPlayer player) {
        State packet = state(player, -1);
        SENT.put(player, packet.mask());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, packet);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Session session = EDITING.get(player);
        if (session != null && (!player.isAlive() || session.stack() != AnahitaFirstlightLiddellItem.disciplineAmulet(player))) {
            EDITING.remove(player);
        }
        int mask = AnahitaFirstlightLiddellItem.activeDisciplineMask(player);
        if (SENT.getOrDefault(player, -1) != mask) broadcast(player);
    }

    @SubscribeEvent
    public static void track(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer watcher && event.getTarget() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(watcher, state(player, -1));
        }
    }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EDITING.remove(player);
            SENT.remove(player);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EDITING.remove(player);
            SENT.remove(player);
        }
    }
}
