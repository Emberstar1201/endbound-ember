package com.emberstar.endbounember.network;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.IlluminationSonnetScreen;
import com.emberstar.endbounember.compat.IlluminationSonnetRules;
import com.emberstar.endbounember.item.IlluminationSonnetItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 启示录·十四行诗的编辑请求和服务端规则快照。 */
public final class IlluminationSonnetPayload {
    public record Trait(ResourceLocation id, String translationKey, boolean suppressed) {
        private static final StreamCodec<FriendlyByteBuf, Trait> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Trait::id,
                ByteBufCodecs.STRING_UTF8, Trait::translationKey,
                ByteBufCodecs.BOOL, Trait::suppressed, Trait::new);
    }

    public record Snapshot(boolean open, boolean available, boolean holding, boolean editable,
            long revision, int cap, List<Trait> traits) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(id("illumination_sonnet_state"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> CODEC = StreamCodec.of(
                (buffer, packet) -> {
                    buffer.writeBoolean(packet.open());
                    buffer.writeBoolean(packet.available());
                    buffer.writeBoolean(packet.holding());
                    buffer.writeBoolean(packet.editable());
                    buffer.writeVarLong(packet.revision());
                    buffer.writeVarInt(packet.cap());
                    buffer.writeCollection(packet.traits(), Trait.CODEC::encode);
                },
                buffer -> new Snapshot(buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                        buffer.readBoolean(), buffer.readVarLong(), buffer.readVarInt(), buffer.readList(Trait.CODEC::decode)));

        public Snapshot {
            traits = List.copyOf(traits);
        }

        @Override public Type<Snapshot> type() { return TYPE; }
    }

    public record Edit(long revision, Optional<ResourceLocation> trait, boolean suppress, int cap)
            implements CustomPacketPayload {
        public static final Type<Edit> TYPE = new Type<>(id("illumination_sonnet_edit"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, Edit::revision,
                ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), Edit::trait,
                ByteBufCodecs.BOOL, Edit::suppress,
                ByteBufCodecs.VAR_INT, Edit::cap, Edit::new);

        @Override public Type<Edit> type() { return TYPE; }
    }

    private IlluminationSonnetPayload() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, path);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(Snapshot.TYPE, Snapshot.CODEC, IlluminationSonnetPayload::handleSnapshot);
        registrar.playToServer(Edit.TYPE, Edit.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) applyEdit(player, packet);
        }));
    }

    private static void handleSnapshot(Snapshot packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist == Dist.CLIENT) Client.accept(packet);
        });
    }

    private static final class Client {
        private static void accept(Snapshot packet) {
            IlluminationSonnetScreen.accept(packet);
        }
    }

    public static void open(ServerPlayer player) {
        if (holdsBook(player)) sendSnapshot(player, true);
    }

    private static boolean holdsBook(ServerPlayer player) {
        return IlluminationSonnetItem.isBook(player.getMainHandItem())
                || IlluminationSonnetItem.isBook(player.getOffhandItem());
    }

    private static void applyEdit(ServerPlayer player, Edit packet) {
        if (holdsBook(player) && player.hasPermissions(2) && IlluminationSonnetRules.supported()) {
            var rules = IlluminationSonnetRules.get(player.serverLevel().getServer());
            ResourceLocation trait = packet.trait().orElse(null);
            // 词条操作不能同时改变上限，过期请求只回传最新状态。
            if (packet.revision() == rules.revision() && packet.cap() >= -1 && packet.cap() <= IlluminationSonnetRules.MAX_CAP
                    && (trait == null || packet.cap() == rules.cap()
                            && IlluminationSonnetRules.listTraits().containsKey(trait))) {
                rules.update(trait, packet.suppress(), packet.cap());
            }
        }
        sendSnapshot(player, false);
    }

    private static void sendSnapshot(ServerPlayer player, boolean open) {
        boolean holding = holdsBook(player);
        boolean available = IlluminationSonnetRules.supported();
        if (!holding || !available) {
            PacketDistributor.sendToPlayer(player, new Snapshot(open, available, holding, false, 0, -1, List.of()));
            return;
        }
        var rules = IlluminationSonnetRules.get(player.serverLevel().getServer());
        var suppressed = rules.suppressed();
        List<Trait> traits = IlluminationSonnetRules.listTraits().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new Trait(entry.getKey(), entry.getValue(), suppressed.contains(entry.getKey())))
                .toList();
        PacketDistributor.sendToPlayer(player,
                new Snapshot(open, true, true, player.hasPermissions(2), rules.revision(), rules.cap(), traits));
    }
}
