package com.emberstar.endbounember.enchantment;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;

public final class EnchantingTableRules {
    private static final int[] CANDIDATE_COUNTS = {3, 5, 8};

    private EnchantingTableRules() {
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

    /** 先保留原版加权抽取的结果，再从附魔台标签中的适用附魔补齐。 */
    public static List<EnchantmentInstance> generateCandidates(RegistryAccess registryAccess, ItemStack stack,
            int slot, int cost, int seed, RandomSource random) {
        if (slot < 0 || slot >= CANDIDATE_COUNTS.length || cost <= 0 || stack.isEmpty()) return List.of();

        var enchantmentRegistry = registryAccess.registryOrThrow(Registries.ENCHANTMENT);
        var tag = enchantmentRegistry.getTag(EnchantmentTags.IN_ENCHANTING_TABLE);
        if (tag.isEmpty()) return List.of();

        // 和原版菜单一致，先按 int 相加，再设置随机种子。
        random.setSeed((long) (seed + slot));
        List<EnchantmentInstance> vanillaCandidates = EnchantmentHelper.selectEnchantment(
                random, stack, cost, tag.get().stream());

        ItemEnchantments existing = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        // 档位限制的是本次实际应用的条目数，不是物品已有附魔的总数。
        int target = CANDIDATE_COUNTS[slot];
        List<EnchantmentInstance> result = new ArrayList<>(target);
        for (EnchantmentInstance candidate : vanillaCandidates) {
            addCandidate(stack, existing, result, candidate, target);
        }

        // 优先用当前费用能生成的候选补齐，再用合法的最低等级补足剩余名额。
        List<EnchantmentInstance> costCandidates = EnchantmentHelper.getAvailableEnchantmentResults(
                cost, stack, tag.get().stream());
        for (EnchantmentInstance candidate : costCandidates) {
            addCandidate(stack, existing, result, candidate, target);
        }
        for (Holder<Enchantment> holder : tag.get()) {
            if (result.size() >= target) break;
            int minimumLevel = Math.max(holder.value().getMinLevel(), existing.getLevel(holder) + 1);
            if (minimumLevel <= holder.value().getMaxLevel()) {
                addCandidate(stack, existing, result,
                        new EnchantmentInstance(holder, minimumLevel), target);
            }
        }
        return List.copyOf(result);
    }

    private static void addCandidate(ItemStack stack, ItemEnchantments existing,
            List<EnchantmentInstance> result, EnchantmentInstance candidate, int target) {
        Holder<Enchantment> holder = candidate.enchantment;
        if (!stack.isPrimaryItemFor(holder)) return;

        int existingLevel = existing.getLevel(holder);
        if (existingLevel > 0 && candidate.level <= existingLevel) return;

        // 每种附魔只应用一次，若后续候选等级更高则更新该条结果。
        for (int index = 0; index < result.size(); index++) {
            EnchantmentInstance accepted = result.get(index);
            if (accepted.enchantment.equals(holder)) {
                if (candidate.level > accepted.level) result.set(index, candidate);
                return;
            }
        }
        if (result.size() >= target) return;

        // 升级已有附魔时，只检查它与其他附魔是否互斥。
        for (Holder<Enchantment> existingHolder : existing.keySet()) {
            if (!existingHolder.equals(holder) && !Enchantment.areCompatible(holder, existingHolder)) return;
        }
        for (EnchantmentInstance accepted : result) {
            if (!Enchantment.areCompatible(holder, accepted.enchantment)) return;
        }
        result.add(candidate);
    }
}
