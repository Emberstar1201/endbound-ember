package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.TalentWebPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class TalentWebClient {
    private static final KeyMapping OPEN_KEY = new KeyMapping("key.endbound_ember.talent_web",
            GLFW.GLFW_KEY_Y, "key.categories.endbound_ember");

    private TalentWebClient() {
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_KEY);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (OPEN_KEY.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                minecraft.setScreen(new TalentWebScreen());
                PacketDistributor.sendToServer(new TalentWebPayload.Request(TalentWebPayload.ACTION_QUERY, 0));
            }
        }
    }

    public static void sync(long unlocked, int current, int count, long[] schemes, int points) {
        if (Minecraft.getInstance().screen instanceof TalentWebScreen screen) {
            screen.sync(unlocked, current, count, schemes, points);
        }
    }
}
