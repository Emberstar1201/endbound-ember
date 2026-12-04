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
        // Incoming 已逐槽应用普通倍率，此处只保留免疫和最终致命伤害的保命处理。
        TrinketEffects.DamageResult result =
                TrinketEffects.onLateDamageForItem(maid, item, source, damage.floatValue());
        if (result.canceled()) return true;
        damage.setValue(result.amount());
        return false;
    }

    @Override
    public boolean onDeath(EntityMaid maid, ItemStack baubleItem, DamageSource source) {
        // onInjured 已经处理过致死免死；这里作为兜底，仍按物品规则抢救一次。
        TrinketEffects.DamageResult result =
                TrinketEffects.onIncomingDamageForItem(maid, item, source, Float.MAX_VALUE);
        return result.canceled();
    }

    @Override
    public void onTakeOff(EntityMaid maid, ItemStack baubleItem) {
        TrinketEffects.clearModifiers(maid);
    }
}
