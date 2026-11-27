package com.emberstar.endbounember.compat.tlm;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;

/**
 * 车万女仆兼容判定。仅在女仆模组已加载时才会被调用，避免未安装时类加载异常。
 */
public final class TouhouMaidCompat {
    private TouhouMaidCompat() {
    }

    public static boolean isMaid(LivingEntity entity) {
        return entity instanceof EntityMaid;
    }

    public static boolean isWearing(LivingEntity entity, Item item) {
        return entity instanceof EntityMaid maid && maid.getMaidBauble().containsItem(item);
    }
}
