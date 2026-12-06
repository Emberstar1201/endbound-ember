package com.emberstar.endbounember.enchantment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.EnchantmentPreviewPayload;
import com.emberstar.endbounember.enchantment.EnchantingMenuState.Candidates;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 把附魔台三个档位真正会给出的附魔提前算好并同步给客户端。
 *
 * <p>每档直接调用菜单 Mixin 暴露的候选生成器，和点击后原版菜单取得的列表一致，
 * 因而悬停预览不会再独立重算另一套结果。</p>
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class EnchantmentPreviewEvents {
    /** 每个玩家的上一次快照，用于避免每 tick 重复发包 */
    private static final Map<UUID, Snapshot> SNAPSHOTS = new HashMap<>();

    private EnchantmentPreviewEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        UUID playerId = player.getUUID();
        boolean enabled = Config.BETTER_LUCK_ENCHANTMENT.get();

        if (!enabled || !(player.containerMenu instanceof EnchantmentMenu menu)
                || !EnchantingTableRules.canUse(menu.getSlot(0).getItem())) {
            // 离开附魔台或物品被拿走时清掉快照，并通知客户端停止显示。
            Snapshot previous = SNAPSHOTS.remove(playerId);
            if (previous != null) {
                EnchantmentPreviewPayload.send(player, EnchantmentPreviewPayload.empty(previous.containerId));
            }
            return;
        }

        ItemStack stack = menu.getSlot(0).getItem();
        EnchantingMenuState state = EnchantingMenuState.get(player);
        if (state == null) return;
        state.syncInput();
        Snapshot current = new Snapshot(menu.containerId, stack.copy(), menu.costs.clone(), menu.getEnchantmentSeed(),
                state.revision(), player.getAbilities().instabuild);
        Snapshot previous = SNAPSHOTS.get(playerId);
        for (int row = 0; row < 3; row++) {
            state.getOrCreate(player.registryAccess(), stack, row, menu.costs[row], menu.getEnchantmentSeed());
        }
        long revision = state.revision();
        if (previous != null && previous.sameAs(current) && previous.revision == revision) return;

        SNAPSHOTS.put(playerId, current);
        List<List<EnchantmentPreviewPayload.Entry>> rows = computeRows(player, state, menu.costs);
        List<Integer> directions = new ArrayList<>(3);
        List<Integer> remaining = new ArrayList<>(3);
        for (int row = 0; row < 3; row++) {
            Candidates candidates = state.get(row);
            directions.add(candidates == null ? 0 : candidates.direction().ordinal());
            remaining.add(EnchantingRefreshState.getRemaining(player, row));
        }
        EnchantmentPreviewPayload.send(player, new EnchantmentPreviewPayload(menu.containerId, revision,
                rows, List.copyOf(directions), List.copyOf(remaining)));
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SNAPSHOTS.remove(event.getEntity().getUUID());
    }

    /** 复用菜单实际的 getEnchantmentList 路径，确保执行结果与预览完全一致。 */
    private static List<List<EnchantmentPreviewPayload.Entry>> computeRows(
            ServerPlayer player, EnchantingMenuState state, int[] costs) {
        List<List<EnchantmentPreviewPayload.Entry>> rows = new ArrayList<>(3);
        for (int row = 0; row < 3; row++) {
            Candidates snapshot = costs[row] <= 0 ? null : state.get(row);
            List<EnchantmentInstance> list = snapshot == null ? List.of() : snapshot.candidates();
            List<EnchantmentPreviewPayload.Entry> entries = new ArrayList<>(list.size());
            for (EnchantmentInstance instance : list) {
                instance.enchantment.unwrapKey().ifPresent(key ->
                        entries.add(new EnchantmentPreviewPayload.Entry(key.location(), instance.level)));
            }
            rows.add(List.copyOf(entries));
        }
        return List.copyOf(rows);
    }

    /** 一次菜单状态快照，变化时才重新计算并发包 */
    private record Snapshot(int containerId, ItemStack stack, int[] costs, int seed, long revision, boolean creative) {
        boolean sameAs(Snapshot other) {
            return containerId == other.containerId
                    && creative == other.creative
                    && seed == other.seed
                    && Arrays.equals(costs, other.costs)
                    && ItemStack.matches(stack, other.stack);
        }
    }
}
