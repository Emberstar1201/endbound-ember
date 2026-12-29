package com.emberstar.endbounember.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 追加伤害结算后恢复原攻击的无敌帧比较值，避免小额附伤改变下一击判定。 */
@Mixin(LivingEntity.class)
public interface LivingEntityDamageAccessor {
    @Accessor("lastHurt")
    float endboundEmber$getLastHurt();

    @Accessor("lastHurt")
    void endboundEmber$setLastHurt(float amount);
}
