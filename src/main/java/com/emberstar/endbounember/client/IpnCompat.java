package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.List;

/**
 * Inventory Profiles Next（可选模组）的少女背包界面适配。
 * 全部通过反射接入，未安装 IPN 时不会加载任何 IPN 类，也不引入硬依赖。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class IpnCompat {
    private static final String IPN_MOD_ID = "inventoryprofilesnext";
    private static final String HINTS_MANAGER = "org.anti_ad.mc.ipnext.integration.HintsManagerNG";
    private static final String IPN_BUTTON = "org.anti_ad.mc.ipn.api.IPNButton";
    private static final String INSERT_WIDGET_HANDLER = "org.anti_ad.mc.ipnext.gui.inject.InsertWidgetHandler";
    private static final String CONTAINER_SCREEN_EVENT_HANDLER = "org.anti_ad.mc.ipnext.gui.inject.ContainerScreenEventHandler";
    // 「全部移动到容器」默认锚定在右上排序按钮下方，与原版 GUI 高度 251 对应：y = 251 - (85 + 136) - 10 = 20
    private static final int MOVE_ALL_BOTTOM = 136;
    // 默认 x 为 159，向右偏移 12 后与顶部排序按钮列对齐到 x = 147
    private static final int MOVE_ALL_HORIZONTAL_OFFSET = 12;
    private static boolean warned;

    private IpnCompat() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!ModList.get().isLoaded(IPN_MOD_ID)) return;
        Screen screen = event.getScreen();
        if (!(screen instanceof ModClientEvents.CompanionScreen companionScreen)) return;
        try {
            if (!companionScreen.isInventoryPage()) {
                // 跟随/配置页没有可用槽位，直接清除 IPN 刚注入的按钮，避免误触和遮挡
                hideIpnWidgets();
                return;
            }
            configureMoveAllButton(screen.getClass());
        } catch (ReflectiveOperationException | RuntimeException exception) {
            if (!warned) {
                warned = true;
                EndboundEmber.LOGGER.warn("Failed to adapt Inventory Profiles Next for the companion inventory screen", exception);
            }
        }
    }

    /** 将「全部移动到容器」按钮从玩家物品栏右侧挪到右上排序按钮下方。 */
    private static void configureMoveAllButton(Class<?> screenClass) throws ReflectiveOperationException {
        Class<?> managerClass = Class.forName(HINTS_MANAGER);
        Object manager = managerClass.getField("INSTANCE").get(null);
        Object hintData = managerClass.getMethod("getHints", Class.class).invoke(manager, screenClass);

        Class<?> buttonClass = Class.forName(IPN_BUTTON);
        Object moveToContainer = null;
        for (Object constant : buttonClass.getEnumConstants()) {
            if (((Enum<?>) constant).name().equals("MOVE_TO_CONTAINER")) {
                moveToContainer = constant;
                break;
            }
        }
        if (moveToContainer == null) return;

        Object positionHint = hintData.getClass().getMethod("hintFor", buttonClass).invoke(hintData, moveToContainer);
        positionHint.getClass().getMethod("setBottom", int.class).invoke(positionHint, MOVE_ALL_BOTTOM);
        positionHint.getClass().getMethod("setHorizontalOffset", int.class).invoke(positionHint, MOVE_ALL_HORIZONTAL_OFFSET);
    }

    /** 清空 IPN 当前界面上的按钮列表，渲染与鼠标事件都会随之跳过。 */
    private static void hideIpnWidgets() throws ReflectiveOperationException {
        Class<?> insertHandlerClass = Class.forName(INSERT_WIDGET_HANDLER);
        Object insertHandler = insertHandlerClass.getField("INSTANCE").get(null);
        Object insertWidgets = insertHandlerClass.getMethod("getCurrentWidgets").invoke(insertHandler);
        if (insertWidgets instanceof List<?> list) {
            list.clear();
        }

        Class<?> containerHandlerClass = Class.forName(CONTAINER_SCREEN_EVENT_HANDLER);
        Object containerHandler = containerHandlerClass.getField("INSTANCE").get(null);
        containerHandlerClass.getMethod("setCurrentWidgets", List.class)
                .invoke(containerHandler, new Object[]{null});
    }
}
