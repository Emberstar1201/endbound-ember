package com.emberstar.endbounember.client;

import org.lwjgl.glfw.GLFW;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.FlywheelDashPayload;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * 客户端按键：钢筋铁骨冲刺。
 *
 * <p>按键注册（MOD 总线）与游戏 tick 监听（GAME 总线）都由类注解自动分流。</p>
 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class FlywheelDashClient {
    /** 26.1 起按键必须归属一个按键分类。 */
    public static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(EndboundEmber.MODID, "main"));
    public static final KeyMapping KEY =
            new KeyMapping("key.endbound_ember.flywheel_dash", GLFW.GLFW_KEY_R, CATEGORY);

    private FlywheelDashClient() {
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(KEY);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.player == null) return;
        while (KEY.consumeClick()) {
            ClientPacketDistributor.sendToServer(new FlywheelDashPayload());
        }
    }
}
