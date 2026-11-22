package com.emberstar.endbounember.world;

import javax.annotation.Nullable;

import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 成就发放工具。
 *
 * <p>少女系列成就（发现 / 驯服 / 治愈 / 共眠）在原版没有对应的触发器
 * （{@code tame_animal} 只认 {@code TamableAnimal}），统一使用
 * {@code minecraft:impossible} 触发器并在代码中手动发放。</p>
 */
public final class ModAdvancements {
    /** impossible 触发器成就的统一条件名，与各成就 JSON 中的 criteria 键一致。 */
    private static final String CRITERION = "granted";

    /** 「绝处逢生」：BOSS 残血时用钢筋铁骨的冲击伤害终结它。 */
    public static final String LAST_STAND = "last_stand";

    private ModAdvancements() {
    }

    /** 发放成就；已完成或成就不存在时静默跳过。 */
    public static void award(ServerPlayer player, String path) {
        AdvancementHolder holder = find(player, path);
        if (holder == null) return;
        if (player.getAdvancements().getOrStartProgress(holder).isDone()) return;
        player.getAdvancements().award(holder, CRITERION);
    }

    /** 是否已达成指定成就（用于跳过重复检测，省掉每轮的实体扫描）。 */
    public static boolean hasDone(ServerPlayer player, String path) {
        AdvancementHolder holder = find(player, path);
        if (holder == null) return true;
        return player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    @Nullable
    private static AdvancementHolder find(ServerPlayer player, String path) {
        MinecraftServer server = player.level().getServer();
        if (server == null) return null;
        Identifier id = Identifier.fromNamespaceAndPath(EndboundEmber.MODID, path);
        return server.getAdvancements().get(id);
    }
}
