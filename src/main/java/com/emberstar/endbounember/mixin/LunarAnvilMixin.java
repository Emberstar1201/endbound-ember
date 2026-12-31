package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.world.lunar.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AnvilMenu.class, priority = 800)
public abstract class LunarAnvilMixin extends ItemCombinerMenu {
    protected LunarAnvilMixin(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access) {
        super(type, id, inventory, access);
    }
    @Inject(method = "createResult", at = @At("RETURN"))
    private void endboundEmber$blueAnvil(CallbackInfo ci) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        if (LunarEvents.current(player.level()).isBlue() && !menu.getSlot(2).getItem().isEmpty())
            menu.setMaximumCost(LunarEvents.discountedCost(menu.getCost(), LunarEvents.current(player.level())));
    }
}
