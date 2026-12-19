package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.enchantment.ProtectionExpansion;
import net.minecraft.world.Container;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AnvilMenu.class)
public abstract class AnvilMechanicsMixin {
    @Shadow private String itemName;
    @Unique private boolean endboundEmber$takingExpansion;

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$createExpansion(CallbackInfo ci) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        ItemStack left = menu.getSlot(0).getItem();
        if (!ProtectionExpansion.isExpansionInput(left, menu.getSlot(1).getItem())) return;
        // 独立配方不受铁砧配置、原版费用或改名规则影响，满级明确清空结果。
        menu.setMaximumCost(0);
        menu.repairItemCountCost = 0;
        menu.getSlot(2).set(ProtectionExpansion.expandedCopy(left));
        menu.broadcastChanges();
        ci.cancel();
    }

    @Inject(method = "createResult", at = @At("RETURN"))
    private void endboundEmber$mergeExpansion(CallbackInfo ci) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        // RETURN 也覆盖 NeoForge AnvilUpdateEvent 提前返回的自定义产物。
        ProtectionExpansion.mergeInto(menu.getSlot(2).getItem(),
                menu.getSlot(0).getItem(), menu.getSlot(1).getItem());
    }

    @Inject(method = "onTake", at = @At("HEAD"))
    private void endboundEmber$captureExpansionTake(Player player, ItemStack result, CallbackInfo ci) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        // 清空左槽会同步调用 createResult，因此必须在任何槽位改变前保存本次配方状态。
        this.endboundEmber$takingExpansion = ProtectionExpansion.isExpansionInput(
                menu.getSlot(0).getItem(), menu.getSlot(1).getItem())
                && !ProtectionExpansion.expandedCopy(menu.getSlot(0).getItem()).isEmpty();
    }

    @Redirect(method = "onTake", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/Container;setItem(ILnet/minecraft/world/item/ItemStack;)V"))
    private void endboundEmber$keepSonnet(Container container, int slot, ItemStack stack) {
        // 直接跳过原版右槽清空，不靠背包返还；左槽仍由原版正常消耗。
        if (this.endboundEmber$takingExpansion && slot == 1) return;
        container.setItem(slot, stack);
    }

    @Inject(method = "onTake", at = @At("RETURN"))
    private void endboundEmber$finishExpansionTake(Player player, ItemStack result, CallbackInfo ci) {
        this.endboundEmber$takingExpansion = false;
    }
    @Inject(method = "createResult", at = @At("RETURN"))
    private void endboundEmber$makeRenameFree(CallbackInfo ci) {
        if (!Config.ANVIL_MECHANICS_ENABLED.get()) return;
        AnvilMenu menu = (AnvilMenu) (Object) this;
        if (!menu.getSlot(2).getItem().isEmpty()) {
            if (endboundEmber$isRenameOnly(menu)) {
                menu.setMaximumCost(0);
                menu.broadcastChanges();
                return;
            }
            // 免税铁砧：解除过于昂贵限制后，把界面费用与实际扣费一起封顶到服务器配置值。
            int maxCost = Config.ANVIL_MAX_LEVEL_COST.get();
            if (menu.getCost() > maxCost) {
                menu.setMaximumCost(maxCost);
                menu.broadcastChanges();
            }
        }
    }

    @Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$allowFreeRename(Player player, boolean hasStack,
                                                CallbackInfoReturnable<Boolean> cir) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        if (hasStack && ProtectionExpansion.isExpansionInput(menu.getSlot(0).getItem(), menu.getSlot(1).getItem())
                && !ProtectionExpansion.expandedCopy(menu.getSlot(0).getItem()).isEmpty()) {
            cir.setReturnValue(true);
            return;
        }
        if (!Config.ANVIL_MECHANICS_ENABLED.get()) return;
        if (hasStack && endboundEmber$isRenameOnly(menu)) {
            cir.setReturnValue(true);
        }
    }

    @Redirect(
            method = "createResult",
            slice = @Slice(
                    from = @At(value = "CONSTANT", args = "intValue=40", ordinal = 2),
                    to = @At(value = "FIELD", target = "Lnet/minecraft/core/component/DataComponents;REPAIR_COST:Lnet/minecraft/core/component/DataComponentType;", ordinal = 2)),
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Abilities;instabuild:Z", opcode = Opcodes.GETFIELD),
            require = 1,
            allow = 1)
    private boolean endboundEmber$removeTooExpensiveLimit(Abilities abilities) {
        return abilities.instabuild || Config.ANVIL_MECHANICS_ENABLED.get();
    }

    @Redirect(
            method = "onTake",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;giveExperienceLevels(I)V"))
    private void endboundEmber$skipRenameExperienceCost(Player player, int levels) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        boolean freeRename = Config.ANVIL_MECHANICS_ENABLED.get() && endboundEmber$isRenameOnly(menu);
        player.giveExperienceLevels(this.endboundEmber$takingExpansion || freeRename ? 0 : levels);
    }

    @Redirect(
            method = "onTake",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/CommonHooks;onAnvilRepair(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)F"))
    private float endboundEmber$reduceAnvilDamageChance(Player player, ItemStack result,
                                                        ItemStack left, ItemStack right) {
        float damageChance = CommonHooks.onAnvilRepair(player, result, left, right);
        return Config.ANVIL_MECHANICS_ENABLED.get() ? damageChance * 0.05F : damageChance;
    }

    @Unique
    private boolean endboundEmber$isRenameOnly(AnvilMenu menu) {
        ItemStack input = menu.getSlot(0).getItem();
        if (input.isEmpty() || !menu.getSlot(1).getItem().isEmpty()) return false;
        String newName = this.itemName;
        if (newName != null && !StringUtil.isBlank(newName)) {
            return !newName.equals(input.getHoverName().getString());
        }
        return input.has(DataComponents.CUSTOM_NAME);
    }

}
