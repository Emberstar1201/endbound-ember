package com.emberstar.endbounember.mixin;

import java.util.List;
import java.util.function.LongPredicate;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.emberstar.endbounember.world.TimeHaloSkills;
import com.emberstar.endbounember.world.TimeStopScheduledTicks;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;

/**
 * 局部时停：保留冻结区块的计划刻，并逐实际 tick 补偿剩余延迟。
 * 参考来源：Time Stop Clock / Suel_ki 2025 MIT；完整许可见 THIRD-PARTY-NOTICES.md。
 */
@Mixin(LevelTicks.class)
public abstract class LevelTicksTimeStopMixin<T> implements TimeStopScheduledTicks {

    @Shadow
    @Final
    private Long2ObjectMap<LevelChunkTicks<T>> allContainers;

    @Shadow
    @Final
    private Long2LongMap nextTickForContainer;

    @Unique
    private ServerLevel endbound$owner;

    @Override
    public void prepareFreeze(ServerLevel owner, long gameTime) {
        this.endbound$owner = owner;
        if (!TimeHaloSkills.hasFrozenChunks(owner)) return;
        // 两种计划刻各在原版实际 tick 前调用一次，统一补偿 1，不计算 gameTime 差值。
        // gameTime 仅保留调用契约，避免 /time set 的时间跳变被误当成冻结时长。
        for (Long2ObjectMap.Entry<LevelChunkTicks<T>> entry : this.allContainers.long2ObjectEntrySet()) {
            long key = entry.getLongKey();
            if (!TimeHaloSkills.isChunkFrozen(owner, new ChunkPos(key))) {
                continue;
            }

            LevelChunkTicks<T> container = entry.getValue();
            List<ScheduledTick<T>> snapshot = container.getAll().toList();
            if (snapshot.isEmpty()) {
                continue;
            }

            // 先完整快照再清除，避免遍历时修改；使用原版接口同步位置去重集合。
            // 仅处理已注册容器中的活动队列，不加载区块，也不展开未解包的 pending。
            container.removeIf(tick -> true);
            for (ScheduledTick<T> tick : snapshot) {
                container.schedule(new ScheduledTick<>(
                        tick.type(), tick.pos(), tick.triggerTick() + 1L,
                        tick.priority(), tick.subTickOrder()));
            }

            // 重建后显式刷新队首索引，防止旧时间戳影响原版容器收集。
            ScheduledTick<T> next = container.peek();
            if (next != null) {
                this.nextTickForContainer.put(key, next.triggerTick());
            } else {
                this.nextTickForContainer.remove(key);
            }
        }
    }

    @Redirect(method = "sortContainersToTick(J)V", at = @At(value = "INVOKE",
            target = "Ljava/util/function/LongPredicate;test(J)Z"))
    private boolean endbound$canCollectContainer(LongPredicate original, long key) {
        // 保留原版可执行判定；已到期的冻结刻留在原容器，不能出队后再取消回调。
        return original.test(key)
                && (this.endbound$owner == null
                        || !TimeHaloSkills.isChunkFrozen(this.endbound$owner, new ChunkPos(key)));
    }
}
