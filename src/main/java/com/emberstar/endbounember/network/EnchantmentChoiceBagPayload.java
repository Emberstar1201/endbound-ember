package com.emberstar.endbounember.network;

import java.util.ArrayList;
import java.util.List;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.enchantment.DawnEnchantment;
import com.emberstar.endbounember.item.EnchantmentChoiceBagItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class EnchantmentChoiceBagPayload {
    public record Open(boolean offhand) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(id("enchantment_bag_open"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Open::offhand, Open::new);
        @Override public Type<Open> type() { return TYPE; }
    }

    public record Choice(ResourceLocation id, int level) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Choice::id, ByteBufCodecs.VAR_INT, Choice::level, Choice::new);
    }

    public record Confirm(boolean offhand, List<Choice> choices) implements CustomPacketPayload {
        public static final Type<Confirm> TYPE = new Type<>(id("enchantment_bag_confirm"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Confirm> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Confirm::offhand,
                Choice.CODEC.apply(ByteBufCodecs.list(EnchantmentChoiceBagItem.BOOK_COUNT)), Confirm::choices,
                Confirm::new);
        public Confirm { choices = List.copyOf(choices); }
        @Override public Type<Confirm> type() { return TYPE; }
    }

    private EnchantmentChoiceBagPayload() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, path);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(Open.TYPE, Open.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (FMLEnvironment.dist == Dist.CLIENT) Client.open(packet);
        }));
        registrar.playToServer(Confirm.TYPE, Confirm.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) redeem(player, packet);
        }));
    }

    public static void open(ServerPlayer player, InteractionHand hand) {
        PacketDistributor.sendToPlayer(player, new Open(hand == InteractionHand.OFF_HAND));
    }

    private static void fail(ServerPlayer player, String reason) {
        player.displayClientMessage(Component.translatable("message.endbound_ember.enchantment_bag." + reason), false);
    }

    private static void redeem(ServerPlayer player, Confirm packet) {
        InteractionHand hand = packet.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack bag = player.getItemInHand(hand);
        if (!player.isAlive() || player.isSpectator() || !bag.is(EndboundEmber.ENCHANTMENT_CHOICE_BAG.get())) {
            fail(player, "no_bag");
            return;
        }
        if (packet.choices().size() != EnchantmentChoiceBagItem.BOOK_COUNT) {
            fail(player, "invalid");
            return;
        }
        var registry = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        List<ItemStack> books = new ArrayList<>(EnchantmentChoiceBagItem.BOOK_COUNT);
        for (Choice choice : packet.choices()) {
            var holder = registry.getHolder(choice.id()).orElse(null);
            if (holder == null || !EnchantmentChoiceBagItem.isAllowed(choice.id()) || choice.level() < 1
                    || choice.level() > EnchantmentChoiceBagItem.maxLevel(choice.id(), holder.value())) {
                fail(player, "invalid");
                return;
            }
            ItemStack book;
            if (choice.id().equals(DawnEnchantment.KEY.location())) {
                book = DawnEnchantment.createEnchantedBook(player, choice.level());
            } else {
                book = new ItemStack(Items.ENCHANTED_BOOK);
                book.enchant(holder, choice.level());
            }
            books.add(book);
        }
        var inventory = player.getInventory();
        List<Integer> emptySlots = new ArrayList<>();
        for (int slot = 0; slot < inventory.items.size(); slot++) {
            if (inventory.getItem(slot).isEmpty()) emptySlots.add(slot);
        }
        // 副手并非主背包槽位，不能用于存放本次发放的书。
        if (hand == InteractionHand.MAIN_HAND && bag.getCount() == 1) emptySlots.add(inventory.selected);
        if (emptySlots.size() < EnchantmentChoiceBagItem.BOOK_COUNT) {
            fail(player, "space");
            return;
        }
        // 所有校验均完成后才修改背包；不走可能只插入一部分的 Inventory.add。
        bag.shrink(1);
        for (int i = 0; i < books.size(); i++) inventory.setItem(emptySlots.get(i), books.get(i));
        inventory.setChanged();
        player.containerMenu.broadcastChanges();
        player.displayClientMessage(Component.translatable("message.endbound_ember.enchantment_bag.success"), false);
    }

    /** 客户端符号仅存在于此延迟加载的内部类，专用服务器处理器不引用 Screen。 */
    private static final class Client {
        private static void open(Open packet) {
            net.minecraft.client.Minecraft.getInstance().setScreen(
                    new com.emberstar.endbounember.client.EnchantmentChoiceBagScreen(packet.offhand()));
        }
    }
}
