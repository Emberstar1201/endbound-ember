package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.AnahitaSonnetScreen;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.AnahitaSonnetState;

import net.minecraft.client.Minecraft;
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

/** 劝勉·十四行诗：开战前的选择界面与确认包。 */
public final class AnahitaSonnetPayload {
    public record Open(int entityId) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(id("sonnet_open"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Open::entityId, Open::new);
        @Override public Type<Open> type() { return TYPE; }
    }

    public record Confirm(int entityId, int mask) implements CustomPacketPayload {
        public static final Type<Confirm> TYPE = new Type<>(id("sonnet_confirm"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Confirm> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Confirm::entityId, ByteBufCodecs.VAR_INT, Confirm::mask, Confirm::new);
        @Override public Type<Confirm> type() { return TYPE; }
    }

    private AnahitaSonnetPayload() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, path);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(Open.TYPE, Open.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (FMLEnvironment.dist == Dist.CLIENT) Client.open(packet);
        }));
        registrar.playToServer(Confirm.TYPE, Confirm.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if ((packet.mask() & ~AnahitaSonnetState.ALL_MASK) != 0) return;
            if (Integer.bitCount(packet.mask()) > AnahitaSonnetState.MAX_SELECTED) return;
            if (!(player.level().getEntity(packet.entityId()) instanceof Anahita boss)) return;
            boss.startChallengeFromSonnet(player, packet.mask());
        }));
    }

    private static final class Client {
        private static void open(Open packet) {
            Minecraft.getInstance().setScreen(new AnahitaSonnetScreen(packet.entityId()));
        }
    }

    /** 由圣女在右键时调用，打开选择界面。 */
    public static void open(ServerPlayer player, Anahita boss) {
        PacketDistributor.sendToPlayer(player, new Open(boss.getId()));
    }
}
