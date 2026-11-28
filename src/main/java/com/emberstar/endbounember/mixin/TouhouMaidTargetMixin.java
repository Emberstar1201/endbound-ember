package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.entity.ZombieGirl;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 车万女仆可选适配：在统一选敌入口排除少女，不受其亡灵或敌对分类影响。 */
@Pseudo
@Mixin(targets = "com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid", remap = false)
public abstract class TouhouMaidTargetMixin {
    @Inject(method = "canAttack(Lnet/minecraft/world/entity/LivingEntity;)Z",
            remap = true, at = @At("HEAD"), cancellable = true)
    private void endboundEmber$excludeGirls(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        // 三类少女共用基类；野生与驯服个体都跳过，避免 Brain AI 因敌对分类反复锁定她们。
        if (target instanceof ZombieGirl) {
            cir.setReturnValue(false);
        }
    }
}
