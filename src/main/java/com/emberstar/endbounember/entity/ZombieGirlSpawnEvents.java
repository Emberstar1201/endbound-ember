package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.ZombieGirlCampSavedData;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 丧尸娘与溺尸娘的独立补刷器。
 *
 * <p>该逻辑只在玩家附近运行，且只在主世界刷新：下界与末地不会自然生成少女类生物。
 * 不参与原版刷怪上限；独立上限和每次生成数量用来避免绕过原版上限后造成实体堆积。</p>
 *
 * <p>性能约束：
 * 1) 清理远处野生少女只遍历实体管理器里已加载的实体，不按世界边界做大范围 AABB 扫描；
 * 2) 每次检查只轮询处理一名玩家，把多玩家服务器的补刷开销摊平；
 * 3) 候选位置只取已加载区块，避免高度查询触发同步区块加载/生成；
 * 4) 数量上限按 96 格清理半径统计野生个体，防止 32~96 格区间持续堆积。</p>
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class ZombieGirlSpawnEvents {
    private static final int PLAYER_RANGE = 32;
    /** 野生少女超过该距离（且附近没有其他玩家）时清理，与数量上限统计半径保持一致。 */
    private static final int DESPAWN_RANGE = 96;
    private static final int SPAWN_ATTEMPTS = 4;
    /**
     * 营地中心水平范围内不补刷：营地屋顶同样满足地表条件，会导致少女被刷到房顶上。
     * 营地结构为 34×34，中心到四角约 24.04 格，取 26 才能覆盖整个营地。
     */
    private static final int CAMP_EXCLUSION_RADIUS = 26;
    /** 轮询游标：每次检查只处理一名玩家，多人服务器下把补刷开销摊平到多次检查。 */
    private static int playerCursor;

    private ZombieGirlSpawnEvents() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        int interval = Math.max(1, Config.UNDEAD_GIRL_SPAWN_INTERVAL_TICKS.get());
        if (event.getServer().getTickCount() % interval != 0) {
            return;
        }

        for (ServerLevel level : event.getServer().getAllLevels()) {
            removeFarWildGirls(level);
        }

        if (!Config.UNDEAD_GIRL_NATURAL_SPAWN_ENABLED.get() || Config.UNDEAD_GIRL_MAX_NEARBY.get() <= 0) {
            return;
        }
        ServerLevel overworld = event.getServer().overworld();
        if (overworld == null) {
            return;
        }
        // 丧尸娘、溺尸娘与少女只在主世界自然刷新，下界与末地不生成。
        List<ServerPlayer> players = overworld.players();
        if (players.isEmpty()) {
            playerCursor = 0;
            return;
        }
        ServerPlayer player = players.get(Math.floorMod(playerCursor++, players.size()));
        trySpawnNearPlayer(overworld, player);
    }

    private static void removeFarWildGirls(ServerLevel level) {
        List<ZombieGirl> wildGirls = new ArrayList<>();
        // getAll() 只访问实体管理器里实际存在的已加载实体，开销与实体数量成正比，而非地图体积。
        for (Entity entity : level.getEntities().getAll()) {
            // 营地居民虽未驯服，但不是临时野外补刷个体，玩家离开后也应保留。
            if (entity instanceof ZombieGirl girl && !girl.isTamed() && !girl.isCampGuard()) {
                wildGirls.add(girl);
            }
        }
        double despawnRangeSqr = (double) DESPAWN_RANGE * DESPAWN_RANGE;
        for (ZombieGirl girl : wildGirls) {
            if (!girl.isAlive()) {
                continue;
            }
            if (level.getPlayers(player -> player.distanceToSqr(girl) <= despawnRangeSqr).isEmpty()) {
                girl.discard();
            }
        }
    }

    private static void trySpawnNearPlayer(ServerLevel level, ServerPlayer player) {
        if (player.isSpectator()) {
            return;
        }
        int maxNearby = Config.UNDEAD_GIRL_MAX_NEARBY.get();
        if (maxNearby <= 0) {
            return;
        }

        // 单次查询同时统计两种野生少女，统计半径与清理半径一致，避免 32~96 格区间不断堆积。
        WildGirlCounts counts = countWildGirls(level, player);
        if (counts.total() >= maxNearby) {
            return;
        }

        // 和平模式稍微提高检查成功率，但仍受每次最多一只限制。
        int chance = level.getDifficulty() == Difficulty.PEACEFUL ? 4 : 10;
        if (level.random.nextInt(chance) != 0) {
            return;
        }

        int perTypeCap = Math.max(1, maxNearby / 2);
        for (int attempt = 0; attempt < SPAWN_ATTEMPTS; attempt++) {
            int x = Mth.floor(player.getX()) + level.random.nextIntBetweenInclusive(-PLAYER_RANGE, PLAYER_RANGE);
            int z = Mth.floor(player.getZ()) + level.random.nextIntBetweenInclusive(-PLAYER_RANGE, PLAYER_RANGE);
            // 只考虑已加载区块：未加载时 getHeight 会同步加载/生成区块，是移动时卡顿的主要来源。
            if (!isChunkLoaded(level, x, z)) {
                continue;
            }
            BlockPos surface = findSurface(level, x, z);
            if (surface == null || !isNearPlayer(surface, player)
                    || !level.getWorldBorder().isWithinBounds(surface)) {
                continue;
            }
            // 营地范围内由营地自身生成少女，补刷会落到营地屋顶上
            if (ZombieGirlCampSavedData.get(level).isNearCamp(surface, CAMP_EXCLUSION_RADIUS)) {
                continue;
            }

            boolean drowned = level.random.nextBoolean();
            if (drowned && counts.drowned() >= perTypeCap) {
                drowned = false;
            } else if (!drowned && counts.zombie() >= perTypeCap) {
                drowned = true;
            }
            // 两类都已达到单类上限（仅可能在总上限为奇数时出现）就放弃本次尝试
            if (drowned ? counts.drowned() >= perTypeCap : counts.zombie() >= perTypeCap) {
                continue;
            }
            if (drowned && !isWaterSpawn(level, surface)) {
                continue;
            }
            if (!drowned && level.getMaxLocalRawBrightness(surface) > 15
                    && level.random.nextInt(4) != 0) {
                continue;
            }
            // 仅对最终选定的丧尸娘限制脚部高度，包含配置上限。
            if (!drowned && surface.getY() > Config.ZOMBIE_GIRL_NATURAL_SPAWN_MAX_Y.get()) {
                continue;
            }

            EntityType<? extends ZombieGirl> type = drowned
                    ? ModEntities.DROWNED_GIRL.get()
                    : ModEntities.ZOMBIE_GIRL.get();
            ZombieGirl entity = type.create(level);
            if (entity == null || !canSpawnAt(level, entity, surface, drowned)) {
                continue;
            }

            entity.moveTo(surface.getX() + 0.5D, surface.getY(), surface.getZ() + 0.5D,
                    level.random.nextFloat() * 360.0F, 0.0F);
            entity.finalizeSpawn(level, level.getCurrentDifficultyAt(surface), MobSpawnType.EVENT, null);
            level.addFreshEntity(entity);
            return;
        }
    }

    private static WildGirlCounts countWildGirls(ServerLevel level, ServerPlayer player) {
        double rangeSqr = (double) DESPAWN_RANGE * DESPAWN_RANGE;
        List<ZombieGirl> wild = level.getEntitiesOfClass(ZombieGirl.class,
                player.getBoundingBox().inflate(DESPAWN_RANGE),
                girl -> !girl.isTamed() && girl.distanceToSqr(player) <= rangeSqr);
        EntityType<?> zombieType = ModEntities.ZOMBIE_GIRL.get();
        EntityType<?> drownedType = ModEntities.DROWNED_GIRL.get();
        int zombie = 0;
        int drowned = 0;
        for (ZombieGirl girl : wild) {
            if (girl.getType() == zombieType) {
                zombie++;
            } else if (girl.getType() == drownedType) {
                drowned++;
            }
        }
        return new WildGirlCounts(zombie, drowned);
    }

    private record WildGirlCounts(int zombie, int drowned) {
        int total() {
            return zombie + drowned;
        }
    }

    private static boolean isNearPlayer(BlockPos pos, ServerPlayer player) {
        return pos.distSqr(player.blockPosition()) <= (double) PLAYER_RANGE * PLAYER_RANGE;
    }

    /** 仅检查区块是否已经加载，不触发任何区块加载或生成。 */
    private static boolean isChunkLoaded(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
    }

    private static BlockPos findSurface(ServerLevel level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (top <= level.getMinBuildHeight() || top >= level.getMaxBuildHeight()) {
            return null;
        }
        return new BlockPos(x, top, z);
    }

    private static boolean isWaterSpawn(ServerLevel level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER)
                || level.getFluidState(pos.below()).is(FluidTags.WATER);
    }

    private static boolean isNaturalSpawnGround(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return (state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.DIRT)
                || state.is(Blocks.COARSE_DIRT)
                || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.PODZOL)
                || state.is(Blocks.MYCELIUM))
                && state.isFaceSturdy(level, pos, Direction.UP)
                && level.getFluidState(pos).isEmpty();
    }

    private static boolean hasNaturalWaterbed(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos bottom = pos.mutable();
        while (level.getFluidState(bottom).is(FluidTags.WATER)) {
            BlockState state = level.getBlockState(bottom);
            if (!state.is(Blocks.WATER)
                    && !state.is(Blocks.BUBBLE_COLUMN)
                    && !state.is(Blocks.SEAGRASS)
                    && !state.is(Blocks.TALL_SEAGRASS)
                    && !state.is(Blocks.KELP)
                    && !state.is(Blocks.KELP_PLANT)) {
                return false;
            }
            if (bottom.getY() <= level.getMinBuildHeight()) {
                return false;
            }
            bottom.move(Direction.DOWN);
        }
        BlockState state = level.getBlockState(bottom);
        return (state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.DIRT)
                || state.is(Blocks.COARSE_DIRT)
                || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.CLAY)
                || state.is(Blocks.MUD)
                || state.is(Blocks.SAND)
                || state.is(Blocks.RED_SAND)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.STONE)
                || state.is(Blocks.DEEPSLATE)
                || state.is(Blocks.ANDESITE)
                || state.is(Blocks.DIORITE)
                || state.is(Blocks.GRANITE)
                || state.is(Blocks.TUFF)
                || state.is(Blocks.CALCITE))
                && state.isFaceSturdy(level, bottom, Direction.UP)
                && level.getFluidState(bottom).isEmpty();
    }

    private static boolean canSpawnAt(ServerLevel level, Mob entity, BlockPos pos, boolean drowned) {
        if (drowned) {
            if (!level.getFluidState(pos).is(FluidTags.WATER) || !hasNaturalWaterbed(level, pos)) {
                return false;
            }
        } else {
            if (!isNaturalSpawnGround(level, pos.below())) {
                return false;
            }
            if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) {
                return false;
            }
        }
        entity.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        return level.noCollision(entity)
                && level.getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(0.1D)).isEmpty();
    }
}
