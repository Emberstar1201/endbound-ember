package com.emberstar.endbounember.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.emberstar.endbounember.item.LifeHaloEvents;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;

/** 在构造完成和公开访问时绑定玩家，覆盖首次 tick 前与重生替换后的直接 setter 调用。 */
@Mixin(Player.class)
public abstract class LifeHaloPlayerFoodDataMixin {
    @Shadow protected FoodData foodData;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void endboundEmber$bindInitialFoodData(CallbackInfo ci) {
        ((LifeHaloEvents.PlayerFoodData) this.foodData).endboundEmber$setPlayer((Player) (Object) this);
    }

    @Inject(method = "getFoodData", at = @At("RETURN"))
    private void endboundEmber$bindAccessedFoodData(CallbackInfoReturnable<FoodData> cir) {
        ((LifeHaloEvents.PlayerFoodData) cir.getReturnValue()).endboundEmber$setPlayer((Player) (Object) this);
    }
}
