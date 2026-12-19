package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmithingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SmithingMenu.class)
public abstract class SmithingMenuDawnAmuletMixin {
    @Shadow private RecipeHolder<SmithingRecipe> selectedRecipe;

    @Unique
    private Item endboundEmber$preservedAddition;

    @Inject(method = "onTake", at = @At("HEAD"))
    private void endboundEmber$captureDawnRecipe(Player player, ItemStack stack, CallbackInfo ci) {
        this.endboundEmber$preservedAddition = null;
        if (this.selectedRecipe == null) {
            return;
        }
        ResourceLocation id = this.selectedRecipe.id();
        if (!id.getNamespace().equals("endbound_ember")) {
            return;
        }
        // 记录本次锻造应保留在添加物槽的护符类型，未命中的配方不保留。
        if (!switch (id.getPath()) {
            case "dawn_helmet", "dawn_chestplate", "dawn_leggings", "dawn_boots", "dawn_spear", "dawn_break" -> true;
            default -> false;
        }) {
            return;
        }
        Item addition = ((SmithingMenu) (Object) this).getSlot(SmithingMenu.ADDITIONAL_SLOT).getItem().getItem();
        // Capture before consuming inputs: each consumption can refresh selectedRecipe.
        if (addition == EndboundEmber.DAWN_AMULET.get()
                || addition == EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get()) {
            this.endboundEmber$preservedAddition = addition;
        }
    }

    @Inject(method = "shrinkStackInSlot", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$skipDawnAmuletConsumption(int index, CallbackInfo ci) {
        if (index == SmithingMenu.ADDITIONAL_SLOT && this.endboundEmber$preservedAddition != null
                && ((SmithingMenu) (Object) this).getSlot(index).getItem()
                        .is(this.endboundEmber$preservedAddition)) {
            // Leave the original stack and all of its components in the addition slot.
            ci.cancel();
        }
    }

    @Inject(method = "onTake", at = @At("RETURN"))
    private void endboundEmber$clearDawnRecipe(Player player, ItemStack stack, CallbackInfo ci) {
        this.endboundEmber$preservedAddition = null;
    }
}
