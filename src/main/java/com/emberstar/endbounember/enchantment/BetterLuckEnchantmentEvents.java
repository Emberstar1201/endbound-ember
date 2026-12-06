package com.emberstar.endbounember.enchantment;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.RandomSupport;

/**
 * 使用稳定的附魔种子随机值提高附魔台费用等级；不改世界随机状态。
 */
public final class BetterLuckEnchantmentEvents {
    /*
     * 每个档位允许达到的最高候选等级：
     * 分别对应原版 15 书架时三档的理论上限，第三档保持 30 级，
     * 避免提高满级附魔台的等级消耗，也避免出现原版不存在的附魔等级。
     */
    private static final int[] MAX_LEVEL_BY_ROW = {13, 25, 30};

    private BetterLuckEnchantmentEvents() {
    }

    /**
     * 使用附魔台费用 PRNG 完成的种子推进结果作为随机源，使一次菜单重算中的
     * 书架加成稳定；不读取世界随机数，也不在刷新时重掷事件。
     */
    public static int getStableLevel(int originalLevel, int row, int power, int enchantmentSeed) {
        if (row < 0 || row >= MAX_LEVEL_BY_ROW.length || originalLevel <= 0) return originalLevel;
        long key = ((long) enchantmentSeed << 32) ^ ((long) power << 8) ^ row;
        RandomSource random = RandomSource.create(RandomSupport.mixStafford13(key));
        int chancePercent = power <= 0 ? 10 : Math.min(85, 20 + power * 4);
        int bonus = 2 + power / 4;
        if (random.nextInt(100) >= chancePercent) return originalLevel;
        return Math.max(originalLevel, Math.min(MAX_LEVEL_BY_ROW[row], originalLevel + bonus));
    }
}
