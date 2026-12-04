package com.emberstar.endbounember.world;

import java.util.List;

import net.minecraft.core.SectionPos;
import com.emberstar.endbounember.entity.Anahita;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;

/**
 * 两端共用的局部时停规则，范围与豁免不依赖客户端可见的玩家。
 * 冻结判定及乘客链处理参考 Time Stop Clock 4.7.0，Copyright (c) 2025 Suel_ki。
 * 上游 MIT 许可证全文见 THIRD-PARTY-NOTICES.md。
 */
public final class TimeStopAreas {
    private TimeStopAreas() {
    }

    public static boolean contains(List<ChunkPos> centers, int radius, int blockX, int blockZ) {
        if (centers == null || centers.isEmpty()) return false;
        int x = SectionPos.blockToSectionCoord(blockX);
        int z = SectionPos.blockToSectionCoord(blockZ);
        for (ChunkPos center : centers) {
            if (Math.abs((long) center.x - x) <= radius && Math.abs((long) center.z - z) <= radius) {
                return true;
            }
        }
        return false;
    }

    public static boolean isExempt(Entity entity) {
        if (entity instanceof Anahita || entity instanceof Player || entity instanceof ItemEntity || entity instanceof ExperienceOrb) return true;
        // 检查整个乘客链，避免玩家坐在嵌套载具或非首位座位时被冻住。
        for (Entity passenger : entity.getIndirectPassengers()) {
            if (passenger instanceof Player) return true;
        }
        return false;
    }
}
