package com.emberstar.endbounember.world;

import net.minecraft.server.level.ServerLevel;

/**
 * 局部时停的计划刻准备接口，由 LevelTicks 的 Mixin 实现。
 * 参考来源：Time Stop Clock / Suel_ki 2025 MIT；完整许可见 THIRD-PARTY-NOTICES.md。
 */
public interface TimeStopScheduledTicks {

    /** 在原版收集计划刻前绑定所属世界，并补偿本次实际 tick 的冻结延迟。 */
    void prepareFreeze(ServerLevel owner, long gameTime);
}
