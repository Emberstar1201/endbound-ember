package com.emberstar.endbounember.mixin;

import java.util.function.BiConsumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.emberstar.endbounember.world.TimeHaloSkills;
import com.emberstar.endbounember.world.TimeStopScheduledTicks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.ticks.LevelTicks;

/**
 * 时间暂停：落在暂停范围内的非玩家实体整 tick 跳过，
 * 既不动也不结算 AI，等价于被冻结；该范围内的区块随机刻也一并停住。
 * 玩家自身不受影响，弹射物保留原有动量，解除暂停后继续飞行。
 * 参考来源：Time Stop Clock / Suel_ki 2025 MIT；完整许可见 THIRD-PARTY-NOTICES.md。
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelTimeStopMixin {

    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void endbound$freezeEntity(Entity entity, CallbackInfo ci) {
        if (TimeHaloSkills.isFrozen((ServerLevel) (Object) this, entity)) {
            ci.cancel();
        }
    }

    /** 乘客走独立更新路径，必须判断第二个实体（乘客），而非其载具。 */
    @Inject(method = "tickPassenger(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true)
    private void endbound$freezePassenger(Entity vehicle, Entity passenger, CallbackInfo ci) {
        if (TimeHaloSkills.isFrozen((ServerLevel) (Object) this, passenger)) {
            ci.cancel();
        }
    }

    /** 同时拦截方块、流体两处调用，补偿冻结延迟后仍执行原版计划刻流程。 */
    @Redirect(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/ticks/LevelTicks;tick(JILjava/util/function/BiConsumer;)V"),
            require = 2, allow = 2)
    private <T> void endbound$prepareScheduledTicks(LevelTicks<T> ticks, long gameTime,
            int maxAllowedTicks, BiConsumer<BlockPos, T> ticker) {
        ((TimeStopScheduledTicks) ticks).prepareFreeze((ServerLevel) (Object) this, gameTime);
        ticks.tick(gameTime, maxAllowedTicks, ticker);
    }

    /** 冻结范围内的区块随机刻：作物、流体、降雪等不再推进 */
    @Inject(method = "tickChunk", at = @At("HEAD"), cancellable = true)
    private void endbound$freezeChunk(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        if (TimeHaloSkills.isChunkFrozen((ServerLevel) (Object) this, chunk.getPos())) {
            ci.cancel();
        }
    }
}
