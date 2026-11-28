package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.compat.ElytraSlotUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 让原版每 tick 的滑翔状态更新也认可 Curios 槽中的鞘翅。 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityElytraSlotMixin extends Entity {
    protected LivingEntityElytraSlotMixin(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }

    @ModifyArg(
            method = "updateFallFlying",
            at = @At(value = "INVOKE",
                    target = "net/minecraft/world/entity/LivingEntity.setSharedFlag(IZ)V"))
    private boolean endboundEmber$continueCurioElytraFlight(boolean originalValue) {
        LivingEntity entity = (LivingEntity) (Object) this;

        // 原版胸甲鞘翅判定成功时绝不改写结果；仅在原版准备关闭滑翔时检查饰品槽。
        // oldFlag 保证这里只维持已经开始的滑翔，起飞仍由 LocalPlayer 的跳跃流程触发。
        if (originalValue || !ElytraSlotUtil.canElytraFly(entity)) {
            return originalValue;
        }
        return this.getSharedFlag(7)
                && !entity.onGround()
                && !entity.isPassenger()
                && !entity.hasEffect(MobEffects.LEVITATION);
    }
}
