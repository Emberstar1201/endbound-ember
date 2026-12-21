package com.emberstar.endbounember.menu;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.block.DisenchantmentTableBlockEntity;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * 界面布局及默认合并、拆分规则适配自 River Quinn（HatanoKawa）的 EnchantmentCustomTable（声明 MIT）。
 * 上游来源与许可原文见 THIRD-PARTY-NOTICES.md；方块外观仍保留 Cursee Development 的原有资源。
 */
public class DisenchantmentTableMenu extends AbstractContainerMenu {
    public static final int PREVIOUS_PAGE = 0;
    public static final int NEXT_PAGE = 1;
    public static final int EXPORT_ALL = 2;
    private static final int GENERATED_START = 2;
    private static final int PAGE_SIZE = 24;
    private static final int PLAYER_START = GENERATED_START + PAGE_SIZE;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final Pair<ResourceLocation, ResourceLocation> BOOK_ICON = Pair.of(
            InventoryMenu.BLOCK_ATLAS,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "item/empty_slot_book"));

    private final Container input;
    private final SimpleContainer bookInput = new SimpleContainer(1);
    private final SimpleContainer previews = new SimpleContainer(PAGE_SIZE);
    private final ContainerLevelAccess access;
    private final Player owner;
    private final List<ItemStack> generated = new ArrayList<>();
    private ItemStack lastInput = ItemStack.EMPTY;
    private int currentPage;
    private int totalPages;

    public DisenchantmentTableMenu(int id, Inventory inventory, FriendlyByteBuf buffer) {
        this(id, inventory, new SimpleContainer(3), buffer.readBlockPos());
    }

    public DisenchantmentTableMenu(int id, Inventory inventory, Container input,
            DisenchantmentTableBlockEntity blockEntity, BlockPos pos) {
        this(id, inventory, input, pos);
    }

    public DisenchantmentTableMenu(int id, Inventory inventory, Container input, BlockPos pos) {
        super(EndboundEmber.DISENCHANTMENT_TABLE_MENU.get(), id);
        this.input = input;
        this.owner = inventory.player;
        this.access = ContainerLevelAccess.create(owner.level(), pos);
        addSlot(new Slot(input, 0, 8, 8) {
            @Override public int getMaxStackSize() { return 1; }
        });
        addSlot(new Slot(bookInput, 0, 42, 8) {
            @Override public boolean mayPlace(ItemStack stack) { return canMerge(stack); }
            @Override public int getMaxStackSize() { return 1; }
            @Override public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() { return BOOK_ICON; }
        });
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 6; column++) {
                addSlot(new Slot(previews, row * 6 + column, 61 + column * 18, 8 + row * 18) {
                    // 预览不是库存。所有取出和替换在 clicked/quickMoveStack 内原子结算，
                    // 禁止原版拖拽、双击收集、数字键等旁路直接把预览当作真实物品搬走。
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                    @Override public boolean mayPickup(Player player) { return false; }
                    @Override public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() { return BOOK_ICON; }
                });
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        }
        addDataSlot(new DataSlot() {
            @Override public int get() { return currentPage; }
            @Override public void set(int value) { currentPage = value; }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return totalPages; }
            @Override public void set(int value) { totalPages = value; }
        });
        if (!owner.level().isClientSide) refreshFromInput(true);
    }

    public int currentPage() { return currentPage; }
    public int totalPages() { return totalPages; }

    private static ItemEnchantments enchantments(ItemStack stack) {
        return EnchantmentHelper.getEnchantmentsForCrafting(stack);
    }

    private static ItemStack book(Holder<Enchantment> enchantment, int level) {
        ItemStack result = new ItemStack(Items.ENCHANTED_BOOK);
        result.enchant(enchantment, level);
        return result;
    }

    private boolean canMerge(ItemStack stack) {
        return !input.getItem(0).isEmpty() && stack.is(Items.ENCHANTED_BOOK) && !enchantments(stack).isEmpty();
    }

    /** 上游默认规则：同名附魔等级相加，不执行原版铁砧的互斥、适用物品或最高等级限制。 */
    private ItemEnchantments merged(ItemEnchantments base, ItemStack added) {
        ItemEnchantments.Mutable result = new ItemEnchantments.Mutable(base);
        for (var entry : enchantments(added).entrySet()) {
            result.set(entry.getKey(), base.getLevel(entry.getKey()) + entry.getIntValue());
        }
        return result.toImmutable();
    }

    private void replaceEnchantments(ItemEnchantments value) {
        ItemStack target = input.getItem(0);
        target.set(EnchantmentHelper.getComponentType(target), value);
        input.setChanged();
    }

    /**
     * 右侧槽位只存展示副本，不保存进方块 NBT。单附魔书沿用上游默认拆分：
     * 反复取剩余等级的一半，重复等级只显示一次；普通物品、多附魔书则一项附魔对应一本书。
     */
    private void refreshFromInput(boolean resetPage) {
        generated.clear();
        ItemStack target = input.getItem(0);
        ItemEnchantments values = enchantments(target);
        if (target.is(Items.ENCHANTED_BOOK) && values.size() == 1) {
            var entry = values.entrySet().iterator().next();
            int remaining = entry.getIntValue();
            List<Integer> seen = new ArrayList<>();
            while (remaining > 1) {
                int level = remaining / 2;
                if (!seen.contains(level)) {
                    seen.add(level);
                    generated.add(book(entry.getKey(), level));
                }
                remaining -= level;
            }
        } else {
            for (var entry : values.entrySet()) generated.add(book(entry.getKey(), entry.getIntValue()));
        }
        totalPages = target.isEmpty() ? 0 : Math.max(1, (generated.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        currentPage = resetPage ? 0 : Math.max(0, Math.min(currentPage, totalPages - 1));
        lastInput = target.copy();
        showPage();
    }

    private void showPage() {
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = currentPage * PAGE_SIZE + i;
            previews.setItem(i, index < generated.size() ? generated.get(index).copy() : ItemStack.EMPTY);
        }
    }

    private void refreshIfChanged() {
        if (!ItemStack.matches(lastInput, input.getItem(0))) refreshFromInput(true);
    }

    private void playUseSound() {
        access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE,
                SoundSource.BLOCKS, 1.0F, 1.0F));
    }

    @Override
    public void broadcastChanges() {
        if (!owner.level().isClientSide) {
            refreshIfChanged();
            ItemStack added = bookInput.getItem(0);
            if (canMerge(added)) {
                replaceEnchantments(merged(enchantments(input.getItem(0)), added));
                bookInput.removeItem(0, 1);
                refreshFromInput(false);
                playUseSound();
            }
        }
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (player != owner || player.level().isClientSide || !stillValid(player)) return false;
        refreshIfChanged();
        switch (button) {
            case PREVIOUS_PAGE -> currentPage = Math.max(0, currentPage - 1);
            case NEXT_PAGE -> currentPage = Math.max(0, Math.min(currentPage + 1, totalPages - 1));
            case EXPORT_ALL -> {
                ItemStack target = input.getItem(0);
                ItemEnchantments values = enchantments(target);
                if (target.is(Items.ENCHANTED_BOOK)) {
                    player.getInventory().placeItemBackInInventory(input.removeItemNoUpdate(0));
                    input.setChanged();
                } else if (!target.isEmpty() && !values.isEmpty()) {
                    ItemStack result = new ItemStack(Items.ENCHANTED_BOOK);
                    result.set(EnchantmentHelper.getComponentType(result), values);
                    replaceEnchantments(ItemEnchantments.EMPTY);
                    player.getInventory().placeItemBackInInventory(result);
                } else {
                    return false;
                }
                refreshFromInput(true);
                playUseSound();
            }
            default -> { return false; }
        }
        showPage();
        broadcastChanges();
        return true;
    }

    private boolean isGenerated(int index) {
        return index >= GENERATED_START && index < PLAYER_START;
    }

    private ItemStack generatedBook(int slot) {
        return previews.getItem(slot - GENERATED_START).copy();
    }

    private ItemEnchantments subtract(ItemStack output) {
        ItemEnchantments.Mutable result = new ItemEnchantments.Mutable(enchantments(input.getItem(0)));
        for (var entry : enchantments(output).entrySet()) {
            result.set(entry.getKey(), result.getLevel(entry.getKey()) - entry.getIntValue());
        }
        return result.toImmutable();
    }

    private void commitRemoval(int slot, ItemEnchantments remaining) {
        replaceEnchantments(remaining);
        int pageCount = Math.max(1, (remaining.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if ((input.getItem(0).is(Items.ENCHANTED_BOOK) && remaining.size() == 1) || pageCount != totalPages) {
            refreshFromInput(false);
        } else {
            int index = currentPage * PAGE_SIZE + slot - GENERATED_START;
            if (index < generated.size()) generated.set(index, ItemStack.EMPTY);
            lastInput = input.getItem(0).copy();
            showPage();
        }
        playUseSound();
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (!isGenerated(slot)) {
            super.clicked(slot, button, type, player);
            return;
        }
        // 派生预览的真值只在服务端计算。客户端等待容器同步，不能信任客户端提交的物品/附魔等级。
        if (player != owner || player.level().isClientSide || !stillValid(player)) return;
        refreshIfChanged();
        ItemStack output = generatedBook(slot);
        if (type == ClickType.QUICK_MOVE) {
            quickMoveStack(player, slot);
        } else if (type == ClickType.PICKUP && (button == 0 || button == 1)) {
            ItemStack carried = getCarried();
            if (carried.isEmpty()) {
                if (output.isEmpty()) return;
                ItemEnchantments remaining = subtract(output);
                setCarried(output);
                commitRemoval(slot, remaining);
            } else if (canMerge(carried)) {
                // 替换不同附魔时返回原书；含同名附魔时直接合并，不能额外复制出原来的附魔书。
                boolean duplicate = enchantments(output).keySet().stream()
                        .anyMatch(key -> enchantments(carried).getLevel(key) > 0);
                ItemEnchantments base = output.isEmpty() || duplicate
                        ? enchantments(input.getItem(0)) : subtract(output);
                replaceEnchantments(merged(base, carried));
                carried.shrink(1);
                if (!output.isEmpty() && !duplicate) {
                    if (carried.isEmpty()) setCarried(output);
                    else player.getInventory().placeItemBackInInventory(output);
                }
                refreshFromInput(false);
                playUseSound();
            }
        } else if (type == ClickType.THROW && getCarried().isEmpty() && !output.isEmpty()) {
            ItemEnchantments remaining = subtract(output);
            commitRemoval(slot, remaining);
            player.drop(output, true);
        } else if (type == ClickType.SWAP && (button >= 0 && button < 9 || button == 40)) {
            ItemStack hotbar = player.getInventory().getItem(button);
            if (hotbar.isEmpty() && !output.isEmpty()) {
                ItemEnchantments remaining = subtract(output);
                player.getInventory().setItem(button, output);
                commitRemoval(slot, remaining);
            }
        }
        broadcastChanges();
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !isGenerated(slot.index) && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (player.level().isClientSide || player != owner || !stillValid(player)
                || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        refreshIfChanged();
        if (isGenerated(index)) {
            ItemStack output = generatedBook(index);
            if (output.isEmpty()) return ItemStack.EMPTY;
            ItemEnchantments remaining = subtract(output);
            ItemStack moving = output.copy();
            if (!moveItemStackTo(moving, PLAYER_START, slots.size(), true)) return ItemStack.EMPTY;
            commitRemoval(index, remaining);
            // 返回空使原版 QUICK_MOVE 的循环不在刷新后继续搬走另一条派生预览。
            return ItemStack.EMPTY;
        }
        Slot source = slots.get(index);
        if (!source.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = source.getItem();
        ItemStack original = stack.copy();
        if (index < GENERATED_START) {
            if (!moveItemStackTo(stack, PLAYER_START, slots.size(), true)) return ItemStack.EMPTY;
        } else if (input.getItem(0).isEmpty()) {
            if (!moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        } else if (canMerge(stack)) {
            replaceEnchantments(merged(enchantments(input.getItem(0)), stack));
            stack.shrink(1);
            refreshFromInput(false);
            playUseSound();
        } else if (index < HOTBAR_START) {
            if (!moveItemStackTo(stack, HOTBAR_START, slots.size(), false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) source.set(ItemStack.EMPTY);
        else source.setChanged();
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        source.onTake(player, stack);
        refreshIfChanged();
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return AbstractContainerMenu.stillValid(access, player, EndboundEmber.DISENCHANTMENT_TABLE.get());
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) clearContainer(player, bookInput);
    }
}
