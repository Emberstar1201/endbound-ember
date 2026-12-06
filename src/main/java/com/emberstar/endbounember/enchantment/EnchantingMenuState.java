package com.emberstar.endbounember.enchantment;

import java.util.List;
import java.util.Objects;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.enchantment.EnchantingTableRules.Direction;

import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

/** 只挂在服务端附魔菜单上，不持久化。所有调用均应在服务器线程进行。 */
public final class EnchantingMenuState {
    private final ServerPlayer owner;
    private final EnchantmentMenu menu;
    private final RowState[] rows = new RowState[EnchantingRefreshState.ROW_COUNT];
    private ItemStack input = ItemStack.EMPTY;
    private int seed;
    private long revision;
    private long epoch;

    public EnchantingMenuState(ServerPlayer owner, EnchantmentMenu menu) {
        this.owner = owner;
        this.menu = menu;
    }

    public interface Access {
        EnchantingMenuState endboundEmber$getMenuState();
    }

    public record Candidates(Direction direction, long refreshSalt, List<EnchantmentInstance> candidates, long revision) {
        public Candidates {
            candidates = List.copyOf(candidates);
        }
    }

    private record RowState(int cost, Candidates candidates) {
    }

    public static EnchantingMenuState get(ServerPlayer player) {
        if (!(player.containerMenu instanceof EnchantmentMenu menu) || !(menu instanceof Access access)) return null;
        EnchantingMenuState state = access.endboundEmber$getMenuState();
        return state != null && state.owner == player && state.isActive() ? state : null;
    }

    /** 读取当前档位已生成的快照；未生成或不可用时返回 null。 */
    public Candidates get(int row) {
        if (!isAvailable(row)) return null;
        syncInput();
        RowState state = rows[row];
        return state != null && state.cost() == menu.costs[row] ? state.candidates() : null;
    }

    /** 菜单生成、预览及实际附魔复用此入口。不可用时返回 null。 */
    public Candidates getOrCreate(RegistryAccess registries, ItemStack stack, int row, int cost, int enchantmentSeed) {
        if (!Config.BETTER_LUCK_ENCHANTMENT.get() || !EnchantingRefreshState.isValidRow(row) || cost <= 0
                || enchantmentSeed != menu.getEnchantmentSeed() || cost != menu.costs[row]
                || !EnchantingTableRules.canUse(stack) || !ItemStack.matches(stack, menu.getSlot(0).getItem())) {
            return null;
        }
        syncInput();
        RowState state = rows[row];
        long salt = state == null ? 0L : state.candidates().refreshSalt();
        if (state != null && state.cost() == cost) return state.candidates();
        Direction direction = state == null ? Direction.GENERAL : state.candidates().direction();
        salt = Math.max(salt, EnchantingRefreshState.getUsed(owner, row));
        return store(row, cost, direction, salt, generate(registries, row, cost, direction, salt));
    }

    /** 切换一档的方向；过期请求不修改状态。 */
    public boolean update(int row, long expectedRevision, Direction direction) {
        Objects.requireNonNull(direction);
        Candidates current = get(row);
        if (current == null || this.revision != expectedRevision || current.direction() == direction) return false;
        int cost = menu.costs[row];
        long salt = current.refreshSalt();
        List<EnchantmentInstance> next = generate(owner.registryAccess(), row, cost, direction, salt);
        store(row, cost, direction, salt, next);
        recalculate();
        return true;
    }

    /** 校验快照、剩余次数及资源后，扣费并刷新一档；失败不扣费。 */
    public boolean consume(int row, long expectedRevision) {
        Candidates current = get(row);
        if (current == null || this.revision != expectedRevision
                || EnchantingRefreshState.getRemaining(owner, row) == 0) return false;

        if (!hasRefreshResources(row, current)) return false;

        int cost = menu.costs[row];
        long salt = current.refreshSalt() + 1L;
        Direction direction = current.direction();
        List<EnchantmentInstance> next = generate(owner.registryAccess(), row, cost, direction, salt);
        if (next.isEmpty() || !EnchantingRefreshState.tryConsume(owner, row)) return false;

        chargeRefreshResources();
        store(row, cost, direction, salt, next);
        recalculate();
        return true;
    }

    private boolean hasRefreshResources(int row, Candidates current) {
        ItemStack lapis = menu.getSlot(1).getItem();
        int lapisCost = Config.ENCHANTING_REFRESH_LAPIS_COST.get();
        int levelCost = Config.ENCHANTING_REFRESH_LEVEL_COST.get();
        boolean creative = owner.getAbilities().instabuild;
        return (creative || owner.experienceLevel >= menu.costs[row] + levelCost)
                && (creative || lapis.is(Items.LAPIS_LAZULI)
                        && lapis.getCount() >= row + 1 + lapisCost);
    }

    private void chargeRefreshResources() {
        int extraLevelCost = Config.ENCHANTING_REFRESH_LEVEL_COST.get();
        int extraLapisCost = Config.ENCHANTING_REFRESH_LAPIS_COST.get();
        if (!owner.getAbilities().instabuild) {
            owner.giveExperienceLevels(-extraLevelCost);
            menu.getSlot(1).getItem().shrink(extraLapisCost);
        }
    }

    /** 同步守卫：绑定当前快照并拒绝已经过期的客户端菜单版本。 */
    public boolean canEnchant(int row, long expectedRevision) {
        Candidates snapshot = get(row);
        return snapshot != null && !snapshot.candidates().isEmpty() && this.revision == expectedRevision;
    }

    /** 原版按钮包只有从经过 revision 校验的 enchant() 调用时才允许执行。 */
    public boolean isCommitInProgress(int row) {
        return committingRow == row;
    }

    /** 仅在一次已验证的原版按钮提交期间开放候选快照。 */
    public Candidates snapshotForCommit(int row) {
        Candidates snapshot = get(row);
        return committingRow == row && snapshot != null && !snapshot.candidates().isEmpty()
                && revision == commitRevision && menu.costs[row] == commitCost
                && ItemStack.matches(menu.getSlot(0).getItem(), commitStack) ? snapshot : null;
    }

    private int committingRow = -1;
    private ItemStack commitStack = ItemStack.EMPTY;
    private int commitCost;
    private long commitRevision = -1L;

    /** 经 revision 校验后调用原版菜单流程，保证资源扣除/物品转换/统计均走原版。 */
    public boolean enchant(int row, long expectedRevision) {
        if (!canEnchant(row, expectedRevision) || !menu.stillValid(owner)) return false;
        Candidates snapshot = get(row);
        if (snapshot == null || snapshot.candidates().isEmpty()) return false;
        commitStack = menu.getSlot(0).getItem().copy();
        commitCost = menu.costs[row];
        commitRevision = revision;
        int vanillaLapis = row + 1;
        ItemStack lapis = menu.getSlot(1).getItem();
        if (!owner.getAbilities().instabuild && (owner.experienceLevel < row + 1
                || owner.experienceLevel < commitCost
                || !lapis.is(Items.LAPIS_LAZULI) || lapis.getCount() < vanillaLapis)) {
            commitStack = ItemStack.EMPTY;
            commitCost = 0;
            commitRevision = -1L;
            committingRow = -1;
            return false;
        }
        committingRow = row;
        try {
            return menu.clickMenuButton(owner, row);
        } finally {
            committingRow = -1;
            commitStack = ItemStack.EMPTY;
            commitCost = 0;
            commitRevision = -1L;
        }
    }

    /** 保留全菜单单调递增的修订号，避免移除再放回相同物品时复用旧快照。 */
    public void syncInput() {
        ItemStack stack = menu.getSlot(0).getItem();
        int currentSeed = menu.getEnchantmentSeed();
        if (this.seed != currentSeed || !ItemStack.matches(input, stack)) {
            clear();
            input = stack.copy();
            seed = currentSeed;
        }
        for (int row = 0; row < rows.length; row++) {
            RowState state = rows[row];
            if (state != null && state.cost() != menu.costs[row]) {
                rows[row] = null;
                revision++;
            }
        }
    }

    public void clear() {
        java.util.Arrays.fill(rows, null);
        revision++;
    }

    /** 成功附魔只作废候选，不回退或重置修订序列。 */
    public void invalidateAfterEnchant() {
        java.util.Arrays.fill(rows, null);
    }

    private boolean isActive() {
        return owner.containerMenu == menu && menu.stillValid(owner) && Config.BETTER_LUCK_ENCHANTMENT.get();
    }

    private boolean isAvailable(int row) {
        return isActive() && EnchantingRefreshState.isValidRow(row) && menu.costs[row] > 0
                && EnchantingTableRules.canUse(menu.getSlot(0).getItem());
    }

    private List<EnchantmentInstance> generate(RegistryAccess registries, int row, int cost, Direction direction, long salt) {
        List<EnchantmentInstance> candidates = EnchantingTableRules.generateCandidates(
                registries, input, row, cost, seed, direction, salt);
        if (input.is(Items.BOOK) && candidates.size() > 1) {
            net.minecraft.util.RandomSource bookRandom = net.minecraft.util.RandomSource.create((long) (seed + row));
            candidates = new java.util.ArrayList<>(candidates);
            candidates.remove(bookRandom.nextInt(candidates.size()));
        }
        return List.copyOf(candidates);
    }

    private Candidates store(int row, int cost, Direction direction, long salt, List<EnchantmentInstance> candidates) {
        Candidates snapshot = new Candidates(direction, salt, candidates, ++epoch);
        revision++;
        rows[row] = new RowState(cost, snapshot);
        return snapshot;
    }

    public long revision() {
        return revision;
    }

    public Candidates getSnapshot(int row) {
        return EnchantingRefreshState.isValidRow(row) ? rows[row] == null ? null : rows[row].candidates() : null;
    }

    private void recalculate() {
        menu.getSlot(1).setChanged();
        menu.broadcastChanges();
    }
}
