package com.emberstar.endbounember.compat;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/** 通过可选反射桥读取 Carry On 状态，不要求玩家安装搬运模组。 */
public final class CarryOnCompat {
    private static boolean initialized;
    private static Method getCarryData;
    private static Method isKeyPressed;
    private static Method isCarrying;

    private CarryOnCompat() {}

    public static boolean isPickupRequested(Player player) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            return false;
        }
        if (!initialized) {
            initialized = true;
            if (ModList.get().isLoaded("carryon")) {
                try {
                    Class<?> manager = Class.forName("tschipp.carryon.common.carry.CarryOnDataManager");
                    Class<?> data = Class.forName("tschipp.carryon.common.carry.CarryOnData");
                    getCarryData = manager.getMethod("getCarryData", Player.class);
                    isKeyPressed = data.getMethod("isKeyPressed");
                    isCarrying = data.getMethod("isCarrying");
                } catch (ReflectiveOperationException | LinkageError exception) {
                    getCarryData = null;
                    EndboundEmber.LOGGER.warn("无法读取 Carry On 搬运状态，保留少女普通交互", exception);
                }
            }
        }
        if (getCarryData == null) {
            return false;
        }
        try {
            Object data = getCarryData.invoke(null, player);
            return (boolean) isKeyPressed.invoke(data) && !(boolean) isCarrying.invoke(data);
        } catch (ReflectiveOperationException exception) {
            getCarryData = null;
            EndboundEmber.LOGGER.warn("读取 Carry On 搬运状态失败，保留少女普通交互", exception);
            return false;
        }
    }
}
