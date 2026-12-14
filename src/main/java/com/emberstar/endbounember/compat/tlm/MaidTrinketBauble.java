package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.compat.TrinketEffects;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.mutable.MutableFloat;

/**
 * 把本模组饰品接入车万女仆饰品舱：每个饰品绑定一个实例，效果委托 {@link TrinketEffects}。
 */
public final class MaidTrinketBauble implements IMaidBauble {
    private final Item item;

    public MaidTrinketBauble(Item item) {
        this.item = item;
    }

    @Override
    public void onTick(EntityMaid maid, ItemStack baubleItem) {
        TrinketEffects.tickForItem(maid, item);
    }

    @Override
    public boolean onInjured(EntityMaid maid, ItemStack baubleItem, DamageSource source, MutableFloat damage) {
        // 实际依赖在 NeoForge Pre 与吸收扣除后调用；统一事件已处理，不重复减伤/保命。
        return false;
    }

    @Override
    public boolean onDeath(EntityMaid maid, ItemStack baubleItem, DamageSource source) {
        // 不伪造 Float.MAX_VALUE 伤害；仅正常伤害管线在 Pre 阶段提供饰品保命。
        return false;
    }

    @Override
    public void onTakeOff(EntityMaid maid, ItemStack baubleItem) {
        TrinketEffects.clearModifiers(maid);
    }
}
