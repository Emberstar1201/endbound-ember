package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.ZombieGirl;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class GirlInteractionClient {
    public static final KeyMapping KEY = new KeyMapping("key.endbound_ember.girl_interaction",
            GLFW.GLFW_KEY_G, "key.categories.endbound_ember");
    public static final KeyMapping CHAT_KEY = new KeyMapping("key.endbound_ember.girl_chat",
            GLFW.GLFW_KEY_V, "key.categories.endbound_ember");

    private GirlInteractionClient() {
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(KEY);
        event.register(CHAT_KEY);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        // 两个按键都先消费，避免界面关闭后残留的点击意外重新打开界面。
        boolean openPanel = KEY.consumeClick();
        boolean openChat = CHAT_KEY.consumeClick();
        if (minecraft.screen != null || minecraft.player == null || minecraft.level == null
                || (!openPanel && !openChat)
                || !(minecraft.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof ZombieGirl girl)
                || !girl.isAlive() || !girl.isOwnedBy(minecraft.player)
                || minecraft.player.distanceToSqr(girl) > 36.0D) return;
        minecraft.setScreen(openChat
                ? new AiDialogueScreen(girl.getId())
                : new GirlInteractionScreen(girl.getId()));
    }
}
