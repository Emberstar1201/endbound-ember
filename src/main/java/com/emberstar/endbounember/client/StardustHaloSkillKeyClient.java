package com.emberstar.endbounember.client;

import org.lwjgl.glfw.GLFW;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.StardustHaloSkillPayload;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 星尘光环主动技能「万象归零」的按键入口，默认小键盘 4。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class StardustHaloSkillKeyClient {

    public static final KeyMapping VOID_ZONE_KEY = new KeyMapping(
            "key.endbound_ember.stardust_halo_void_zone", GLFW.GLFW_KEY_KP_4, "key.categories.endbound_ember");

    private StardustHaloSkillKeyClient() {
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(VOID_ZONE_KEY);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.player == null) return;
        while (VOID_ZONE_KEY.consumeClick()) {
            PacketDistributor.sendToServer(new StardustHaloSkillPayload());
        }
    }
}
