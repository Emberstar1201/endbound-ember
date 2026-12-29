package com.emberstar.endbounember.item;

import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;

public class StardustWitchHaloItem extends ArmorItem {
    public StardustWitchHaloItem(Holder<ArmorMaterial> material, Item.Properties properties) {
        super(material, Type.HELMET, properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.endbound_ember.stardust_witch_halo.void_echo")
                .withStyle(style -> style.withColor(0xB9A6F5)));
        tooltip.add(Component.translatable("item.endbound_ember.accessory.ragnarok_protection")
                .withStyle(style -> style.withColor(0xD7C4FF)));
        tooltip.add(Component.translatable("item.endbound_ember.accessory.debuff_immunity")
                .withStyle(style -> style.withColor(0x9BE7C4)));
        tooltip.add(Component.translatable("item.endbound_ember.stardust_witch_halo.stellar_anchor")
                .withStyle(style -> style.withColor(0xE8D8FF)));
    }
}
