package com.emberstar.endbounember.client;

import java.util.List;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.LifeHaloStatePayload;
import com.emberstar.endbounember.network.LifeHaloStatePayload.EchoEntry;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** 生命光环客户端状态入口；技能冷却不再占用 HUD，只用聊天栏提示就绪。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class LifeHaloSkillHud {
    private static volatile List<EchoEntry> echoes = List.of();

    private LifeHaloSkillHud() {
    }

    public static void apply(LifeHaloStatePayload payload) {
        if (payload.kind() == LifeHaloStatePayload.ECHOES) {
            echoes = payload.echoes().stream().limit(100).toList();
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) minecraft.setScreen(new LifeHaloEchoesScreen(echoes));
        }
    }

    public static List<EchoEntry> echoes() {
        return echoes;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        echoes = List.of();
    }
}
