package com.emberstar.endbounember.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ZombieGirlCampSavedData extends SavedData {
    private static final String NAME = "endbound_ember_zombie_girl_camps";
    private final List<BlockPos> camps = new ArrayList<>();
    private final Set<Long> generatedChunks = new HashSet<>();
    private final Set<Long> completedOrigins = new HashSet<>();
    private final Set<Long> protectedCropFarmland = new HashSet<>();
    private final List<BoundingBox> treeFootprints = new ArrayList<>();

    public static ZombieGirlCampSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(
                        ZombieGirlCampSavedData::new,
                        ZombieGirlCampSavedData::load,
                        null),
                NAME);
    }

    private static ZombieGirlCampSavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        ZombieGirlCampSavedData data = new ZombieGirlCampSavedData();
        ListTag positions = tag.getList("Positions", Tag.TAG_COMPOUND);
        for (int i = 0; i < positions.size(); i++) {
            CompoundTag entry = positions.getCompound(i);
            BlockPos pos = new BlockPos(entry.getInt("X"), entry.getInt("Y"), entry.getInt("Z"));
            data.camps.add(pos);
            data.generatedChunks.add(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
        }
        for (long key : tag.getLongArray("GeneratedChunks")) {
            data.generatedChunks.add(key);
        }
        for (long key : tag.getLongArray("CompletedOrigins")) {
            data.completedOrigins.add(key);
        }
        for (long key : tag.getLongArray("ProtectedCropFarmland")) {
            data.protectedCropFarmland.add(key);
        }
        int[] footprints = tag.getIntArray("TreeFootprints");
        for (int i = 0; i + 5 < footprints.length; i += 6) {
            data.treeFootprints.add(new BoundingBox(footprints[i], footprints[i + 1], footprints[i + 2],
                    footprints[i + 3], footprints[i + 4], footprints[i + 5]));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag positions = new ListTag();
        for (BlockPos pos : camps) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("X", pos.getX());
            entry.putInt("Y", pos.getY());
            entry.putInt("Z", pos.getZ());
            positions.add(entry);
        }
        tag.put("Positions", positions);
        tag.putLongArray("GeneratedChunks", generatedChunks.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray("CompletedOrigins", completedOrigins.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray("ProtectedCropFarmland", protectedCropFarmland.stream().mapToLong(Long::longValue).toArray());
        int[] footprints = new int[treeFootprints.size() * 6];
        int i = 0;
        for (BoundingBox box : treeFootprints) {
            footprints[i++] = box.minX();
            footprints[i++] = box.minY();
            footprints[i++] = box.minZ();
            footprints[i++] = box.maxX();
            footprints[i++] = box.maxY();
            footprints[i++] = box.maxZ();
        }
        tag.putIntArray("TreeFootprints", footprints);
        return tag;
    }

    void protectTreeFootprint(BoundingBox box) {
        for (BoundingBox existing : treeFootprints) {
            if (existing.minX() == box.minX() && existing.minY() == box.minY() && existing.minZ() == box.minZ()
                    && existing.maxX() == box.maxX() && existing.maxY() == box.maxY()
                    && existing.maxZ() == box.maxZ()) return;
        }
        treeFootprints.add(box);
        setDirty();
    }

    boolean blocksTreeGrowth(BlockPos origin, int horizontalBuffer, int verticalBuffer) {
        for (BoundingBox box : treeFootprints) {
            if (origin.getY() >= box.minY() - verticalBuffer && origin.getY() <= box.maxY() + verticalBuffer
                    && box.intersects(origin.getX() - horizontalBuffer, origin.getZ() - horizontalBuffer,
                    origin.getX() + horizontalBuffer, origin.getZ() + horizontalBuffer)) {
                return true;
            }
        }
        return false;
    }

    List<BlockPos> camps() {
        return List.copyOf(camps);
    }

    public boolean hasGenerated(ChunkPos chunk) {
        return generatedChunks.contains(ChunkPos.asLong(chunk.x, chunk.z));
    }

    /** 记录一座营地；{@code pos} 是营地中心（室内地面高度），不是结构最小角。 */
    public void addCamp(BlockPos pos, ChunkPos chunk) {
        long key = ChunkPos.asLong(chunk.x, chunk.z);
        if (generatedChunks.add(key)) {
            camps.add(pos.immutable());
            setDirty();
        }
    }

    boolean hasFinishedCamp(BlockPos origin, BlockPos center) {
        // 旧存档没有原点，使用精确中心兼容，不能用整个区块作去重键。
        return completedOrigins.contains(origin.asLong()) || camps.contains(center);
    }

    void completeNaturalCamp(BlockPos origin, BlockPos center, ChunkPos chunk) {
        completedOrigins.add(origin.asLong());
        if (!camps.contains(center)) camps.add(center.immutable());
        generatedChunks.add(chunk.toLong());
        setDirty();
    }

    public void addProtectedCropFarmland(BlockPos pos) {
        if (protectedCropFarmland.add(pos.asLong())) {
            setDirty();
        }
    }

    public boolean isProtectedCropFarmland(BlockPos pos) {
        return protectedCropFarmland.contains(pos.asLong());
    }

    public BlockPos findNearest(BlockPos from) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos camp : camps) {
            double distance = camp.distSqr(from);
            if (distance < best) {
                best = distance;
                nearest = camp;
            }
        }
        return nearest;
    }

    /** 指定水平范围内是否存在已生成的营地（只比较 X/Z，忽略高度）。 */
    public boolean isNearCamp(BlockPos pos, int horizontalRadius) {
        long radiusSqr = (long) horizontalRadius * horizontalRadius;
        for (BlockPos camp : camps) {
            long dx = camp.getX() - pos.getX();
            long dz = camp.getZ() - pos.getZ();
            if (dx * dx + dz * dz <= radiusSqr) {
                return true;
            }
        }
        return false;
    }
}
