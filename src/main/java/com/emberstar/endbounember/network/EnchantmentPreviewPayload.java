package com.emberstar.endbounember.network;

import java.util.ArrayList;
import java.util.List;

import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端算好的附魔台三档结果，用来在界面上直接显示“这一档会附出什么”。
 * <p>只包含结果本身，不参与任何附魔逻辑；客户端仅做展示。</p>
 */
public record EnchantmentPreviewPayload(int containerId, long revision, List<List<Entry>> rows,
        List<Integer> directions, List<Integer> refreshRemaining) implements CustomPacketPayload {
    /** 单个附魔及其等级 */
    public record Entry(ResourceLocation enchantment, int level) {
    }

    public static final Type<EnchantmentPreviewPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "enchant_preview"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EnchantmentPreviewPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.containerId);
                buffer.writeVarLong(payload.revision);
                for (int row = 0; row < 3; row++) {
                    buffer.writeVarInt(payload.directions.get(row));
                    buffer.writeVarInt(payload.refreshRemaining.get(row));
                    List<Entry> entries = payload.rows.get(row);
                    buffer.writeByte(entries.size());
                    for (Entry entry : entries) {
                        buffer.writeResourceLocation(entry.enchantment);
                        buffer.writeVarInt(entry.level);
                    }
                }
            },
            buffer -> {
                int containerId = buffer.readVarInt();
                long revision = buffer.readVarLong();
                List<Integer> directions = new ArrayList<>(3);
                List<Integer> remaining = new ArrayList<>(3);
                List<List<Entry>> rows = new ArrayList<>(3);
                for (int row = 0; row < 3; row++) {
                    directions.add(buffer.readVarInt());
                    remaining.add(buffer.readVarInt());
                    int size = buffer.readUnsignedByte();
                    List<Entry> entries = new ArrayList<>(size);
                    for (int i = 0; i < size; i++) {
                        entries.add(new Entry(buffer.readResourceLocation(), buffer.readVarInt()));
                    }
                    rows.add(List.copyOf(entries));
                }
                return new EnchantmentPreviewPayload(containerId, revision, List.copyOf(rows),
                        List.copyOf(directions), List.copyOf(remaining));
            });

    /** 三档都没有结果时使用的空数据 */
    public static EnchantmentPreviewPayload empty(int containerId) {
        return new EnchantmentPreviewPayload(containerId, -1L, List.of(List.of(), List.of(), List.of()),
                List.of(0, 0, 0), List.of(0, 0, 0));
    }

    public static void send(net.minecraft.server.level.ServerPlayer player, EnchantmentPreviewPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, EnchantmentPreviewPayload::handle);
    }

    public static void handle(EnchantmentPreviewPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> EnchantmentPreviewClientCache.accept(payload));
    }
}
