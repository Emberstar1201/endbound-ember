package com.emberstar.endbounember.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.emberstar.endbounember.item.TalentWeb;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/**
 * 战利品箱开启钩子：只在容器本身带战利品表（自然生成）时，于战利品解包并创建菜单后触发宝藏天赋。
 * 玩家放置的普通箱子没有战利品表，不会计数也不会触发。
 */
@Mixin(RandomizableContainerBlockEntity.class)
public abstract class TalentLootChestMixin {
    @Unique
    private boolean endboundEmber$lootTableChest;

    @Inject(method = "createMenu(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/inventory/AbstractContainerMenu;",
            at = @At("HEAD"))
    private void endboundEmber$recordLootChest(int id, Inventory inventory, Player player,
            CallbackInfoReturnable<AbstractContainerMenu> cir) {
        this.endboundEmber$lootTableChest = ((RandomizableContainer) (Object) this).getLootTable() != null;
    }

    @Inject(method = "createMenu(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/inventory/AbstractContainerMenu;",
            at = @At("RETURN"))
    private void endboundEmber$grantTalentTreasure(int id, Inventory inventory, Player player,
            CallbackInfoReturnable<AbstractContainerMenu> cir) {
        if (!this.endboundEmber$lootTableChest) return;
        this.endboundEmber$lootTableChest = false;
        if (cir.getReturnValue() != null && player instanceof ServerPlayer serverPlayer) {
            TalentWeb.onLootChestOpened(serverPlayer, (RandomizableContainer) (Object) this);
        }
    }
}
