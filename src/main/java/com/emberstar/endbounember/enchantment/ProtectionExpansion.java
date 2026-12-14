package com.emberstar.endbounember.enchantment;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.item.IlluminationSonnetItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 只负责拓展数据、铁砧配方和提示；被动效果由独立模块调用读取 API。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class ProtectionExpansion {
    public static final int MAX_LEVEL = 5;

    private static final int LEGACY_TYPE_COUNT = 9;

    // 枚举顺序就是列表索引；前九项同时对应旧 int 位布局，发布后不能调整顺序。
    public enum Type {
        PROTECTION(Enchantments.PROTECTION, "protection"),
        FIRE(Enchantments.FIRE_PROTECTION, "fire"),
        BLAST(Enchantments.BLAST_PROTECTION, "blast"),
        PROJECTILE(Enchantments.PROJECTILE_PROTECTION, "projectile"),
        FALL(Enchantments.FEATHER_FALLING, "fall"),
        DAWN(DawnEnchantment.KEY, "dawn"),
        ETERNAL_SPARK(FreeWillEnchantments.ETERNAL_SPARK, "eternal_spark"),
        DAWN_BLOOM(FreeWillEnchantments.DAWN_BLOOM, "dawn_bloom"),
        HOPE_BLOOM(FreeWillEnchantments.HOPE_BLOOM, "hope_bloom"),
        SHARPNESS(Enchantments.SHARPNESS, "sharpness"),
        SMITE(Enchantments.SMITE, "smite"),
        BANE(Enchantments.BANE_OF_ARTHROPODS, "bane"),
        KNOCKBACK(Enchantments.KNOCKBACK, "knockback"),
        FIRE_ASPECT(Enchantments.FIRE_ASPECT, "fire_aspect"),
        LOOTING(Enchantments.LOOTING, "looting"),
        SWEEPING(Enchantments.SWEEPING_EDGE, "sweeping"),
        THORNS(Enchantments.THORNS, "thorns"),
        POWER(Enchantments.POWER, "power"),
        PUNCH(Enchantments.PUNCH, "punch"),
        FLAME(Enchantments.FLAME, "flame"),
        INFINITY(Enchantments.INFINITY, "infinity"),
        MULTISHOT(Enchantments.MULTISHOT, "multishot"),
        PIERCING(Enchantments.PIERCING, "piercing"),
        QUICK_CHARGE(Enchantments.QUICK_CHARGE, "quick_charge"),
        IMPALING(Enchantments.IMPALING, "impaling"),
        LOYALTY(Enchantments.LOYALTY, "loyalty"),
        RIPTIDE(Enchantments.RIPTIDE, "riptide"),
        CHANNELING(Enchantments.CHANNELING, "channeling"),
        DENSITY(Enchantments.DENSITY, "density"),
        BREACH(Enchantments.BREACH, "breach"),
        WIND_BURST(Enchantments.WIND_BURST, "wind_burst"),
        AQUA_AFFINITY(Enchantments.AQUA_AFFINITY, "aqua_affinity"),
        RESPIRATION(Enchantments.RESPIRATION, "respiration"),
        DEPTH_STRIDER(Enchantments.DEPTH_STRIDER, "depth_strider"),
        FROST_WALKER(Enchantments.FROST_WALKER, "frost_walker"),
        SOUL_SPEED(Enchantments.SOUL_SPEED, "soul_speed"),
        SWIFT_SNEAK(Enchantments.SWIFT_SNEAK, "swift_sneak"),
        EFFICIENCY(Enchantments.EFFICIENCY, "efficiency"),
        FORTUNE(Enchantments.FORTUNE, "fortune"),
        SILK_TOUCH(Enchantments.SILK_TOUCH, "silk_touch"),
        UNBREAKING(Enchantments.UNBREAKING, "unbreaking"),
        MENDING(Enchantments.MENDING, "mending"),
        LUCK_OF_THE_SEA(Enchantments.LUCK_OF_THE_SEA, "luck_of_the_sea"),
        LURE(Enchantments.LURE, "lure"),
        BINDING_CURSE(Enchantments.BINDING_CURSE, "binding_curse"),
        VANISHING_CURSE(Enchantments.VANISHING_CURSE, "vanishing_curse");

        private final ResourceKey<Enchantment> key;
        private final String tooltipId;

        Type(ResourceKey<Enchantment> key, String tooltipId) {
            this.key = key;
            this.tooltipId = tooltipId;
        }

    }

    private ProtectionExpansion() {}

    private static Holder<Enchantment> original(ItemStack stack, Type type) {
        // 同时支持装备的 ENCHANTMENTS 与附魔书的 STORED_ENCHANTMENTS。
        for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
            if (entry.getIntValue() > 0 && entry.getKey().is(type.key)) return entry.getKey();
        }
        return null;
    }

    public static int levelOf(ItemStack stack, Type type) {
        if (stack.isEmpty() || original(stack, type) == null) return 0;
        List<Integer> levels = stack.get(EndboundEmber.COMBAT_EXPANSION.get());
        if (levels != null) {
            return type.ordinal() < levels.size()
                    ? Math.clamp(levels.get(type.ordinal()), 0, MAX_LEVEL) : 0;
        }
        // Java 的 int 移位会对位数取模，新类别绝不能读取旧位。
        if (type.ordinal() >= LEGACY_TYPE_COUNT) return 0;
        int packed = stack.getOrDefault(EndboundEmber.PROTECTION_EXPANSION.get(), 0);
        return Math.min(MAX_LEVEL, (packed >>> (type.ordinal() * 3)) & 7);
    }

    public static int equippedLevel(LivingEntity entity, Type type) {
        int max = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!entity.canUseSlot(slot)) continue;
            ItemStack stack = entity.getItemBySlot(slot);
            // 储存附魔的书即使被命令塞入护甲槽也不应生效。
            if (stack.is(Items.ENCHANTED_BOOK)) continue;
            Holder<Enchantment> enchantment = original(stack, type);
            if (enchantment != null && enchantment.value().matchingSlot(slot)) {
                max = Math.max(max, levelOf(stack, type));
            }
        }
        return max;
    }

    public static boolean isExpansionInput(ItemStack left, ItemStack right) {
        if (left.isEmpty() || !IlluminationSonnetItem.isBook(right)) return false;
        for (Type type : Type.values()) {
            if (original(left, type) != null) return true;
        }
        return false;
    }

    /** 返回空栈表示没有可升级类别（含全部已满级）；保留原物品全部附魔和原等级。 */
    public static ItemStack expandedCopy(ItemStack input) {
        ItemStack output = input.copy();
        List<Integer> levels = new ArrayList<>(Collections.nCopies(Type.values().length, 0));
        boolean changed = false;
        for (Type type : Type.values()) {
            if (original(input, type) == null) continue;
            int old = levelOf(input, type);
            int next = Math.min(MAX_LEVEL, old + 1);
            levels.set(type.ordinal(), next);
            changed |= next != old;
        }
        if (!changed) return ItemStack.EMPTY;
        output.set(EndboundEmber.COMBAT_EXPANSION.get(), List.copyOf(levels));
        output.remove(EndboundEmber.PROTECTION_EXPANSION.get());
        return output;
    }

    /** 只合并拓展组件，不触碰原版附魔合并、兼容性判断或费用。 */
    public static void mergeInto(ItemStack output, ItemStack left, ItemStack right) {
        if (output.isEmpty()) return;
        List<Integer> levels = new ArrayList<>(Collections.nCopies(Type.values().length, 0));
        for (Type type : Type.values()) {
            // 输出没有对应原附魔时绝不转移，避免不兼容附魔留下幽灵拓展。
            if (original(output, type) == null) continue;
            int level = Math.max(levelOf(output, type), Math.max(levelOf(left, type), levelOf(right, type)));
            levels.set(type.ordinal(), level);
        }
        if (levels.stream().anyMatch(level -> level > 0)) {
            output.set(EndboundEmber.COMBAT_EXPANSION.get(), List.copyOf(levels));
        } else {
            output.remove(EndboundEmber.COMBAT_EXPANSION.get());
        }
        output.remove(EndboundEmber.PROTECTION_EXPANSION.get());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        for (Type type : Type.values()) {
            int level = levelOf(stack, type);
            if (level <= 0) continue;
            Holder<Enchantment> enchantment = original(stack, type);
            int originalLevel = EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(enchantment);
            Component originalName = Enchantment.getFullname(enchantment, originalLevel);
            var expandedName = enchantment.value().description().copy().append("·启示录");
            if (originalLevel != 1 || enchantment.value().getMaxLevel() != 1) {
                expandedName.append(" ").append(Component.translatable("enchantment.level." + originalLevel));
            }
            // 只替换实际附魔名称行，不影响其他附魔和拂晓插入的属性说明。
            for (int i = 1; i < event.getToolTip().size(); i++) {
                Component line = event.getToolTip().get(i);
                if (line.getString().equals(originalName.getString())) {
                    event.getToolTip().set(i, expandedName.copy().setStyle(line.getStyle()));
                    break;
                }
            }
            event.getToolTip().add(Component.translatable("tooltip.endbound_ember.protection_expansion.level",
                            enchantment.value().description().copy().append("·启示录"), level, MAX_LEVEL)
                    .withStyle(ChatFormatting.AQUA));
        }
    }
}
