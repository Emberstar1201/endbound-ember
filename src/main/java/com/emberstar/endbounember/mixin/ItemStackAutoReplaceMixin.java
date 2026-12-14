package com.emberstar.endbounember.mixin;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.emberstar.endbounember.Config;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

@Mixin(ItemStack.class)
public abstract class ItemStackAutoReplaceMixin {
    @WrapOperation(
            method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V")
    )
    private void endboundEmber$replaceAfterBreak(Consumer<Item> onBreak, Object brokenItem,
            Operation<Void> original, @Local(argsOnly = true) LivingEntity owner) {
        ItemStack brokenStack = (ItemStack) (Object) this;
        if (owner instanceof ServerPlayer player && Config.AUTO_REPLACE_ENABLED.get()
                && brokenStack.isEmpty() && player.getMainHandItem() == brokenStack) {
            Inventory inventory = player.getInventory();
            int selected = inventory.selected;
            Item item = (Item) brokenItem;
            var server = player.server;
            // 等破损回调和外层的持物清理结束，再给原槽位补位，避免新工具被后续清理一起清掉。
            server.tell(new TickTask(server.getTickCount(), () -> {
                if (player.isRemoved() || !inventory.getItem(selected).isEmpty()) return;
                for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
                    if (slot == selected) continue;
                    ItemStack candidate = inventory.getItem(slot);
                    if (candidate.isEmpty() || candidate.getItem() != item || !candidate.isDamageableItem()
                            || candidate.getDamageValue() >= candidate.getMaxDamage()) continue;

                    inventory.setItem(selected, candidate.split(1));
                    return;
                }
            }));
        }
        original.call(onBreak, brokenItem);
    }
}
