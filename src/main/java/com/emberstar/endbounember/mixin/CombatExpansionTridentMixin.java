package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.CombatExpansionHooks;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ThrownTrident.class)
public abstract class CombatExpansionTridentMixin {
    // 1.21.1 tick中唯一setDeltaMovement(Vec3)是忠诚返回分支；不会放大飞出速度。
    @ModifyArg(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/ThrownTrident;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"), index = 0)
    private Vec3 endboundEmber$loyaltyMovement(Vec3 vanilla) {
        return CombatExpansionHooks.loyaltyMovement((ThrownTrident)(Object)this, vanilla);
    }
}
