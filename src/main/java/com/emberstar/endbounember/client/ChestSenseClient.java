package com.emberstar.endbounember.client;

import java.util.HashSet;
import java.util.OptionalDouble;
import java.util.Set;

import org.lwjgl.glfw.GLFW;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/** 按键限时感知客户端已经收到的存储方块；不请求或加载任何区块。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class ChestSenseClient {
    public static final KeyMapping KEY = new KeyMapping("key.endbound_ember.chest_sense",
            GLFW.GLFW_KEY_PAGE_UP, "key.categories.endbound_ember");
    private static final int SCAN_INTERVAL = 10;
    private static int remainingTicks;
    // 缓存不持有区块或方块实体，避免在区块卸载后继续引用它们。
    private static final Set<BlockPos> CHESTS = new HashSet<>();
    private static ClientLevel cachedLevel;
    private static int ticksUntilScan;
    private static int cachedRadius = -1;

    private static final RenderType GOLD_LINES = RenderType.create(
            "endbound_ember_chest_sense", DefaultVertexFormat.POSITION_COLOR_NORMAL,
            VertexFormat.Mode.LINES, 8192, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(2.0D)))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    // AFTER_LEVEL 必须直接输出主目标，不能沿用 ITEM_ENTITY_TARGET。
                    .setOutputState(RenderStateShard.MAIN_TARGET)
                    .createCompositeState(false));

    private ChestSenseClient() {}

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(KEY);
    }

    private static void clear() {
        remainingTicks = 0;
        CHESTS.clear();
        cachedLevel = null;
        ticksUntilScan = 0;
        cachedRadius = -1;
    }

    private static boolean isTarget(ClientLevel level, BlockEntity entity) {
        if (entity == null || entity.isRemoved()) return false;
        if (entity instanceof EnderChestBlockEntity
                || entity instanceof Container container && container.getContainerSize() > 0) return true;
        // 仅在扫描时查询能力；无方向暴露失败后再检查全部六个方向。
        BlockPos pos = entity.getBlockPos();
        var state = entity.getBlockState();
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, entity, null);
        if (handler != null && handler.getSlots() > 0) return true;
        for (Direction direction : Direction.values()) {
            handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, entity, direction);
            if (handler != null && handler.getSlots() > 0) return true;
        }
        return false;
    }

    private static boolean inRange(BlockPos pos, Vec3 center, double radiusSquared) {
        double dx = pos.getX() + 0.5D - center.x;
        double dy = pos.getY() + 0.5D - center.y;
        double dz = pos.getZ() + 0.5D - center.z;
        return dx * dx + dy * dy + dz * dz <= radiusSquared;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        boolean enabled = level != null && minecraft.player != null && Config.CHEST_SENSE_ENABLED.get();
        // 先清旧世界/禁用状态，再消费按键，避免清掉本 tick 的新激活。
        if (!enabled || cachedLevel != level) {
            clear();
            if (enabled) cachedLevel = level;
        }
        if (enabled && !minecraft.isPaused() && remainingTicks > 0) {
            if (--remainingTicks == 0) {
                CHESTS.clear();
                ticksUntilScan = 0;
            }
        }
        while (KEY.consumeClick()) {
            if (enabled && minecraft.screen == null) {
                remainingTicks = 200;
                ticksUntilScan = 0;
            }
        }
        if (!enabled || remainingTicks <= 0 || minecraft.isPaused()) return;
        int radius = Config.CHEST_SENSE_RADIUS.get();
        if (radius != cachedRadius) {
            cachedRadius = radius;
            ticksUntilScan = 0;
        }
        // 按键激活/刷新或修改半径时立即扫描，激活期间每 10 个非暂停 tick 扫描。
        if (ticksUntilScan > 0 && --ticksUntilScan > 0) return;
        ticksUntilScan = SCAN_INTERVAL;
        scan(level, minecraft.player.getBoundingBox().getCenter(), radius);
    }

    private static void scan(ClientLevel level, Vec3 center, int radius) {
        CHESTS.clear();
        double radiusSquared = (double) radius * radius;
        int minX = Mth.floor(center.x - radius) >> 4;
        int maxX = Mth.floor(center.x + radius) >> 4;
        int minZ = Mth.floor(center.z - radius) >> 4;
        int maxZ = Mth.floor(center.z + radius) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    if (inRange(entry.getKey(), center, radiusSquared) && isTarget(level, entry.getValue())) {
                        CHESTS.add(entry.getKey().immutable());
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        // 同一物理客户端也可能收到集成服务器事件，只处理客户端世界。
        if (event.getLevel() instanceof ClientLevel) clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null || !Config.CHEST_SENSE_ENABLED.get()
                || cachedLevel != level) {
            clear();
            return;
        }
        if (remainingTicks <= 0 || minecraft.options.hideGui || CHESTS.isEmpty()) return;

        Vec3 center = minecraft.player.getBoundingBox().getCenter();
        Vec3 camera = event.getCamera().getPosition();
        int radius = Config.CHEST_SENSE_RADIUS.get();
        double radiusSquared = (double) radius * radius;
        // AFTER_LEVEL 的 PoseStack 不含相机旋转，视图矩阵由事件单独提供。
        PoseStack viewPose = new PoseStack();
        viewPose.mulPose(event.getModelViewMatrix());
        // 使用独立缓冲，不 flush 全局 bufferSource，也不直接改写 RenderSystem 状态。
        try (ByteBufferBuilder storage = new ByteBufferBuilder(8192)) {
            BufferBuilder vertices = new BufferBuilder(storage, VertexFormat.Mode.LINES,
                    DefaultVertexFormat.POSITION_COLOR_NORMAL);
            for (BlockPos pos : CHESTS) {
                if (!inRange(pos, center, radiusSquared)) continue;
                LevelChunk chunk = level.getChunkSource().getChunk(
                        pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                BlockEntity entity = chunk.getBlockEntities().get(pos);
                if (entity == null || entity.isRemoved()) continue;

                VoxelShape shape = chunk.getBlockState(pos).getShape(level, pos);
                AABB bounds = (shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos))
                        .inflate(0.002D);
                // 世界坐标用于视锥测试；没有射线或遮挡剔除。
                if (!event.getFrustum().isVisible(bounds)) continue;
                LevelRenderer.renderLineBox(viewPose, vertices,
                        bounds.move(-camera.x, -camera.y, -camera.z),
                        1.0F, 0.78F, 0.12F, 1.0F);
            }
            MeshData mesh = vertices.build();
            if (mesh != null) GOLD_LINES.draw(mesh);
        }
    }
}
