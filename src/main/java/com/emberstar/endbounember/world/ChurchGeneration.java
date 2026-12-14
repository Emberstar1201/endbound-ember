package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.ModEntities;
import com.emberstar.endbounember.entity.ZombieGirl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.world.level.saveddata.SavedData;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class ChurchGeneration {
    private static final ResourceLocation CHURCH = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "church");
    private static final Vec3i SIZE = new Vec3i(52, 45, 52);
    /** 石英地板所在的模板局部 Y。模板原点向下 2 格是新地表：y=0 为泥土，y=1 为草方块边缘 + 石英地板主体。 */
    private static final int FLOOR_LOCAL_Y = 1;
    private static final BlockPos ENTRANCE = new BlockPos(25, FLOOR_LOCAL_Y + 1, 44);
    private static final BlockPos SAINT_FEET = new BlockPos(25, FLOOR_LOCAL_Y + 1, 17);
    private static final int MIN_DISTANCE = 1600;
    private static final int MAX_ATTEMPTS = 96;
    private static final int MAX_GRADE = 3;
    private static final int CHUNKS_PER_TICK = 4;
    private static final int LOAD_TIMEOUT = 600;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final TicketType<ChunkPos> TICKET = TicketType.create(
            "endbound_ember_church", Comparator.comparingLong(ChunkPos::toLong));
    private static Job active;

    private ChurchGeneration() {}

    public record Locator(ResourceKey<Level> dimension, BlockPos entrance) {}

    /** 教堂确认放置后即可定位，不必等待圣女就绪。 */
    public static Optional<Locator> getLocator(MinecraftServer server) {
        ServerLevel level = server.overworld();
        ChurchData data = level.getDataStorage().get(ChurchData.FACTORY, ChurchData.NAME);
        if (data == null || data.origin == null) return Optional.empty();
        return switch (data.phase) {
            case SPAWNING, SAINT_FAILED, DONE -> Optional.of(new Locator(level.dimension(), data.origin.offset(ENTRANCE)));
            default -> Optional.empty();
        };
    }

    /** 旧档仅按圣女 UUID 与所在维度匹配，绝不能借用其他教堂的生成点。 */
    public static boolean restoreSaintHome(Anahita saint) {
        if (!(saint.level() instanceof ServerLevel level) || level != level.getServer().overworld()) return false;
        ChurchData data = level.getDataStorage().get(ChurchData.FACTORY, ChurchData.NAME);
        if (data == null || data.origin == null || !saint.getUUID().equals(data.saintId)
                || (data.phase != Phase.SPAWNING && data.phase != Phase.SAINT_FAILED && data.phase != Phase.DONE)) {
            return false;
        }
        BlockPos feet = data.origin.offset(SAINT_FEET);
        saint.setChallengeHome(new net.minecraft.world.phys.Vec3(feet.getX() + 0.5D, feet.getY(),
                feet.getZ() + 0.5D), Direction.SOUTH.toYRot(), 0.0F);
        return true;
    }

    public static boolean isGenerationFailed(MinecraftServer server) {
        ChurchData data = server.overworld().getDataStorage().get(ChurchData.FACTORY, ChurchData.NAME);
        return data != null && (data.phase == Phase.UNSUPPORTED
                || (data.phase == Phase.FAILED && (active == null || active.data != data)));
    }

    @SubscribeEvent
    public static void onMobSpawnPosition(MobSpawnEvent.PositionCheck event) {
        MobSpawnType type = event.getSpawnType();
        if (type != MobSpawnType.NATURAL && type != MobSpawnType.CHUNK_GENERATION) return;
        Mob mob = event.getEntity();
        if (mob instanceof ZombieGirl || mob instanceof Anahita) return;
        if (!(mob instanceof Enemy) && mob.getType().getCategory() != MobCategory.MONSTER) return;

        ServerLevel level = event.getLevel().getLevel();
        ServerLevel churchLevel = level.getServer().overworld();
        if (!level.dimension().equals(churchLevel.dimension())) return;
        ChurchData data = churchLevel.getDataStorage().get(ChurchData.FACTORY, ChurchData.NAME);
        if (data == null || data.origin == null) return;
        if (data.phase != Phase.SPAWNING && data.phase != Phase.SAINT_FAILED && data.phase != Phase.DONE) return;

        BlockPos pos = mob.blockPosition();
        if (pos.getX() >= data.origin.getX() - 32 && pos.getX() < data.origin.getX() + SIZE.getX() + 32
                && pos.getZ() >= data.origin.getZ() - 32 && pos.getZ() < data.origin.getZ() + SIZE.getZ() + 32) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        ServerLevel level = event.getServer().overworld();
        ChurchData data = level.getDataStorage().computeIfAbsent(ChurchData.FACTORY, ChurchData.NAME);
        try {
            if (data.phase == Phase.UNSUPPORTED) {
                EndboundEmber.LOGGER.error("[教堂生成] 存档记录版本或状态不兼容；为防止重复生成，已停止。");
                return;
            }
            if (data.initialSpawn == null) {
                if (!Files.notExists(ChurchData.path(level))) {
                    EndboundEmber.LOGGER.error("[教堂生成] 存档记录无法读取；为防止生成第二座，已停止。");
                    return;
                }
                data.initialSpawn = level.getSharedSpawnPos().immutable();
                data.saintId = UUID.randomUUID();
                data.checkpoint(level);
            }
            if (data.phase == Phase.FAILED && data.origin == null) {
                data.phase = Phase.SEARCHING;
                data.candidate = null;
                data.attempts = 0;
                data.failure = "";
                data.checkpoint(level);
                EndboundEmber.LOGGER.info("[教堂生成] 上次选址失败且尚未放置建筑，重新寻找安全地点。");
            }
            if (data.phase != Phase.DONE) active = new Job(data);
        } catch (IOException e) {
            EndboundEmber.LOGGER.error("[教堂生成] 无法保存初始基准或恢复状态；已停止。", e);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (active == null) return;
        ServerLevel level = event.getServer().overworld();
        try {
            if (active.tick(level)) return;
        } catch (IOException | RuntimeException e) {
            EndboundEmber.LOGGER.error("[教堂生成] 工作中断，锁定原点 {}；本次启动不会重试。", active.data.origin, e);
            try {
                active.data.fail(level, "生成工作异常中断，详见服务端日志");
            } catch (IOException saveError) {
                EndboundEmber.LOGGER.error("[教堂生成] 无法保存失败状态。", saveError);
            }
        }
        active.release(level);
        active = null;
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        if (active != null) active.release(event.getServer().overworld());
        active = null;
    }

    private static final class Job {
        private final ChurchData data;
        private StructureTemplate template;
        private List<ChunkPos> chunks = List.of();
        private final List<ChunkPos> referenceChunks = new ArrayList<>();
        private int requested;
        private int waiting;
        private String lastRejection = "所有候选均超出边界或安全距离";

        private Job(ChurchData data) {
            this.data = data;
        }

        /** 只在 ServerTick.Post 推进；票据交给正常的区块调度，等待期间不用 getChunk 加载区块。 */
        private boolean tick(ServerLevel level) throws IOException {
            if (data.phase == Phase.SEARCHING && template == null) {
                template = level.getStructureManager().get(CHURCH).orElse(null);
                if (!validTemplate(template) || level.isDebug()) {
                    return data.fail(level, "模板缺失、尺寸/过道不符，或该世界不允许放置结构");
                }
            }
            if (data.phase == Phase.SEARCHING && data.candidate == null) {
                if (data.attempts >= MAX_ATTEMPTS) {
                    return data.fail(level, "尝试 " + MAX_ATTEMPTS + " 次仍无安全地点；最后一次拒绝：" + lastRejection);
                }
                data.attempts++;
                int radius = 1648 + level.random.nextInt(4096 - 1648 + 1);
                double angle = level.random.nextDouble() * Math.TAU;
                BlockPos candidate = new BlockPos(data.initialSpawn.getX() + (int) Math.round(Math.cos(angle) * radius) - 25,
                        0, data.initialSpawn.getZ() + (int) Math.round(Math.sin(angle) * radius) - 24);
                if (!validHorizontalBounds(level, data.initialSpawn, candidate)) {
                    lastRejection = "候选超出世界边界或不足 1600 格安全距离";
                    data.checkpoint(level);
                    return true;
                }
                data.candidate = candidate;
                data.checkpoint(level);
                return true;
            }

            BlockPos site = data.origin != null ? data.origin : data.candidate;
            if (!validHorizontalBounds(level, data.initialSpawn, site)) {
                if (data.origin != null) return data.fail(level, "已锁定原点不再满足边界或距离条件");
                return reject(level, "候选不满足当前世界边界或安全距离");
            }
            if (chunks.isEmpty()) {
                List<ChunkPos> footprint = new ArrayList<>();
                // 加载足迹外一格、南侧入口外三格，覆盖模板邻块访问与入口检查。
                for (int x = (site.getX() - 1) >> 4; x <= (site.getX() + SIZE.getX()) >> 4; x++) {
                    for (int z = (site.getZ() - 1) >> 4; z <= (site.getZ() + SIZE.getZ() + 2) >> 4; z++) {
                        footprint.add(new ChunkPos(x, z));
                    }
                }
                chunks = footprint;
            }
            if (requested < chunks.size()) {
                for (int i = 0; i < CHUNKS_PER_TICK && requested < chunks.size(); i++) {
                    ChunkPos pos = chunks.get(requested++);
                    level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos);
                }
                return true;
            }
            if (!chunksReady(level)) {
                if (++waiting < LOAD_TIMEOUT) return true;
                if (data.origin != null) return data.fail(level, "已锁定位置的区块或实体加载超时");
                return reject(level, "候选区块或实体加载超时");
            }
            // 锁定过原点的存档只复核现有建筑，绝不进入选址或放置流程。
            if (data.origin != null) {
                if (!hasChurchFloor(level, data.origin)) {
                    data.phase = Phase.FAILED;
                    return data.fail(level, "已锁定的教堂地板不完整，不会重新选址或覆盖建筑");
                }
                data.phase = Phase.SPAWNING;
                return spawnSaint(level);
            }

            for (ChunkPos pos : chunks) {
                if (level.getChunkSource().getChunkNow(pos.x, pos.z).getInhabitedTime() > 0) {
                    return reject(level, "已被玩家活动过的区块");
                }
            }
            BlockPos origin = findOrigin(level, site);
            if (origin == null) return reject(level, "地表、地基或南侧入口不安全");
            switch (checkStructureOverlap(level, origin)) {
                case BLOCKED -> { return reject(level, "教堂实际范围与其他结构重叠"); }
                case WAITING -> {
                    if (++waiting >= LOAD_TIMEOUT) return reject(level, "结构起点区块加载超时");
                    return true;
                }
                case CLEAR -> { }
            }
            if (!level.getEntities((Entity) null, new AABB(origin.getX() - 1, origin.getY() - MAX_GRADE,
                    origin.getZ() - 1, origin.getX() + SIZE.getX() + 1,
                    origin.getY() + SIZE.getY(), origin.getZ() + SIZE.getZ() + 3),
                    entity -> entity instanceof Player || !(entity instanceof Mob mob)
                            || mob.isPersistenceRequired() || mob.requiresCustomPersistence()).isEmpty()) {
                return reject(level, "足迹内有玩家或需要保留的实体");
            }
            // 先原子写入唯一选址，之后即使区块只保存了一部分，也不能回到 SEARCHING。
            data.origin = origin;
            data.candidate = null;
            data.phase = Phase.PLACING;
            data.checkpoint(level);
            // 强清：整块 footprint 挖空 AIR，并移除非 persistent 实体；所有已有结构（墓园、营地、要塞等）
            // 已在上面的 checkStructureOverlap 被 BLOCKED，强清碰不到。
            clearFootprint(level, origin);
            if (!template.placeInWorld(level, origin, origin, placementSettings(), level.random, FLAGS)
                    || !hasChurchFloor(level, origin)) {
                return data.fail(level, "模板放置失败或地板未完整写入");
            }
            data.phase = Phase.SPAWNING;
            data.checkpoint(level);
            return spawnSaint(level);
        }

        private boolean chunksReady(ServerLevel level) {
            for (ChunkPos pos : chunks) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                if (chunk == null || !chunk.getFullStatus().isOrAfter(FullChunkStatus.FULL)
                        || !level.areEntitiesLoaded(pos.toLong())) return false;
            }
            return true;
        }

        private enum ObstructionResult { CLEAR, BLOCKED, WAITING }

        private ObstructionResult checkStructureOverlap(ServerLevel level, BlockPos origin) {
            BoundingBox box = new BoundingBox(origin.getX() - 1, origin.getY() - MAX_GRADE,
                    origin.getZ() - 1, origin.getX() + SIZE.getX(),
                    origin.getY() + SIZE.getY() - 1, origin.getZ() + SIZE.getZ() + 2);
            boolean waitingForStart = false;
            int added = 0;
            for (ChunkPos pos : chunks) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                for (var start : chunk.getAllStarts().values()) {
                    if (start.isValid() && start.getBoundingBox().intersects(box)) return ObstructionResult.BLOCKED;
                }
                for (var entry : chunk.getAllReferences().entrySet()) {
                    for (long startPos : entry.getValue()) {
                        ChunkPos startChunkPos = new ChunkPos(startPos);
                        LevelChunk startChunk = level.getChunkSource().getChunkNow(startChunkPos.x, startChunkPos.z);
                        if (startChunk == null || !startChunk.getFullStatus().isOrAfter(FullChunkStatus.FULL)) {
                            waitingForStart = true;
                            if (added < CHUNKS_PER_TICK && !referenceChunks.contains(startChunkPos)) {
                                level.getChunkSource().addRegionTicket(TICKET, startChunkPos, 0, startChunkPos);
                                referenceChunks.add(startChunkPos);
                                added++;
                            }
                            continue;
                        }
                        var start = startChunk.getStartForStructure(entry.getKey());
                        if (start != null && start.isValid() && start.getBoundingBox().intersects(box)) {
                            return ObstructionResult.BLOCKED;
                        }
                    }
                }
            }
            return waitingForStart ? ObstructionResult.WAITING : ObstructionResult.CLEAR;
        }

        private boolean spawnSaint(ServerLevel level) throws IOException {
            BlockPos origin = data.origin;
            if (level.getEntity(data.saintId) instanceof Mob existing && existing.getType() == ModEntities.ANAHITA.get()) {
                return finish(level);
            }
            if (level.getEntity(data.saintId) != null) {
                return data.fail(level, "圣女 UUID 冲突");
            }
            Mob saint = ModEntities.ANAHITA.get().create(level);
            if (saint == null) return data.fail(level, "无法创建圣女实体");
            BlockPos feet = origin.offset(SAINT_FEET);
            float south = Direction.SOUTH.toYRot();
            saint.setUUID(data.saintId);
            saint.moveTo(feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D, south, 0);
            saint.setYHeadRot(south);
            saint.setYBodyRot(south);
            if (!clear(level, feet) || !clear(level, feet.above()) || !level.noCollision(saint, saint.getBoundingBox())) {
                return data.fail(level, "圣女固定过道脚点没有安全净空");
            }
            saint.finalizeSpawn(level, level.getCurrentDifficultyAt(feet), MobSpawnType.STRUCTURE, null);
            // 定位与初始化完成后再记录，不能在实体构造时保存尚未设置的坐标。
            if (saint instanceof Anahita anahita) {
                anahita.setChallengeHome(saint.position(), saint.getYRot(), saint.getXRot());
            }
            saint.setPersistenceRequired();
            if (!level.addFreshEntity(saint)) return data.fail(level, "圣女实体未能加入世界");
            return finish(level);
        }

        private boolean finish(ServerLevel level) throws IOException {
            data.failure = "";
            data.phase = Phase.DONE;
            data.checkpoint(level);
            EndboundEmber.LOGGER.info("[教堂生成] 教堂原点 {}，南入口 {}，圣女 UUID {}。", data.origin,
                    data.origin.offset(ENTRANCE), data.saintId);
            return false;
        }

        private boolean reject(ServerLevel level, String reason) {
            EndboundEmber.LOGGER.debug("[教堂生成] 放弃候选 {}：{}（{}/{}）。",
                    data.candidate, reason, data.attempts, MAX_ATTEMPTS);
            lastRejection = reason;
            data.candidate = null;
            release(level);
            return true;
        }

        private void release(ServerLevel level) {
            for (int i = 0; i < requested; i++) {
                ChunkPos pos = chunks.get(i);
                level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos);
            }
            for (ChunkPos pos : referenceChunks) {
                level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos);
            }
            referenceChunks.clear();
            chunks = List.of();
            requested = 0;
            waiting = 0;
        }
    }

    private static boolean validHorizontalBounds(ServerLevel level, BlockPos spawn, BlockPos origin) {
        int x = origin.getX(), z = origin.getZ();
        // 最近点是 spawn 投影到足迹矩形上的点，可能落在边上而不是角上。
        long dx = Math.max(0, Math.max((long) x - spawn.getX(), (long) spawn.getX() - (x + SIZE.getX())));
        long dz = Math.max(0, Math.max((long) z - spawn.getZ(), (long) spawn.getZ() - (z + SIZE.getZ())));
        return dx * dx + dz * dz >= (long) MIN_DISTANCE * MIN_DISTANCE
                && level.getWorldBorder().isWithinBounds(new AABB(x - 1, 0, z - 1,
                x + SIZE.getX() + 1, 1, z + SIZE.getZ() + 3));
    }

    private static StructurePlaceSettings placementSettings() {
        return new StructurePlaceSettings().setIgnoreEntities(true).setKnownShape(true)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
    }

    private static boolean validTemplate(StructureTemplate template) {
        if (template == null || !SIZE.equals(template.getSize())) return false;
        StructurePlaceSettings settings = placementSettings();
        // 新模板底部自带地表：y=0 泥土，y=1 草方块边缘 + 石英地板主体。
        // 只要求地板层有足够多的石英方块覆盖主体区域（主体区 ≈ SIZE.X*SIZE.Z - 边缘过渡圈）。
        long floor = template.filterBlocks(BlockPos.ZERO, settings, Blocks.QUARTZ_BLOCK).stream()
                .filter(info -> info.pos().getY() == FLOOR_LOCAL_Y).count();
        long required = (long) SIZE.getX() * SIZE.getZ() / 2;
        if (floor < required) return false;
        var air = template.filterBlocks(BlockPos.ZERO, settings, Blocks.AIR).stream()
                .map(StructureTemplate.StructureBlockInfo::pos).collect(java.util.stream.Collectors.toSet());
        if (!air.contains(SAINT_FEET) || !air.contains(SAINT_FEET.above())) return false;
        for (int z = ENTRANCE.getZ(); z < SIZE.getZ(); z++) {
            BlockPos pos = new BlockPos(ENTRANCE.getX(), ENTRANCE.getY(), z);
            if (!air.contains(pos) || !air.contains(pos.above())) return false;
        }
        return true;
    }

    private static BlockPos findOrigin(ServerLevel level, BlockPos site) {
        // 强清后教堂会从空气里长出来，所以这里只需要算 origin 的 Y：
        // 取 footprint 地表高度的平均值，下移 FLOOR_LOCAL_Y，让模板局部 y=FLOOR_LOCAL_Y 对齐真实地面。
        long sum = 0;
        int count = 0;
        for (int x = 0; x < SIZE.getX(); x++) {
            for (int z = 0; z < SIZE.getZ(); z++) {
                sum += groundHeight(level, site.getX() + x, site.getZ() + z);
                count++;
            }
        }
        int base = (int) (sum / count) - FLOOR_LOCAL_Y;
        if (base < level.getMinBuildHeight() || base + SIZE.getY() > level.getMaxBuildHeight()) return null;
        // 入口外 3 格保留自然地面（强清只覆盖 footprint 内），这里保证它们仍是可通行的自然方块。
        for (int x = ENTRANCE.getX() - 1; x <= ENTRANCE.getX() + 1; x++) {
            for (int z = SIZE.getZ(); z < SIZE.getZ() + 3; z++) {
                int y = groundHeight(level, site.getX() + x, site.getZ() + z);
                BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
                mp.set(site.getX() + x, y, site.getZ() + z);
                if (!naturalGround(level, mp)
                        || !clear(level, mp.setY(y + 1))
                        || !clear(level, mp.setY(y + 2))) return null;
            }
        }
        return site.atY(base);
    }

    private static int groundHeight(ServerLevel level, int x, int z) {
        int y = height(level, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (y > level.getMinBuildHeight() && clearablePlant(level.getBlockState(pos.set(x, y, z)))) y--;
        return y;
    }

    private static int height(ServerLevel level, Heightmap.Types type, int x, int z) {
        return level.getChunkSource().getChunkNow(x >> 4, z >> 4).getHeight(type, x & 15, z & 15);
    }

    private static boolean naturalGround(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return (state.is(BlockTags.DIRT) || state.is(Blocks.MOSS_BLOCK) || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.STONE) || state.is(Blocks.ANDESITE) || state.is(Blocks.DIORITE)
                || state.is(Blocks.GRANITE) || state.is(Blocks.GRAVEL) || state.is(Blocks.SAND)
                || state.is(Blocks.RED_SAND) || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE))
                && state.getFluidState().isEmpty() && state.isFaceSturdy(level, pos, Direction.UP);
    }

    private static boolean clearablePlant(BlockState state) {
        return state.getFluidState().isEmpty() && (state.isAir() || state.is(Blocks.SHORT_GRASS)
                || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.DEAD_BUSH) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.LOGS)
                || state.is(BlockTags.LEAVES) || state.is(Blocks.VINE) || state.is(Blocks.SNOW));
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    /**
     * 强清教堂 footprint：把整个模板覆盖区域挖成空气。所有已有结构（墓园、营地、要塞、神庙等）
     * 已在 {@link #checkStructureOverlap} 被 BLOCKED，所以强清不会误伤任何原版/模组结构。
     * 同时移除非 persistent 的普通怪物，避免它们被模板压成窒息伤害源。
     */
    private static void clearFootprint(ServerLevel level, BlockPos origin) {
        int minX = origin.getX();
        int maxX = origin.getX() + SIZE.getX() - 1;
        int minZ = origin.getZ();
        int maxZ = origin.getZ() + SIZE.getZ() - 1;
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - MAX_GRADE);
        // 多清几格上方，避免悬挂方块（沙子、树叶、脚手架）挡住模板顶部。
        int maxY = origin.getY() + SIZE.getY() + 3;
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    level.setBlock(new BlockPos(x, y, z), air, FLAGS);
                }
            }
        }
        AABB box = new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
        for (Entity e : level.getEntities((Entity) null, box, e -> e instanceof Mob mob
                && !mob.isPersistenceRequired() && !mob.requiresCustomPersistence())) {
            e.discard();
        }
    }

    private static boolean hasChurchFloor(ServerLevel level, BlockPos origin) {
        // 模板局部 y=FLOOR_LOCAL_Y 是地板层：边缘有草方块过渡带（x=0 / x=51 / z=0 / z=50 / z=51），
        BlockPos floorOrigin = origin.offset(0, FLOOR_LOCAL_Y, 0);
        int innerX = SIZE.getX() - 2;
        int innerZ = SIZE.getZ() - 3;
        for (BlockPos pos : BlockPos.betweenClosed(floorOrigin.offset(1, 0, 1),
                floorOrigin.offset(innerX, 0, innerZ))) {
            if (!level.getBlockState(pos).is(Blocks.QUARTZ_BLOCK)) return false;
        }
        return true;
    }

    private enum Phase { SEARCHING, PLACING, SPAWNING, SAINT_FAILED, DONE, FAILED, UNSUPPORTED }

    private static final class ChurchData extends SavedData {
        private static final String NAME = "endbound_ember_church";
        private static final int VERSION = 1;
        private static final Factory<ChurchData> FACTORY = new Factory<>(ChurchData::new, ChurchData::load, null);
        private BlockPos initialSpawn;
        private BlockPos candidate;
        private BlockPos origin;
        private UUID saintId;
        private int attempts;
        private Phase phase = Phase.SEARCHING;
        private String failure = "";

        private static Path path(ServerLevel level) {
            return level.getServer().getWorldPath(LevelResource.ROOT).resolve("data").resolve(NAME + ".dat");
        }

        private static ChurchData load(CompoundTag tag, HolderLookup.Provider registries) {
            ChurchData data = new ChurchData();
            if (tag.contains("InitialSpawn", Tag.TAG_LONG)) data.initialSpawn = BlockPos.of(tag.getLong("InitialSpawn"));
            data.phase = Phase.UNSUPPORTED;
            if (tag.getInt("Version") != VERSION || data.initialSpawn == null || !tag.hasUUID("Saint")) return data;
            data.saintId = tag.getUUID("Saint");
            data.attempts = tag.getInt("Attempts");
            if (tag.contains("Candidate", Tag.TAG_LONG)) data.candidate = BlockPos.of(tag.getLong("Candidate"));
            if (tag.contains("Origin", Tag.TAG_LONG)) data.origin = BlockPos.of(tag.getLong("Origin"));
            data.failure = tag.getString("Failure");
            try {
                Phase saved = Phase.valueOf(tag.getString("Phase"));
                if ((saved == Phase.SEARCHING && data.origin != null)
                        || (saved != Phase.SEARCHING && saved != Phase.FAILED && data.origin == null)
                        || data.attempts < 0 || data.attempts > MAX_ATTEMPTS) return data;
                data.phase = saved;
            } catch (IllegalArgumentException ignored) {
                // 未知版本/阶段保持 UNSUPPORTED，不能回退到重新选址。
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("Version", VERSION);
            tag.putLong("InitialSpawn", initialSpawn.asLong());
            if (candidate != null) tag.putLong("Candidate", candidate.asLong());
            if (origin != null) tag.putLong("Origin", origin.asLong());
            tag.putUUID("Saint", saintId);
            tag.putInt("Attempts", attempts);
            tag.putString("Phase", phase.name());
            if (!failure.isEmpty()) tag.putString("Failure", failure);
            return tag;
        }

        private void checkpoint(ServerLevel level) throws IOException {
            // 同一个 SavedData 文件；不用异步 autosave 写它，确保选址锁在任何世界改动之前落盘。
            Path path = path(level);
            Files.createDirectories(path.getParent());
            CompoundTag root = NbtUtils.addCurrentDataVersion(new CompoundTag());
            root.put("data", save(new CompoundTag(), level.registryAccess()));
            IOUtilities.writeNbtCompressed(root, path);
        }

        private boolean fail(ServerLevel level, String reason) throws IOException {
            phase = switch (phase) {
                case SPAWNING, SAINT_FAILED, DONE -> Phase.SAINT_FAILED;
                default -> Phase.FAILED;
            };
            failure = reason;
            EndboundEmber.LOGGER.error("[教堂生成] {}；初始出生点 {}，锁定原点 {}。", reason, initialSpawn, origin);
            checkpoint(level);
            return false;
        }
    }
}
