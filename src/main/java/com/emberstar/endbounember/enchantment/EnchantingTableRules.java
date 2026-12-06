package com.emberstar.endbounember.enchantment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.util.random.WeightedRandom;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.levelgen.RandomSupport;

public final class EnchantingTableRules {
    private static final int[] CANDIDATE_LIMITS = {3, 5, 8};
    private static final int DIRECTION_WEIGHT_MULTIPLIER = 3;
    private static final TagKey<Enchantment> CLOUD_BOW_ARTS = TagKey.create(
            Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath("endbound_ember", "cloud_bow_arts"));

    private EnchantingTableRules() {
    }

    public enum Direction {
        MELEE, RANGED, DEFENSE, TOOLS, GENERAL;

        private boolean matchesItem(Holder<Item> item) {
            return switch (this) {
                case MELEE -> item.is(ItemTags.WEAPON_ENCHANTABLE) || item.is(ItemTags.TRIDENT_ENCHANTABLE)
                        || item.value() instanceof SwordItem || item.value() instanceof TridentItem
                        || item.value() instanceof AxeItem;
                case RANGED -> item.is(ItemTags.BOW_ENCHANTABLE) || item.is(ItemTags.CROSSBOW_ENCHANTABLE)
                        || item.is(ItemTags.TRIDENT_ENCHANTABLE) || item.value() instanceof BowItem
                        || item.value() instanceof CrossbowItem || item.value() instanceof TridentItem;
                case DEFENSE -> item.is(ItemTags.ARMOR_ENCHANTABLE) || item.value() instanceof ArmorItem
                        || item.value() instanceof ShieldItem || item.value() instanceof ElytraItem;
                case TOOLS -> item.is(ItemTags.MINING_ENCHANTABLE) || item.is(ItemTags.MINING_LOOT_ENCHANTABLE)
                        || item.is(ItemTags.FISHING_ENCHANTABLE) || item.value() instanceof DiggerItem
                        || item.value() instanceof FishingRodItem;
                case GENERAL -> false;
            };
        }

        private boolean matchesEnchantment(Holder<Enchantment> enchantment) {
            boolean tagged = switch (this) {
                case MELEE -> enchantment.is(EnchantmentTags.DAMAGE_EXCLUSIVE);
                case RANGED -> enchantment.is(EnchantmentTags.CROSSBOW_EXCLUSIVE)
                        || enchantment.is(EnchantmentTags.RIPTIDE_EXCLUSIVE) || enchantment.is(CLOUD_BOW_ARTS);
                case DEFENSE -> enchantment.is(EnchantmentTags.ARMOR_EXCLUSIVE)
                        || enchantment.is(EnchantmentTags.BOOTS_EXCLUSIVE);
                case TOOLS -> enchantment.is(EnchantmentTags.MINING_EXCLUSIVE)
                        || enchantment.is(EnchantmentTags.SMELTS_LOOT)
                        || enchantment.is(EnchantmentTags.PREVENTS_BEE_SPAWNS_WHEN_MINING);
                case GENERAL -> false;
            };
            if (tagged) return true;

            // 附魔标签没有完整的用途分类；通过定义的物品集合补判，不给跨用途的通用附魔加权。
            var definition = enchantment.value().definition();
            var items = definition.primaryItems().orElse(definition.supportedItems());
            return items.size() > 0 && items.stream().allMatch(this::matchesItem);
        }
    }

    /** 预览与实际附魔复用菜单的候选生成入口。 */
    public interface MenuAccess {
        List<EnchantmentInstance> endboundEmber$getEnchantmentCandidates(
                RegistryAccess registryAccess, ItemStack stack, int slot, int cost, int seed);
    }

    public static boolean canUse(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.isEnchantable()
                || !stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty();
    }

    /** 旧菜单调用默认使用通用方向和零刷新盐，并继续为原版线索抽取提供随机状态。 */
    public static List<EnchantmentInstance> generateCandidates(RegistryAccess registryAccess, ItemStack stack,
            int slot, int cost, int seed, RandomSource random) {
        return generateCandidates(registryAccess, stack, slot, cost, seed, Direction.GENERAL, 0L, random);
    }

    /** 相同输入和数据得到相同结果；刷新时传入新的 refreshSalt。 */
    public static List<EnchantmentInstance> generateCandidates(RegistryAccess registryAccess, ItemStack stack,
            int slot, int cost, int seed, Direction direction, long refreshSalt) {
        return generateCandidates(registryAccess, stack, slot, cost, seed, direction, refreshSalt,
                RandomSource.create(0L));
    }

    private static List<EnchantmentInstance> generateCandidates(RegistryAccess registryAccess, ItemStack stack,
            int slot, int cost, int seed, Direction direction, long refreshSalt, RandomSource random) {
        if (slot < 0 || slot >= CANDIDATE_LIMITS.length || cost <= 0 || stack.isEmpty()) return List.of();

        var enchantmentRegistry = registryAccess.registryOrThrow(Registries.ENCHANTMENT);
        var tag = enchantmentRegistry.getTag(EnchantmentTags.IN_ENCHANTING_TABLE);
        if (tag.isEmpty()) return List.of();

        // 保留原版/NeoForge 候选；仅为斧头补充受支持但非 primary 的伤害附魔。
        List<EnchantmentInstance> legalCandidates = EnchantmentHelper.getAvailableEnchantmentResults(
                cost, stack, tag.get().stream());
        if (stack.getItem() instanceof AxeItem) {
            for (Holder<Enchantment> holder : tag.get()) {
                if (!holder.is(EnchantmentTags.DAMAGE_EXCLUSIVE)
                        || !holder.value().definition().supportedItems().contains(stack.getItemHolder())
                        || !stack.supportsEnchantment(holder)
                        || legalCandidates.stream().anyMatch(candidate -> candidate.enchantment.equals(holder))) {
                    continue;
                }
                Enchantment enchantment = holder.value();
                // 与 getAvailableEnchantmentResults 相同：只取费用范围内的最高合法等级。
                for (int level = enchantment.getMaxLevel(); level >= enchantment.getMinLevel(); level--) {
                    if (cost >= enchantment.getMinCost(level) && cost <= enchantment.getMaxCost(level)) {
                        legalCandidates.add(new EnchantmentInstance(holder, level));
                        break;
                    }
                }
            }
        }
        ItemEnchantments existing = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        legalCandidates.removeIf(candidate -> candidate.level <= existing.getLevel(candidate.enchantment)
                || existing.keySet().stream().anyMatch(holder -> !holder.equals(candidate.enchantment)
                        && !compatible(candidate.enchantment, holder)));
        // 与标签条目顺序解耦；同一注册表及输入下抽取结果一致。
        legalCandidates.sort(Comparator.comparing(candidate -> candidate.enchantment.unwrapKey().orElseThrow().location()));

        boolean biasDirection = direction.matchesItem(stack.getItemHolder());
        List<WeightedEntry.Wrapper<EnchantmentInstance>> pool = new ArrayList<>(legalCandidates.size());
        for (EnchantmentInstance candidate : legalCandidates) {
            int weight = candidate.enchantment.value().getWeight();
            if (biasDirection && direction.matchesEnchantment(candidate.enchantment)) {
                weight *= DIRECTION_WEIGHT_MULTIPLIER;
            }
            // 未匹配方向仍保留原权重；没有方向匹配时自然退回整个合法池。
            pool.add(WeightedEntry.wrap(candidate, weight));
        }

        long seedAndCost = ((long) seed << 32) | Integer.toUnsignedLong(cost);
        long slotAndDirection = ((long) slot << 32) | direction.ordinal();
        random.setSeed(RandomSupport.mixStafford13(seedAndCost
                ^ RandomSupport.mixStafford13(refreshSalt ^ RandomSupport.mixStafford13(slotAndDirection))));

        int limit = CANDIDATE_LIMITS[slot];
        List<EnchantmentInstance> result = new ArrayList<>(limit);
        while (result.size() < limit && !pool.isEmpty()) {
            EnchantmentInstance selected = WeightedRandom.getRandomItem(random, pool).orElseThrow().data();
            result.add(selected);
            pool.removeIf(entry -> !compatible(selected.enchantment, entry.data().enchantment));
        }
        return List.copyOf(result);
    }

    private static boolean compatible(Holder<Enchantment> first, Holder<Enchantment> second) {
        // 直接检查定义，避开全局 Enchantment.areCompatible 的宽松 Mixin。
        return !first.equals(second) && !first.value().exclusiveSet().contains(second)
                && !second.value().exclusiveSet().contains(first);
    }
}
