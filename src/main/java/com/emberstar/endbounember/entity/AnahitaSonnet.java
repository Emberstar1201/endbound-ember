package com.emberstar.endbounember.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** 十四行诗的挑战者索引：让伤害事件能快速找到正在交战的圣女。 */
public final class AnahitaSonnet {
    private static final Map<UUID, Anahita> ACTIVE = new HashMap<>();

    private AnahitaSonnet() {}

    public static void bind(Anahita boss, ServerPlayer player) {
        ACTIVE.put(player.getUUID(), boss);
    }

    public static void unbind(Anahita boss) {
        ACTIVE.values().removeIf(value -> value == boss);
    }

    /** 只返回仍在同一维度、存活且确实以该玩家为挑战者的圣女。 */
    @Nullable
    public static Anahita bossOf(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return null;
        Anahita boss = ACTIVE.get(player.getUUID());
        if (boss == null) return null;
        if (!boss.isAlive() || boss.level() != player.level() || !boss.isActiveChallenger(player)) {
            ACTIVE.remove(player.getUUID());
            return null;
        }
        return boss;
    }
}
