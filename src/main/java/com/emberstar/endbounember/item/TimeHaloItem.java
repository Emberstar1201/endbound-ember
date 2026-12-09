package com.emberstar.endbounember.item;

import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 时光光环：佩戴后按 I 键进出时间乱流维度。 */
public class TimeHaloItem extends ArmorItem {
    public TimeHaloItem(Holder<ArmorMaterial> material, Item.Properties properties) {
        super(material, Type.HELMET, properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.endbound_ember.accessory.debuff_immunity")
                .withStyle(style -> style.withColor(0x9BE7C4)));
    }
}
