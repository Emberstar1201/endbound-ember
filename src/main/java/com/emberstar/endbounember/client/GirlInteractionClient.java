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
    /** 与少女对话（V 键）。原 G 键互动面板已并入少女背包页签，不再单独占用按键。 */
    public static final KeyMapping CHAT_KEY = new KeyMapping("key.endbound_ember.girl_chat",
            GLFW.GLFW_KEY_V, "key.categories.endbound_ember");

    private GirlInteractionClient() {
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(CHAT_KEY);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        // 先消费点击，避免界面关闭后残留的点击意外重新打开界面。
        boolean openChat = CHAT_KEY.consumeClick();
        if (minecraft.screen != null || minecraft.player == null || minecraft.level == null
                || !openChat
                || !(minecraft.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof ZombieGirl girl)
                || !girl.isAlive() || !girl.isOwnedBy(minecraft.player)
                || minecraft.player.distanceToSqr(girl) > 36.0D) return;
        minecraft.setScreen(new AiDialogueScreen(girl.getId()));
    }
}
