package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.EndboundEmber;
import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;
import com.github.tartaricacid.touhoulittlemaid.item.bauble.BaubleManager;

import net.minecraft.world.item.Item;

/**
 * 车万女仆扩展入口：由女仆模组通过注解扫描实例化，把本模组饰品注册为女仆可佩戴的饰品。
 */
@LittleMaidExtension
public final class EndboundMaidExtension implements ILittleMaid {
    @Override
    public void bindMaidBauble(BaubleManager manager) {
        bind(manager, EndboundEmber.LIFE_STAR.get());
        bind(manager, EndboundEmber.END_STAR.get());
        bind(manager, EndboundEmber.OCEAN_STAR.get());
        bind(manager, EndboundEmber.STARLIGHT_STAR.get());
        bind(manager, EndboundEmber.VOID_STAR.get());
        bind(manager, EndboundEmber.STARDUST_CORD_BRACELET.get());
        bind(manager, EndboundEmber.DAWN_AMULET.get());
        bind(manager, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get());
    }

    private static void bind(BaubleManager manager, Item item) {
        manager.bind(item, new MaidTrinketBauble(item));
    }
}
