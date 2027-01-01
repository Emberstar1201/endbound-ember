package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.block.Mirror;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;
import org.jetbrains.annotations.Nullable;

public final class FixedTemplateStructurePiece extends TemplateStructurePiece implements PieceBeardifierModifier {

    /** 营地模板：第 0 层为导出残留的空气与 structure_block，第 1 层为泥土地基，第 2 层为草地/木板地表。 */
    static final int CAMP_GROUND_LAYER = 2;
    /** 营地泥土地基向下补填的最大深度，避免把洼地填成无底土柱。 */
    static final int MAX_FOUNDATION_DEPTH = 32;

    private static final ResourceLocation CAMP_TEMPLATE = ResourceLocation.fromNamespaceAndPath(
            EndboundEmber.MODID, "zombie_girl_camp");

    /**
     * 营地整体下移后，模板第 0 层（只有空气和 structure_block）落在原世界地基内部。
     * 若照常写入空气会把营地泥土地基下方挖空，使营地像“贴”在地表上；
     * 这里只跳过地表层以下的空气，其余所有结构方块（地基、地表、建筑、装饰）仍完整保留。
     */
    private static final StructureProcessor IGNORE_BURIED_AIR = new StructureProcessor() {
        @Nullable
        @Override
        public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
                                                                 StructureTemplate.StructureBlockInfo blockInfo,
                                                                 StructureTemplate.StructureBlockInfo relativeBlockInfo,
                                                                 StructurePlaceSettings settings) {
            // blockInfo 是模板相对坐标，relativeBlockInfo 是世界坐标
            return blockInfo.pos().getY() < CAMP_GROUND_LAYER && relativeBlockInfo.state().isAir()
                    ? null : relativeBlockInfo;
        }

        @Override
        protected StructureProcessorType<?> getType() {
            return StructureProcessorType.BLOCK_IGNORE;
        }
    };

    public FixedTemplateStructurePiece(StructureTemplateManager manager, ResourceLocation template, BlockPos origin) {
        super(ModStructures.FIXED_TEMPLATE_PIECE.get(), 0, manager, template, template.toString(),
                makeSettings(template), origin);
    }

    private FixedTemplateStructurePiece(StructureTemplateManager manager, CompoundTag tag) {
        super(ModStructures.FIXED_TEMPLATE_PIECE.get(), tag, manager, FixedTemplateStructurePiece::makeSettings);
    }

    public static FixedTemplateStructurePiece load(StructureTemplateManager manager, CompoundTag tag) {
        return new FixedTemplateStructurePiece(manager, tag);
    }

    private static StructurePlaceSettings makeSettings(ResourceLocation template) {
        // 模板空气也必须写入世界，清除道路、墓碑等预留空间中的原有地形。
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(Rotation.NONE)
                .setMirror(Mirror.NONE)
                .setIgnoreEntities(false)
                .setKnownShape(true)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
        // 营地需要埋入世界地基，单独跳过最底层会挖空地基的空气层
        if (CampTemplates.isCamp(template)) {
            settings.setIgnoreEntities(true);
            settings.addProcessor(IGNORE_BURIED_AIR);
        }
        return settings;
    }

    /** 营地放置设置：跳过埋入地底的模板空气层，其余方块全部写入。 */
    static StructurePlaceSettings campSettings() {
        return makeSettings(CAMP_TEMPLATE);
    }

    private boolean isCampTemplate() {
        return CampTemplates.isCamp(this.makeTemplateLocation());
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level,
                                   RandomSource random, BoundingBox box) {
        // 当前两个模板没有需要额外实体或方块处理的数据标记；覆盖此钩子以完成TemplateStructurePiece契约。
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pos) {
        super.postProcess(level, structureManager, generator, random, box, chunkPos, pos);
        if (!isCampTemplate()) return;
        // 营地不再要求整片地形平坦：模板空气会削平高侧，这里在世界生成阶段立即向下补填地基，
        // 把低侧空隙接到原世界实心地形上，保证区块刚生成时营地也不会悬空。
        fillWorldGenFoundation(level, box);
        ZombieGirlCampEvents.recordWorldGenTreeFootprint(level, this.templatePosition, this.template.getSize());
        for (StructureTemplate.StructureBlockInfo info
                : this.template.filterBlocks(this.templatePosition, this.placeSettings, Blocks.STRUCTURE_BLOCK)) {
            // 模板残留的结构方块位于最底层，下移后已埋入地底，不再需要补草地
            if (info.pos().getY() < this.templatePosition.getY() + CAMP_GROUND_LAYER) continue;
            if (box.isInside(info.pos()) && level.getBlockState(info.pos()).isAir()) {
                level.setBlock(info.pos(), Blocks.GRASS_BLOCK.defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    /**
     * 世界生成线程内的地基补填：只处理当前区块可写范围（box）内的营地列，
     * 从模板泥土地基（相对第 1 层）下方开始向下填充泥土，直到接上原世界不可替换的实心方块
     * 或达到 {@link #MAX_FOUNDATION_DEPTH}。水面、植被、洞穴等可替换方块都会被填实。
     * 每个区块各填自己范围内的列，拼起来覆盖整片营地占地。
     */
    private void fillWorldGenFoundation(WorldGenLevel level, BoundingBox box) {
        Vec3i size = this.template.getSize();
        int minX = Math.max(this.templatePosition.getX(), box.minX());
        int maxX = Math.min(this.templatePosition.getX() + size.getX() - 1, box.maxX());
        int minZ = Math.max(this.templatePosition.getZ(), box.minZ());
        int maxZ = Math.min(this.templatePosition.getZ() + size.getZ() - 1, box.maxZ());
        if (minX > maxX || minZ > maxZ) return;
        // 模板第 0 层空气已跳过，templatePosition.y 就是泥土层正下方
        int startY = this.templatePosition.getY();
        int lowestY = Math.max(startY - MAX_FOUNDATION_DEPTH, box.minY());
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = startY; y >= lowestY; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!state.canBeReplaced() && state.getFluidState().isEmpty()) break;
                    level.setBlock(pos, dirt, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    /**
     * 只有营地启用胡须地形过渡（beard_thin）：以营地地表层（第 2 层）作为基准高度，
     * 让营地四周的地形平滑过渡到营地草地表面，避免 37×37 平台边缘像生硬拼接。
     * 过渡只作用于营地自身地块周围的地形噪声，不会改动其他模组结构的方块。
     */
    @Override
    public BoundingBox getBeardifierBox() {
        if (!isCampTemplate()) return this.boundingBox;
        int groundY = this.templatePosition.getY() + CAMP_GROUND_LAYER;
        return new BoundingBox(this.boundingBox.minX(), groundY, this.boundingBox.minZ(),
                this.boundingBox.maxX(), groundY, this.boundingBox.maxZ());
    }

    @Override
    public TerrainAdjustment getTerrainAdjustment() {
        return isCampTemplate() ? TerrainAdjustment.BEARD_THIN : TerrainAdjustment.NONE;
    }

    @Override
    public int getGroundLevelDelta() {
        return 0;
    }

    public BlockPos templateOrigin() {
        return this.templatePosition;
    }

}
