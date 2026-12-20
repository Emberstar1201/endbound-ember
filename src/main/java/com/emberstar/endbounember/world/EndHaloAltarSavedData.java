package com.emberstar.endbounember.world;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 星尘光环末地遗迹的存档记录：每个存档只做一次 10% 生成判定，
 * 抽中后等待末地原点区块加载并生成一次，避免重复刷新。
 */
final class EndHaloAltarSavedData extends SavedData {
    private static final String NAME = "endbound_ember_end_halo_altar";
    private static final float SPAWN_CHANCE = 0.1F;

    private boolean decided;
    private boolean shouldSpawn;
    private boolean spawned;

    static EndHaloAltarSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(
                        EndHaloAltarSavedData::new,
                        EndHaloAltarSavedData::load,
                        null),
                NAME);
    }

    private static EndHaloAltarSavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        EndHaloAltarSavedData data = new EndHaloAltarSavedData();
        data.decided = tag.getBoolean("Decided");
        data.shouldSpawn = tag.getBoolean("ShouldSpawn");
        data.spawned = tag.getBoolean("Spawned");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("Decided", decided);
        tag.putBoolean("ShouldSpawn", shouldSpawn);
        tag.putBoolean("Spawned", spawned);
        return tag;
    }

    /** 新存档首次进入服务器时判定一次 10% 概率，结果立即写入存档。 */
    void rollOnce(RandomSource random) {
        if (decided) return;
        decided = true;
        shouldSpawn = random.nextFloat() < SPAWN_CHANCE;
        setDirty();
    }

    boolean shouldSpawn() {
        return shouldSpawn;
    }

    boolean hasSpawned() {
        return spawned;
    }

    void markSpawned() {
        spawned = true;
        setDirty();
    }
}
