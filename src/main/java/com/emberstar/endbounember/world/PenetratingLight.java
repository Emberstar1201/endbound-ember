package com.emberstar.endbounember.world;

import com.emberstar.endbounember.block.LightingBlocks;
import com.emberstar.endbounember.network.ExtendedLightPayload;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PenetratingLight {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final int CHUNK_RADIUS = (LightingBlocks.MAX_RANGE + 15) / 16;

    public interface Access {
        PenetratingLight endbound$extendedLight();
    }

    public static PenetratingLight from(LevelLightEngine engine) {
        return ((Access) engine.getLayerListener(LightLayer.BLOCK)).endbound$extendedLight();
    }

    private final LightChunkGetter chunks;
    private final ServerLevel server;
    // Separate from vanilla's 4-bit propagation and disk cache, including in empty sections.
    private final Map<Long, DataLayer> visible = new ConcurrentHashMap<>();
    private final LongOpenHashSet columns = new LongOpenHashSet();
    private final LongOpenHashSet changedColumns = new LongOpenHashSet();
    private final LongOpenHashSet changedBlocks = new LongOpenHashSet();
    private final Long2ObjectMap<Long2ObjectMap<Long2ObjectMap<DataLayer>>> sources = new Long2ObjectOpenHashMap<>();
    private volatile boolean work;

    public PenetratingLight(LightChunkGetter chunks) {
        this.chunks = chunks;
        this.server = chunks.getLevel() instanceof ServerLevel level ? level : null;
    }

    public int getLight(BlockPos pos) {
        DataLayer layer = visible.get(SectionPos.asLong(pos));
        return layer == null ? 0 : layer.get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
    }

    public DataLayer getLayer(long section) {
        return visible.get(section);
    }

    public void receiveLayer(long section, byte[] data) {
        if (data.length == 0) {
            visible.remove(section);
        } else {
            visible.put(section, new DataLayer(data));
        }
    }

    public void changeColumn(ChunkPos pos, boolean enabled) {
        if (server == null) {
            if (!enabled) {
                for (int y = chunks.getLevel().getMinSection(); y < chunks.getLevel().getMaxSection(); y++) {
                    visible.remove(SectionPos.asLong(pos.x, y, pos.z));
                }
            }
        } else if (enabled ? columns.add(pos.toLong()) : columns.remove(pos.toLong())) {
            changedColumns.add(pos.toLong());
            work = true;
        }
    }

    public void checkBlock(BlockPos pos) {
        if (server != null) {
            changedBlocks.add(pos.asLong());
            work = true;
        }
    }

    public boolean hasWork() {
        return work;
    }

    public void update() {
        if (!work) {
            return;
        }
        work = false;
        LongOpenHashSet dirtySources = new LongOpenHashSet();
        LongOpenHashSet dirtySections = new LongOpenHashSet();
        Long2ObjectMap<LightChunk> cache = new Long2ObjectOpenHashMap<>();
        for (long column : changedColumns) {
            Long2ObjectMap<Long2ObjectMap<DataLayer>> old = sources.remove(column);
            if (old != null) {
                old.values().forEach(layers -> dirtySections.addAll(layers.keySet()));
            }
            if (chunk(column, cache) instanceof ChunkAccess chunk) {
                chunk.findBlocks(LightingBlocks::isPenetrating, (pos, state) -> dirtySources.add(pos.asLong()));
            }
            int x = ChunkPos.getX(column);
            int z = ChunkPos.getZ(column);
            for (int dz = -CHUNK_RADIUS; dz <= CHUNK_RADIUS; dz++) {
                for (int dx = -CHUNK_RADIUS; dx <= CHUNK_RADIUS; dx++) {
                    Long2ObjectMap<Long2ObjectMap<DataLayer>> nearby = sources.get(ChunkPos.asLong(x + dx, z + dz));
                    if (nearby != null) {
                        dirtySources.addAll(nearby.keySet());
                    }
                }
            }
        }
        changedColumns.clear();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (long change : changedBlocks) {
            cursor.set(change);
            long column = ChunkPos.asLong(cursor);
            Long2ObjectMap<Long2ObjectMap<DataLayer>> local = sources.get(column);
            // 透光不受普通方块遮挡，只有光源自身的新增、移除或亮度变化需要重算。
            if (local != null && local.containsKey(change)) {
                dirtySources.add(change);
                continue;
            }
            LightChunk chunk = chunk(column, cache);
            if (chunk != null && LightingBlocks.isPenetrating(chunk.getBlockState(cursor))) {
                dirtySources.add(change);
            }
        }
        changedBlocks.clear();
        for (long source : dirtySources) {
            long column = ChunkPos.asLong(cursor.set(source));
            Long2ObjectMap<Long2ObjectMap<DataLayer>> local = sources.get(column);
            if (local != null) {
                Long2ObjectMap<DataLayer> old = local.remove(source);
                if (old != null) {
                    dirtySections.addAll(old.keySet());
                }
                if (local.isEmpty()) {
                    sources.remove(column);
                }
            }
            LightChunk chunk = chunk(column, cache);
            if (chunk == null) {
                continue;
            }
            BlockState state = chunk.getBlockState(cursor);
            int bonus = LightingBlocks.rangeBonus(state);
            int lit = state.getLightEmission(chunk, cursor);
            if (bonus != 0 && lit > 1) {
                int range = (lit - 1) * (100 + bonus) / 100;
                Long2ObjectMap<DataLayer> layers = spread(source, lit, range, cache);
                sources.computeIfAbsent(column, unused -> new Long2ObjectOpenHashMap<>()).put(source, layers);
                dirtySections.addAll(layers.keySet());
            }
        }
        for (long section : dirtySections) {
            publish(section);
        }
    }

    private LightChunk chunk(long column, Long2ObjectMap<LightChunk> cache) {
        if (!cache.containsKey(column)) {
            cache.put(column, columns.contains(column) ? chunks.getChunkForLighting(ChunkPos.getX(column), ChunkPos.getZ(column)) : null);
        }
        return cache.get(column);
    }

    private Long2ObjectMap<DataLayer> spread(long source, int lit, int range, Long2ObjectMap<LightChunk> cache) {
        Long2ObjectMap<DataLayer> result = new Long2ObjectOpenHashMap<>();
        Long2IntOpenHashMap best = new Long2IntOpenHashMap();
        best.defaultReturnValue(-1);
        // Bucket queue: each step consumes at least one unit, so a settled cell is visited once.
        LongArrayFIFOQueue[] queues = new LongArrayFIFOQueue[range + 1];
        for (int i = 0; i <= range; i++) {
            queues[i] = new LongArrayFIFOQueue();
        }
        best.put(source, range);
        queues[range].enqueue(source);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (int remaining = range; remaining >= 0; remaining--) {
            LongArrayFIFOQueue queue = queues[remaining];
            while (!queue.isEmpty()) {
                long packed = queue.dequeueLong();
                if (best.get(packed) != remaining) {
                    continue;
                }
                pos.set(packed);
                int level = 1 + remaining * (lit - 1) / range;
                result.computeIfAbsent(SectionPos.blockToSection(packed), unused -> new DataLayer())
                        .set(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, level);
                if (remaining == 0) {
                    continue;
                }
                LightChunk here = chunk(ChunkPos.asLong(pos), cache);
                if (here == null) {
                    continue;
                }
                // 藏灯透光：忽略方块遮挡，按曼哈顿距离向所有方向均匀衰减传播。
                for (Direction dir : DIRECTIONS) {
                    long target = BlockPos.offset(packed, dir);
                    if (best.get(target) >= remaining - 1) {
                        continue;
                    }
                    next.set(target);
                    if (here.isOutsideBuildHeight(next) || chunk(ChunkPos.asLong(next), cache) == null) {
                        continue;
                    }
                    best.put(target, remaining - 1);
                    queues[remaining - 1].enqueue(target);
                }
            }
        }
        return result;
    }

    private void publish(long section) {
        int x = SectionPos.x(section);
        int z = SectionPos.z(section);
        byte[] combined = null;
        for (int dz = -CHUNK_RADIUS; dz <= CHUNK_RADIUS; dz++) {
            for (int dx = -CHUNK_RADIUS; dx <= CHUNK_RADIUS; dx++) {
                Long2ObjectMap<Long2ObjectMap<DataLayer>> nearby = sources.get(ChunkPos.asLong(x + dx, z + dz));
                if (nearby == null) {
                    continue;
                }
                for (Long2ObjectMap<DataLayer> layers : nearby.values()) {
                    DataLayer layer = layers.get(section);
                    if (layer == null) {
                        continue;
                    }
                    byte[] data = layer.getData();
                    if (combined == null) {
                        combined = data.clone();
                    } else {
                        for (int i = 0; i < combined.length; i++) {
                            int a = combined[i], b = data[i];
                            combined[i] = (byte) (Math.max(a & 15, b & 15) | Math.max(a & 240, b & 240));
                        }
                    }
                }
            }
        }
        DataLayer old = visible.get(section);
        if (combined == null ? old == null : old != null && Arrays.equals(combined, old.getData())) {
            return;
        }
        byte[] update = combined == null ? new byte[0] : combined;
        receiveLayer(section, update);
        server.getServer().execute(() -> PacketDistributor.sendToPlayersTrackingChunk(server,
                new ChunkPos(x, z), new ExtendedLightPayload(section, update)));
    }
}
