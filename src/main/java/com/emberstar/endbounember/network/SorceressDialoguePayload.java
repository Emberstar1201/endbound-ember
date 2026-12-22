package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.SorceressDialogueScreen;
import com.emberstar.endbounember.world.SorceressDialogue;

import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.List;

/** 星尘魔女对话：服务端下发界面状态，客户端回传选项动作与失效提示。 */
public final class SorceressDialoguePayload {
    public record Option(Component label, int action) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Option> CODEC =
                StreamCodec.composite(
                        ComponentSerialization.STREAM_CODEC, Option::label,
                        ByteBufCodecs.VAR_INT, Option::action,
                        Option::new);
    }

    public record State(String token, int question, List<Component> lines, List<Option> options)
            implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(id("sorceress_state"));
        private static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, State::token,
                        ByteBufCodecs.VAR_INT, State::question,
                        ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(32)), State::lines,
                        Option.CODEC.apply(ByteBufCodecs.list(16)), State::options,
                        State::new);

        public State {
            lines = List.copyOf(lines);
            options = List.copyOf(options);
        }

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    public record Action(String token, int question, int action) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(id("sorceress_action"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, Action::token,
                        ByteBufCodecs.VAR_INT, Action::question,
                        ByteBufCodecs.VAR_INT, Action::action,
                        Action::new);

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }

    public record Notice(String token, Component message) implements CustomPacketPayload {
        public static final Type<Notice> TYPE = new Type<>(id("sorceress_notice"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Notice> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.STRING_UTF8, Notice::token,
                        ComponentSerialization.STREAM_CODEC, Notice::message,
                        Notice::new);

        @Override
        public Type<Notice> type() {
            return TYPE;
        }
    }

    private SorceressDialoguePayload() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, path);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(State.TYPE, State.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (FMLEnvironment.dist == Dist.CLIENT) Client.open(packet);
        }));
        registrar.playToClient(Notice.TYPE, Notice.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (FMLEnvironment.dist == Dist.CLIENT) Client.notice(packet);
        }));
        registrar.playToServer(Action.TYPE, Action.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            SorceressDialogue.handleAction(player, packet.token(), packet.question(), packet.action());
        }));
    }

    /** 服务端打开或替换对话界面。 */
    public static void send(ServerPlayer player, String token, int question,
                            List<Component> lines, List<Option> options) {
        PacketDistributor.sendToPlayer(player, new State(token, question, lines, options));
    }

    /** 服务端提示失效选项；若界面仍停留在同一令牌则就地显示。 */
    public static void notice(ServerPlayer player, String token, Component message) {
        PacketDistributor.sendToPlayer(player, new Notice(token, message));
    }

    private static final class Client {
        private static void open(State packet) {
            Minecraft.getInstance().setScreen(new SorceressDialogueScreen(packet));
        }

        private static void notice(Notice packet) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof SorceressDialogueScreen screen && screen.accepts(packet.token())) {
                screen.showNotice(packet.message());
            } else if (minecraft.player != null) {
                minecraft.player.displayClientMessage(packet.message(), false);
            }
        }
    }
}
