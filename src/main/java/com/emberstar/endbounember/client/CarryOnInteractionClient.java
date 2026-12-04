package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.ZombieGirl;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

import java.lang.reflect.Method;

/** 在少女的右键交互包发出之前同步 Carry On 自定义搬运键。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class CarryOnInteractionClient {
    private static boolean initialized;
    private static Method checkForKeybinds;

    private CarryOnInteractionClient() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onUseItem(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null
                || !(minecraft.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof ZombieGirl)
                || !minecraft.player.getMainHandItem().isEmpty()
                || !minecraft.player.getOffhandItem().isEmpty()) {
            return;
        }
        if (!initialized) {
            initialized = true;
            if (ModList.get().isLoaded("carryon")) {
                try {
                    checkForKeybinds = Class.forName("tschipp.carryon.CarryOnCommonClient")
                            .getMethod("checkForKeybinds");
                } catch (ReflectiveOperationException | LinkageError exception) {
                    EndboundEmber.LOGGER.warn("无法提前同步 Carry On 搬运键，保留其默认按键同步", exception);
                }
            }
        }
        if (checkForKeybinds != null) {
            try {
                // 复用原模组的键位判定和网络包，兼容重绑定键与默认潜行键。
                checkForKeybinds.invoke(null);
            } catch (ReflectiveOperationException exception) {
                checkForKeybinds = null;
                EndboundEmber.LOGGER.warn("提前同步 Carry On 搬运键失败，保留其默认按键同步", exception);
            }
        }
    }
}
