package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.UtilityExpansionHooks;
import com.emberstar.endbounember.item.TalentWeb;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FishingHook.class)
public abstract class UtilityExpansionFishingHookMixin implements UtilityExpansionHooks.LureCarrier {
    @Shadow private int timeUntilLured;
    @Shadow private int timeUntilHooked;
    @Unique private int endboundEmber$utilityLureLevel;

    @Override
    public void endboundEmber$setUtilityLureLevel(int level) {
        this.endboundEmber$utilityLureLevel = Math.clamp(level, 0, 5);
    }

    // 1.21.1: PUTFIELD writes are reset, decrement, random initial wait, vanilla lure subtraction.
    // Only transform the final initialization write, never the per-tick decrement.
    @Inject(method = "catchingFish", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/projectile/FishingHook;timeUntilLured:I",
            opcode = 181, ordinal = 3, shift = At.Shift.AFTER), require = 1, allow = 1)
    private void endboundEmber$shorterWait(BlockPos pos, CallbackInfo ci) {
        if (endboundEmber$utilityLureLevel > 0) {
            timeUntilLured = Math.max(1, (int) Math.floor(timeUntilLured * (1.0 - 0.1 * endboundEmber$utilityLureLevel)));
        }
        if (timeUntilLured > 0 && endboundEmber$hasAngling()) {
            timeUntilLured = Math.max(1, timeUntilLured / 2);
        }
    }

    @Inject(method = "catchingFish", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/projectile/FishingHook;timeUntilHooked:I",
            opcode = 181, ordinal = 2, shift = At.Shift.AFTER), require = 1, allow = 1)
    private void endboundEmber$fishApproach(BlockPos pos, CallbackInfo ci) {
        if (endboundEmber$hasAngling()) timeUntilHooked = Math.max(1, timeUntilHooked / 2);
    }

    @Unique
    private boolean endboundEmber$hasAngling() {
        return ((FishingHook) (Object) this).getPlayerOwner() instanceof ServerPlayer player
                && TalentWeb.has(player, TalentWeb.GATHERING_FISH);
    }

    @ModifyExpressionValue(method = "retrieve", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItems(Lnet/minecraft/world/level/storage/loot/LootParams;)Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"),
            require = 1, allow = 1)
    private ObjectArrayList<ItemStack> endboundEmber$extraCatch(ObjectArrayList<ItemStack> drops) {
        if (((FishingHook) (Object) this).getPlayerOwner() instanceof ServerPlayer player
                && TalentWeb.has(player, TalentWeb.GATHERING_FISH) && player.getRandom().nextBoolean()) {
            for (int i = 0, size = drops.size(); i < size; i++) drops.add(drops.get(i).copy());
        }
        return drops;
    }
}
