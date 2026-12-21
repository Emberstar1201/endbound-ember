package com.emberstar.endbounember.network;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.StardustHaloSkills;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 客户端只请求施放，准星落点由服务端根据玩家视线计算。 */
public record StardustHaloSkillPayload() implements CustomPacketPayload {

    public static final Type<StardustHaloSkillPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "stardust_halo_skill"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StardustHaloSkillPayload> STREAM_CODEC =
            StreamCodec.unit(new StardustHaloSkillPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, StardustHaloSkillPayload::handle);
    }

    public static void handle(StardustHaloSkillPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StardustHaloSkills.cast(player);
            }
        });
    }
}
