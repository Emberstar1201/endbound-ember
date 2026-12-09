package com.emberstar.endbounember.network;

import java.util.List;
import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端：同步少女背包符号提供的词条显示。
 * <p>只用于客户端名称牌、Jade 等界面的展示，不写入上游原生的词条数据。
 */
public record CompanionTraitDisplayPayload(int entityId, UUID uuid, List<Line> lines) implements CustomPacketPayload {
    /** 词条描述键、等级与颜色，客户端据此还原与上游一致的一行文本。 */
    public record Line(String key, int rank, int color) {
        private static final StreamCodec<FriendlyByteBuf, Line> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Line::key,
                ByteBufCodecs.VAR_INT, Line::rank,
                ByteBufCodecs.VAR_INT, Line::color, Line::new);
    }

    public static final Type<CompanionTraitDisplayPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "companion_trait_display"));

    private static final StreamCodec<RegistryFriendlyByteBuf, CompanionTraitDisplayPayload> CODEC = StreamCodec.of(
            (buffer, packet) -> {
                buffer.writeVarInt(packet.entityId());
                UUIDUtil.STREAM_CODEC.encode(buffer, packet.uuid());
                buffer.writeCollection(packet.lines(), Line.CODEC::encode);
            },
            buffer -> new CompanionTraitDisplayPayload(buffer.readVarInt(),
                    UUIDUtil.STREAM_CODEC.decode(buffer), buffer.readList(Line.CODEC::decode)));

    public CompanionTraitDisplayPayload {
        lines = List.copyOf(lines);
    }

    @Override
    public Type<CompanionTraitDisplayPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, CompanionTraitDisplayPayload::handle);
    }

    public static void handle(CompanionTraitDisplayPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            Entity entity = context.player().level().getEntity(packet.entityId());
            if (entity instanceof LivingEntity living && living.getUUID().equals(packet.uuid())) {
                L2SonnetHooks.acceptClientDisplay(living, packet.lines());
            }
        });
    }
}
