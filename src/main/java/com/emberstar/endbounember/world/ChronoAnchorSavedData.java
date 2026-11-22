package com.emberstar.endbounember.world;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 记录某个时间乱流维度是否已经放置过时之锚。
 * <p>
 * 数据存在各自维度目录下的 {@code data/} 里，因此每个玩家的乱流维度各自独立，
 * 保证「一个乱流维度里只存在一座时之锚」。
 */
public final class ChronoAnchorSavedData extends SavedData {
    private static final String NAME = "endbound_ember_chrono_anchor";

    private boolean placed;
    private boolean recoveryAttempted;
    private BlockPos origin;
    private BlockPos residentOffset;
    private UUID residentId;

    public BlockPos origin() {
        return origin;
    }

    public BlockPos residentPos() {
        return origin != null && residentOffset != null ? origin.offset(residentOffset) : null;
    }

    public UUID residentId() {
        return residentId;
    }

    boolean beginLocationRecovery() {
        if (recoveryAttempted) {
            return false;
        }
        recoveryAttempted = true;
        return true;
    }

    void recordLocation(BlockPos origin, BlockPos relativeFeet) {
        this.placed = true;
        this.origin = origin.immutable();
        this.residentOffset = relativeFeet.immutable();
        setDirty();
    }

    public void recordResident(UUID id) {
        if (residentId == null) {
            residentId = id;
            setDirty();
        }
    }

    public static ChronoAnchorSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ChronoAnchorSavedData::new, ChronoAnchorSavedData::load, null),
                NAME);
    }

    private static ChronoAnchorSavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        ChronoAnchorSavedData data = new ChronoAnchorSavedData();
        data.placed = tag.getBoolean("Placed");
        if (tag.contains("Origin", Tag.TAG_LONG)) {
            data.origin = BlockPos.of(tag.getLong("Origin"));
        }
        if (tag.contains("ResidentOffset", Tag.TAG_LONG)) {
            data.residentOffset = BlockPos.of(tag.getLong("ResidentOffset"));
        } else if (data.origin != null && tag.contains("ResidentPos", Tag.TAG_LONG)) {
            data.residentOffset = BlockPos.of(tag.getLong("ResidentPos")).subtract(data.origin);
            data.setDirty();
        }
        if (tag.hasUUID("ResidentId")) {
            data.residentId = tag.getUUID("ResidentId");
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("Placed", placed);
        if (origin != null) {
            tag.putLong("Origin", origin.asLong());
        }
        if (residentOffset != null) {
            tag.putLong("ResidentOffset", residentOffset.asLong());
        }
        if (residentId != null) {
            tag.putUUID("ResidentId", residentId);
        }
        return tag;
    }

    public boolean isPlaced() {
        return placed;
    }
}
