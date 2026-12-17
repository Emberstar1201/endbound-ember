package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.CombatExpansionHooks;
import com.emberstar.endbounember.item.TalentWeb;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 攻击前快照落距；攻击结束后在原版重锤速度覆盖之后追加风爆。 */
@Mixin(Player.class)
public abstract class CombatExpansionPlayerMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void endboundEmber$beginAttack(Entity target, CallbackInfo ci) {
        CombatExpansionHooks.beginAttack((Player)(Object)this);
    }

    @ModifyExpressionValue(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getAttackStrengthScale(F)F"), require = 1, allow = 1)
    private float endboundEmber$skyfallAttackStrength(float strength) {
        return (Player) (Object) this instanceof ServerPlayer player
                ? TalentWeb.skyfallAttackStrength(player, strength) : strength;
    }

    @Inject(method = "attack", at = @At("RETURN"))
    private void endboundEmber$finishAttack(Entity target, CallbackInfo ci) {
        CombatExpansionHooks.finishAttack((Player)(Object)this);
    }

    @Inject(method = "startAutoSpinAttack", at = @At("TAIL"))
    private void endboundEmber$beginRiptide(int ticks, float damage, ItemStack stack, CallbackInfo ci) {
        CombatExpansionHooks.beginRiptide((Player)(Object)this, stack);
    }
}
