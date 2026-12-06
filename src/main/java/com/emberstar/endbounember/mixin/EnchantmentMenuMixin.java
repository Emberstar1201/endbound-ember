package com.emberstar.endbounember.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.enchantment.BetterLuckEnchantmentEvents;
import com.emberstar.endbounember.enchantment.EnchantingMenuState;
import com.emberstar.endbounember.enchantment.EnchantingRefreshState;
import com.emberstar.endbounember.enchantment.EnchantingTableRules;

import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuMixin implements EnchantingTableRules.MenuAccess, EnchantingMenuState.Access {
    @Shadow @Final private RandomSource random;
    @Unique private Player endboundEmber$owner;
    @Shadow public int[] costs;
    @Shadow public int[] enchantClue;
    @Shadow public int[] levelClue;
    @Unique private EnchantingMenuState endboundEmber$state;

    @Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V", at = @At("RETURN"))
    private void endboundEmber$captureOwner(int containerId, Inventory inventory,
            net.minecraft.world.inventory.ContainerLevelAccess access, CallbackInfo ci) {
        endboundEmber$owner = inventory.player;
    }

    @Override
    public EnchantingMenuState endboundEmber$getMenuState() {
        if (!(endboundEmber$owner instanceof ServerPlayer player)
                || player.containerMenu != (Object) this || !Config.BETTER_LUCK_ENCHANTMENT.get()) return null;
        if (endboundEmber$state == null) {
            endboundEmber$state = new EnchantingMenuState(player, (EnchantmentMenu) (Object) this);
        }
        return endboundEmber$state;
    }

    @Override
    public List<EnchantmentInstance> endboundEmber$getEnchantmentCandidates(
            RegistryAccess registryAccess, ItemStack stack, int slot, int cost, int seed) {
        EnchantmentMenu menu = (EnchantmentMenu) (Object) this;
        if (slot >= 0 && slot < 3 && endboundEmber$owner instanceof ServerPlayer player
                && menu.costs[slot] == cost && menu.getEnchantmentSeed() == seed) {
            EnchantingMenuState state = endboundEmber$getMenuState();
            if (state != null) {
                EnchantingMenuState.Candidates candidates = state.getOrCreate(registryAccess, stack, slot, cost, seed);
                if (candidates != null) return candidates.candidates();
                return List.of();
            }
        }
        return EnchantingTableRules.generateCandidates(registryAccess, stack, slot, cost, seed, this.random);
    }

    @Redirect(
            method = "slotsChanged(Lnet/minecraft/world/Container;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isEnchantable()Z"))
    private boolean endboundEmber$allowAlreadyEnchantedItems(ItemStack stack) {
        return Config.BETTER_LUCK_ENCHANTMENT.get() ? EnchantingTableRules.canUse(stack) : stack.isEnchantable();
    }

    @Inject(method = "getEnchantmentList", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$generateCandidates(RegistryAccess registryAccess, ItemStack stack, int slot, int cost,
            CallbackInfoReturnable<List<EnchantmentInstance>> cir) {
        if (!Config.BETTER_LUCK_ENCHANTMENT.get()) return;
        EnchantmentMenu menu = (EnchantmentMenu) (Object) this;
        EnchantingMenuState state = endboundEmber$owner instanceof ServerPlayer player
                ? EnchantingMenuState.get(player) : null;
        if (state == null || !state.isCommitInProgress(slot)) {
            cir.setReturnValue(List.of());
            return;
        }
        EnchantingMenuState.Candidates snapshot = state.snapshotForCommit(slot);
        if (snapshot == null || slot < 0 || slot >= 3 || cost != menu.costs[slot]
                || !ItemStack.matches(stack, menu.getSlot(0).getItem())) {
            cir.setReturnValue(List.of());
            return;
        }
        cir.setReturnValue(snapshot.candidates());
    }

    @Inject(method = "lambda$slotsChanged$0", at = @At(value = "HEAD"), cancellable = true)
    private void endboundEmber$stableLevelAndSeededRows(ItemStack stack, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, CallbackInfo ci) {
        if (!Config.BETTER_LUCK_ENCHANTMENT.get()
                || !(endboundEmber$owner instanceof ServerPlayer player)) return;
        if (!EnchantingTableRules.canUse(stack)) {
            for (int row = 0; row < 3; row++) {
                costs[row] = 0;
                enchantClue[row] = -1;
                levelClue[row] = -1;
            }
            ((EnchantmentMenu) (Object) this).broadcastChanges();
            ci.cancel();
            return;
        }
        EnchantingMenuState state = endboundEmber$getMenuState();
        if (state != null) state.syncInput();
        float power = 0;
        for (net.minecraft.core.BlockPos offset : net.minecraft.world.level.block.EnchantingTableBlock.BOOKSHELF_OFFSETS) {
            if (net.minecraft.world.level.block.EnchantingTableBlock.isValidBookShelf(level, pos, offset)) {
                power += level.getBlockState(pos.offset(offset)).getEnchantPowerBonus(level, pos.offset(offset));
            }
        }
        int bookshelfPower = (int) power;
        int[] vanillaCosts = new int[3];
        for (int row = 0; row < 3; row++) {
            random.setSeed((long) ((EnchantmentMenu) (Object) this).getEnchantmentSeed());
            vanillaCosts[row] = EnchantmentHelper.getEnchantmentCost(random, row, bookshelfPower, stack);
            if (vanillaCosts[row] < row + 1) vanillaCosts[row] = 0;
            costs[row] = BetterLuckEnchantmentEvents.getStableLevel(vanillaCosts[row], row, bookshelfPower,
                    ((EnchantmentMenu) (Object) this).getEnchantmentSeed());
            enchantClue[row] = -1;
            levelClue[row] = -1;
            if (costs[row] <= 0) continue;
            List<EnchantmentInstance> candidates = endboundEmber$getEnchantmentCandidates(
                    player.registryAccess(), stack, row, costs[row], ((EnchantmentMenu) (Object) this).getEnchantmentSeed());
            if (candidates.isEmpty()) {
                costs[row] = 0;
                continue;
            }
            EnchantmentInstance clue = candidates.get(random.nextInt(candidates.size()));
            enchantClue[row] = player.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .asHolderIdMap().getId(clue.enchantment);
            levelClue[row] = clue.level;
        }
        ((EnchantmentMenu) (Object) this).broadcastChanges();
        ci.cancel();
    }

    @Inject(method = "lambda$clickMenuButton$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;onEnchantmentPerformed(Lnet/minecraft/world/item/ItemStack;I)V"))
    private void endboundEmber$resetCycleAfterEnchant(ItemStack stack, int cost, Player player, int row,
            ItemStack lapis, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            CallbackInfo ci) {
        if (Config.BETTER_LUCK_ENCHANTMENT.get() && player instanceof ServerPlayer serverPlayer) {
            EnchantingRefreshState.resetCycle(serverPlayer);
            EnchantingMenuState state = (EnchantingMenuState) endboundEmber$state;
            if (state != null) state.invalidateAfterEnchant();
        }
    }

    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$requireRevisionGuard(Player player, int id, CallbackInfoReturnable<Boolean> cir) {
        if (!Config.BETTER_LUCK_ENCHANTMENT.get() || id < 0 || id >= 3) return;
        if (!(player instanceof ServerPlayer serverPlayer)) {
            cir.setReturnValue(false);
            return;
        }
        EnchantingMenuState state = EnchantingMenuState.get(serverPlayer);
        if (state == null || !state.isCommitInProgress(id)) cir.setReturnValue(false);
    }

}
