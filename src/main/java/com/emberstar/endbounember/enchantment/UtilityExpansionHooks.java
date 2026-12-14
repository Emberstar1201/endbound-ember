package com.emberstar.endbounember.enchantment;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

public final class UtilityExpansionHooks {
    private static final ResourceLocation BINDING_ARMOR = ResourceLocation.fromNamespaceAndPath(
            "endbound_ember", "utility_expansion_binding_armor");
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private UtilityExpansionHooks() {}

    public interface LureCarrier {
        void endboundEmber$setUtilityLureLevel(int level);
    }

    public static int level(ItemStack stack, ProtectionExpansion.Type type) {
        return stack.is(Items.ENCHANTED_BOOK) ? 0 : ProtectionExpansion.levelOf(stack, type);
    }

    /** Integer effects retain their fractional expected value, without changing any random source. */
    public static int increaseByFifths(int original, int level, RandomSource random) {
        if (original <= 0 || level <= 0) return original;
        long extraFifths = (long) original * level;
        long result = (long) original + extraFifths / 5;
        int remainder = (int) (extraFifths % 5);
        if (remainder > 0 && random.nextInt(5) < remainder) result++;
        return (int) Math.min(Integer.MAX_VALUE, result);
    }

    public static void updateBindingArmor(LivingEntity entity) {
        int highest = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (entity.canUseSlot(slot) && entity.getEquipmentSlotForItem(stack) == slot) {
                highest = Math.max(highest, level(stack, ProtectionExpansion.Type.BINDING_CURSE));
            }
        }
        var armor = entity.getAttribute(Attributes.ARMOR);
        if (armor == null) return;
        var old = armor.getModifier(BINDING_ARMOR);
        if (old != null && old.amount() == highest) return;
        if (old != null) armor.removeModifier(BINDING_ARMOR);
        if (highest > 0) armor.addTransientModifier(new AttributeModifier(
                BINDING_ARMOR, highest, AttributeModifier.Operation.ADD_VALUE));
    }

    /** Called only at death-drop checks. Other enchantments' drop prevention remains authoritative. */
    public static boolean preventsDeathDrop(ItemStack stack, DataComponentType<?> component, RandomSource random) {
        boolean vanilla = EnchantmentHelper.has(stack, component);
        if (!vanilla || component != EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP) return vanilla;
        int level = level(stack, ProtectionExpansion.Type.VANISHING_CURSE);
        if (level <= 0) return true;
        for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
            if (entry.getIntValue() > 0 && !entry.getKey().is(Enchantments.VANISHING_CURSE)
                    && entry.getKey().value().effects().has(component)) return true;
        }
        return level < 5 && random.nextInt(5) >= level;
    }
}
