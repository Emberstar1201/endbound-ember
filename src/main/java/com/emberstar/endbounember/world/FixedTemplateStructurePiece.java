package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.block.Mirror;

public final class FixedTemplateStructurePiece extends TemplateStructurePiece {

    public FixedTemplateStructurePiece(StructureTemplateManager manager, ResourceLocation template, BlockPos origin) {
        super(ModStructures.FIXED_TEMPLATE_PIECE.get(), 0, manager, template, template.toString(),
                makeSettings(), origin);
    }

    private FixedTemplateStructurePiece(StructureTemplateManager manager, CompoundTag tag) {
        super(ModStructures.FIXED_TEMPLATE_PIECE.get(), tag, manager, ignored -> makeSettings());
    }

    public static FixedTemplateStructurePiece load(StructureTemplateManager manager, CompoundTag tag) {
        return new FixedTemplateStructurePiece(manager, tag);
    }

    private static final ResourceLocation CAMP_TEMPLATE = ResourceLocation.fromNamespaceAndPath(
            EndboundEmber.MODID, "zombie_girl_camp");

    private static StructurePlaceSettings makeSettings() {
        // 模板空气也必须写入世界，清除道路、墓碑等预留空间中的原有地形。
        return new StructurePlaceSettings()
                .setRotation(Rotation.NONE)
                .setMirror(Mirror.NONE)
                .setIgnoreEntities(false)
                .setKnownShape(true)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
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
        if (!CAMP_TEMPLATE.equals(this.makeTemplateLocation())) return;
        ZombieGirlCampEvents.recordWorldGenTreeFootprint(level, this.templatePosition, this.template.getSize());
        for (StructureTemplate.StructureBlockInfo info
                : this.template.filterBlocks(this.templatePosition, this.placeSettings, Blocks.STRUCTURE_BLOCK)) {
            if (box.isInside(info.pos()) && level.getBlockState(info.pos()).isAir()) {
                level.setBlock(info.pos(), Blocks.GRASS_BLOCK.defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    public BlockPos templateOrigin() {
        return this.templatePosition;
    }

}
