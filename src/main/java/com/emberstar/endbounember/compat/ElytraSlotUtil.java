package com.emberstar.endbounember.compat;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import top.theillusivec4.curios.api.CuriosApi;

/** 鞘翅饰品槽的统一查询入口，供飞行、网络和渲染逻辑共用。 */
public final class ElytraSlotUtil {
    public static final String SLOT_ID = "elytra";

    private ElytraSlotUtil() {
    }

    /** 返回鞘翅槽中的物品；槽位不存在或内容异常时始终返回空栈。 */
    public static ItemStack getElytra(LivingEntity entity) {
        return CuriosApi.getCuriosInventory(entity).map(inventory -> {
            var handler = inventory.getCurios().get(SLOT_ID);
            if (handler == null) {
                return ItemStack.EMPTY;
            }
            var stacks = handler.getStacks();
            for (int slot = 0; slot < stacks.getSlots(); slot++) {
                ItemStack stack = stacks.getStackInSlot(slot);
                if (stack.is(Items.ELYTRA)) {
                    return stack;
                }
            }
            return ItemStack.EMPTY;
        }).orElse(ItemStack.EMPTY);
    }

    /** 同时检查鞘翅是否存在及其耐久等状态是否仍允许飞行。 */
    public static boolean canElytraFly(LivingEntity entity) {
        ItemStack stack = getElytra(entity);
        return !stack.isEmpty() && stack.canElytraFly(entity);
    }

    /** 客户端预测与服务端授权共用同一组起飞条件，避免两侧状态分叉。 */
    public static boolean canStartFallFlying(LivingEntity entity) {
        return !entity.onGround()
                && !entity.isFallFlying()
                && !entity.isInWater()
                && !entity.hasEffect(MobEffects.LEVITATION)
                && canElytraFly(entity);
    }
}
