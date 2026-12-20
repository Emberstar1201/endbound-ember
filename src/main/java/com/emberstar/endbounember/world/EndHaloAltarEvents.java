package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.util.Optional;

/**
 * 星尘光环末地遗迹的自动生成。
 * <p>
 * 每个存档在服务器启动时做一次 10% 概率判定；抽中后当末地原点区块 (0,0) 加载时，
 * 将结构的最低层地板中心对齐世界原点 (0,0,0) 放置，展示台保持为空。
 * </p>
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class EndHaloAltarEvents {
    private static final ResourceLocation TEMPLATE = ResourceLocation.fromNamespaceAndPath(
            EndboundEmber.MODID, "halo_altar");
    private static final ResourceLocation TEMPLATE_RESOURCE = ResourceLocation.fromNamespaceAndPath(
            EndboundEmber.MODID, "structure/halo_altar.nbt");
    private static final ChunkPos ALTAR_CHUNK = new ChunkPos(0, 0);
    /** 13×13 结构以原点为中心，会跨越 (-1,-1) 到 (0,0) 四个区块。 */
    private static final int MIN_ALTAR_CHUNK = -1;
    private static final int MAX_ALTAR_CHUNK = 0;
    private static final int AUTOMATIC_BLOCK_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** 模板最低层的世界高度；该层地板中心对齐末地原点 (0,0,0)。 */
    private static final int FLOOR_LAYER = 0;
    private static boolean pendingPlacement;

    private EndHaloAltarEvents() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        ServerLevel overworld = event.getServer().overworld();
        EndHaloAltarSavedData data = EndHaloAltarSavedData.get(overworld);
        data.rollOnce(overworld.getRandom());
        if (!data.shouldSpawn() || data.hasSpawned()) {
            return;
        }
        EndboundEmber.LOGGER.info("[末地祭坛] 本次存档抽中 10% 概率，将在末地底层原点 (0,0,0) 生成星尘光环遗迹");
        ServerLevel end = event.getServer().getLevel(Level.END);
        if (end != null && end.getChunkSource().getChunkNow(ALTAR_CHUNK.x, ALTAR_CHUNK.z) != null) {
            pendingPlacement = true;
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(Level.END)
                && event.getChunk().getPos().equals(ALTAR_CHUNK)) {
            pendingPlacement = true;
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!pendingPlacement) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel overworld = server.overworld();
        EndHaloAltarSavedData data = EndHaloAltarSavedData.get(overworld);
        if (!data.shouldSpawn() || data.hasSpawned()) {
            pendingPlacement = false;
            return;
        }
        ServerLevel end = server.getLevel(Level.END);
        if (end == null) {
            return;
        }
        for (int chunkX = MIN_ALTAR_CHUNK; chunkX <= MAX_ALTAR_CHUNK; chunkX++) {
            for (int chunkZ = MIN_ALTAR_CHUNK; chunkZ <= MAX_ALTAR_CHUNK; chunkZ++) {
                if (end.getChunkSource().getChunkNow(chunkX, chunkZ) == null) {
                    return;
                }
            }
        }
        pendingPlacement = false;
        placeAltar(end, data);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        pendingPlacement = false;
    }

    private static void placeAltar(ServerLevel level, EndHaloAltarSavedData data) {
        StructureTemplate template = loadTemplate(level);
        if (template == null) {
            return;
        }
        Vec3i size = template.getSize();
        // 模板中心地板位于 (sizeX / 2, 0, sizeZ / 2)，偏移后最低层中心正好落在世界 (0,0,0)。
        BlockPos origin = new BlockPos(-size.getX() / 2, FLOOR_LAYER, -size.getZ() / 2);
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(Rotation.NONE)
                .setMirror(Mirror.NONE)
                .setIgnoreEntities(false)
                .setKnownShape(true)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
        if (!template.placeInWorld(level, origin, origin, settings, level.getRandom(), AUTOMATIC_BLOCK_FLAGS)) {
            EndboundEmber.LOGGER.error("[末地祭坛] 结构放置失败，原点 {}", origin);
            return;
        }
        data.markSpawned();
        EndboundEmber.LOGGER.info("[末地祭坛] 已在末地底层原点生成星尘光环遗迹，范围 {}x{}x{}",
                size.getX(), size.getY(), size.getZ());
    }

    /** 优先从 StructureManager 加载，失败时从模组资源手动读取结构模板。 */
    @Nullable
    private static StructureTemplate loadTemplate(ServerLevel level) {
        StructureTemplate template = level.getStructureManager().get(TEMPLATE).orElse(null);
        if (template != null) {
            return template;
        }
        Optional<Resource> resource = level.getServer().getResourceManager().getResource(TEMPLATE_RESOURCE);
        if (resource.isEmpty()) {
            EndboundEmber.LOGGER.error("[末地祭坛] 结构模板 {} 加载失败", TEMPLATE_RESOURCE);
            return null;
        }
        try (InputStream in = resource.get().open()) {
            CompoundTag tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            template = new StructureTemplate();
            template.load(level.holderLookup(Registries.BLOCK), tag);
            return template;
        } catch (Throwable e) {
            EndboundEmber.LOGGER.error("[末地祭坛] 手动加载结构模板失败", e);
            return null;
        }
    }
}
