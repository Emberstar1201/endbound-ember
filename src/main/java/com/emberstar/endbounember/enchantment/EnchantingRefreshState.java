package com.emberstar.endbounember.enchantment;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

/** 按玩家持久保存当前附魔周期中各档的已用刷新次数。 */
public final class EnchantingRefreshState {
    public static final int ROW_COUNT = 3;
    private static final String KEY = EndboundEmber.MODID + ":enchanting_refresh_used";

    private EnchantingRefreshState() {
    }

    public static int getUsed(ServerPlayer player, int row) {
        return isValidRow(row) ? readUsed(player.getPersistentData().getCompound(KEY), row) : 0;
    }

    public static int getRemaining(ServerPlayer player, int row) {
        if (!isValidRow(row)) return 0;
        return player.getAbilities().instabuild ? -1
                : Math.max(0, Config.ENCHANTING_REFRESH_LIMIT.get() - getUsed(player, row));
    }

    // 仅由菜单在验证候选及资源后调用；不让其他调用者绕过刷新成本。
    static boolean tryConsume(ServerPlayer player, int row) {
        if (!isValidRow(row)) return false;
        if (player.getAbilities().instabuild) return true;
        CompoundTag data = player.getPersistentData();
        CompoundTag used = data.getCompound(KEY);
        int count = readUsed(used, row);
        if (count >= Config.ENCHANTING_REFRESH_LIMIT.get()) return false;
        used.putInt(rowKey(row), count + 1);
        data.put(KEY, used);
        return true;
    }

    /** 仅在成功附魔后开始新周期；换物品、换菜单和复活均不重置。 */
    public static void resetCycle(ServerPlayer player) {
        player.getPersistentData().remove(KEY);
    }

    public static void copyOnClone(ServerPlayer original, ServerPlayer replacement) {
        CompoundTag data = original.getPersistentData();
        if (data.contains(KEY, Tag.TAG_COMPOUND)) {
            replacement.getPersistentData().put(KEY, data.getCompound(KEY).copy());
        }
    }

    static boolean isValidRow(int row) {
        return row >= 0 && row < ROW_COUNT;
    }

    private static int readUsed(CompoundTag used, int row) {
        String key = rowKey(row);
        return used.contains(key, Tag.TAG_INT) ? Math.max(0, used.getInt(key)) : 0;
    }

    private static String rowKey(int row) {
        return Integer.toString(row);
    }
}
