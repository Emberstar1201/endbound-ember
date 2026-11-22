package com.emberstar.endbounember.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.enchantment.EnchantingTableRules;

import net.minecraft.core.RegistryAccess;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuMixin implements EnchantingTableRules.MenuAccess {
    @Shadow @Final private RandomSource random;

    @Override
    public List<EnchantmentInstance> endboundEmber$getEnchantmentCandidates(
            RegistryAccess registryAccess, ItemStack stack, int slot, int cost, int seed) {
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
        if (Config.BETTER_LUCK_ENCHANTMENT.get()) {
            EnchantmentMenu menu = (EnchantmentMenu) (Object) this;
            cir.setReturnValue(endboundEmber$getEnchantmentCandidates(
                    registryAccess, stack, slot, cost, menu.getEnchantmentSeed()));
        }
    }

    @Inject(method = "slotsChanged", at = @At("TAIL"))
    private void endboundEmber$clearUnavailableRows(Container inventory, CallbackInfo ci) {
        if (!Config.BETTER_LUCK_ENCHANTMENT.get()) return;

        EnchantmentMenu menu = (EnchantmentMenu) (Object) this;
        boolean changed = false;
        for (int row = 0; row < menu.costs.length; row++) {
            if (menu.costs[row] > 0 && menu.enchantClue[row] < 0) {
                menu.costs[row] = 0;
                menu.enchantClue[row] = -1;
                menu.levelClue[row] = -1;
                changed = true;
            }
        }
        if (changed) menu.broadcastChanges();
    }

    @Inject(method = "clickMenuButton", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$validateInput(Player player, int id, CallbackInfoReturnable<Boolean> cir) {
        if (id < 0 || id >= 3) return;

        EnchantmentMenu menu = (EnchantmentMenu) (Object) this;
        if (Config.BETTER_LUCK_ENCHANTMENT.get()) {
            if (!EnchantingTableRules.canUse(menu.getSlot(0).getItem()) || menu.costs[id] <= 0
                    || endboundEmber$getEnchantmentCandidates(player.level().registryAccess(),
                            menu.getSlot(0).getItem(), id, menu.costs[id], menu.getEnchantmentSeed()).isEmpty()) {
                cir.setReturnValue(false);
            }
        }
    }
}
