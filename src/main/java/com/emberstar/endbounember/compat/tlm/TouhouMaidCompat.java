package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.compat.TrinketEffects;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 车万女仆兼容判定。仅在女仆模组已加载时才会被调用，避免未安装时类加载异常。
 */
public final class TouhouMaidCompat {
    private TouhouMaidCompat() {
    }

    public static boolean isMaid(LivingEntity entity) {
        return entity instanceof EntityMaid;
    }

    /** 与女仆原有回调一样逐槽处理，确保每件饰品的普通减伤只在护甲前应用一次。 */
    public static float reduceDamageBeforeArmor(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof EntityMaid maid)) return amount;
        var baubles = maid.getMaidBauble();
        for (int slot = 0; slot < baubles.getSlots(); slot++) {
            var stack = baubles.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            amount = TrinketEffects.reduceDamageBeforeArmorForItem(maid, stack.getItem(), source, amount);
        }
        return amount;
    }

    public static ItemStack wornStack(LivingEntity entity, Item item) {
        if (entity instanceof EntityMaid maid) {
            var baubles = maid.getMaidBauble();
            for (int slot = 0; slot < baubles.getSlots(); slot++) {
                var stack = baubles.getStackInSlot(slot);
                if (stack.is(item)) return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
