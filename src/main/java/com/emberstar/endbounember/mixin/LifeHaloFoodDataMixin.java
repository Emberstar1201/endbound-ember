package com.emberstar.endbounember.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.emberstar.endbounember.item.LifeHaloEvents;
import com.emberstar.endbounember.item.TalentWeb;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;

/** 只拦截生命环佩戴者的食物消耗；不替换 FoodData，也不拦截 NBT 的字段载入。 */
@Mixin(FoodData.class)
public abstract class LifeHaloFoodDataMixin implements LifeHaloEvents.PlayerFoodData {
    @Shadow private int foodLevel;
    @Shadow private float saturationLevel;
    @Shadow private float exhaustionLevel;
    @Unique private Player endboundEmber$player;

    @Override
    public void endboundEmber$setPlayer(Player player) {
        this.endboundEmber$player = player;
    }

    @Unique
    private boolean endboundEmber$preservesFood() {
        return this.endboundEmber$player != null
                && LifeHaloEvents.preventsHungerConsumption(this.endboundEmber$player);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void endboundEmber$beforeFoodTick(Player player, CallbackInfo ci) {
        this.endboundEmber$player = player;
        // 原版 tick 直接修改字段；扣除前清空消耗即可保留自然回血、饥饿计时及同步逻辑。
        if (endboundEmber$preservesFood()) this.exhaustionLevel = 0.0F;
    }

    // 1.21.1 中第一次 addExhaustion 是满饥饿且有饱和度时的快速自然回血，第二次是普通回血。
    @ModifyArg(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/food/FoodData;addExhaustion(F)V", ordinal = 0), index = 0)
    private float endboundEmber$reduceFastRegenExhaustion(float amount) {
        return endboundEmber$player instanceof ServerPlayer player
                && (TalentWeb.unlocked(player) & TalentWeb.EXPLORATION) != 0 ? amount * 0.75F : amount;
    }

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$stopExhaustion(float amount, CallbackInfo ci) {
        if (amount > 0.0F && endboundEmber$preservesFood()) {
            this.exhaustionLevel = 0.0F;
            ci.cancel();
        }
    }

    @Inject(method = "setExhaustion", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$stopDirectExhaustion(float amount, CallbackInfo ci) {
        if (amount > 0.0F && endboundEmber$preservesFood()) {
            this.exhaustionLevel = 0.0F;
            ci.cancel();
        }
    }

    @Inject(method = "setFoodLevel", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$stopFoodDecrease(int amount, CallbackInfo ci) {
        if (amount < this.foodLevel && endboundEmber$preservesFood()) ci.cancel();
    }

    @Inject(method = "setSaturation", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$stopSaturationDecrease(float amount, CallbackInfo ci) {
        if (amount < this.saturationLevel && endboundEmber$preservesFood()) ci.cancel();
    }
}
