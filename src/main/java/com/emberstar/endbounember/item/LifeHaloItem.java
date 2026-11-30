package com.emberstar.endbounember.item;

import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 生命光环；被动与主动技能分别由生命光环事件和技能系统按穿戴状态结算。 */
public class LifeHaloItem extends ArmorItem {
    public LifeHaloItem(Holder<ArmorMaterial> material, Item.Properties properties) {
        super(material, Type.HELMET, properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        for (String passive : List.of("condition", "health", "neutral", "sustenance", "freedom", "protection")) {
            tooltip.add(Component.translatable("item.endbound_ember.life_halo." + passive)
                    .withStyle(style -> style.withColor(0x9EE5A2)));
        }
        tooltip.add(Component.translatable("item.endbound_ember.life_halo.keys",
                Component.keybind("key.endbound_ember.life_halo_dew"),
                Component.keybind("key.endbound_ember.life_halo_echoes"))
                .withStyle(style -> style.withColor(0xD7F6A0)));
        tooltip.add(Component.translatable("item.endbound_ember.life_halo.dew")
                .withStyle(style -> style.withColor(0xD7F6A0)));
        tooltip.add(Component.translatable("item.endbound_ember.life_halo.revival")
                .withStyle(style -> style.withColor(0xD7F6A0)));
    }
}
