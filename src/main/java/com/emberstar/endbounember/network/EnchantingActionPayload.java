package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.enchantment.EnchantingMenuState;
import com.emberstar.endbounember.enchantment.EnchantingTableRules.Direction;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EnchantingActionPayload(int containerId, long revision, int row, int action) implements CustomPacketPayload {
    public static final int REFRESH = 0;
    public static final int CHANGE_DIRECTION = 1;
    public static final int ENCHANT = 2;
    public static final Type<EnchantingActionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "enchanting_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EnchantingActionPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, EnchantingActionPayload::containerId,
                    ByteBufCodecs.VAR_LONG, EnchantingActionPayload::revision,
                    ByteBufCodecs.VAR_INT, EnchantingActionPayload::row,
                    ByteBufCodecs.VAR_INT, EnchantingActionPayload::action, EnchantingActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void send(int containerId, long revision, int row, int action) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new EnchantingActionPayload(containerId, revision, row, action));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, EnchantingActionPayload::handle);
    }

    private static void handle(EnchantingActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)
                    || !(player.containerMenu instanceof EnchantmentMenu menu)
                    || menu.containerId != payload.containerId() || payload.row() < 0 || payload.row() >= 3) return;
            EnchantingMenuState state = EnchantingMenuState.get(player);
            if (state == null) return;
            EnchantingMenuState.Candidates snapshot = state.get(payload.row());
            if (snapshot == null || state.revision() != payload.revision()) return;
            if (payload.action() == REFRESH) state.consume(payload.row(), payload.revision());
            else if (payload.action() == CHANGE_DIRECTION) {
                Direction[] directions = Direction.values();
                state.update(payload.row(), payload.revision(),
                        directions[(snapshot.direction().ordinal() + 1) % directions.length]);
            } else if (payload.action() == ENCHANT) {
                state.enchant(payload.row(), payload.revision());
            }
        });
    }
}
