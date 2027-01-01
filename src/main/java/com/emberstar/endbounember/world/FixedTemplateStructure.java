package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.Optional;

public final class FixedTemplateStructure extends Structure {
    static final ResourceLocation CAMP_TEMPLATE = ResourceLocation.fromNamespaceAndPath(
            EndboundEmber.MODID, "zombie_girl_camp");
    static final int VILLAGE_BUFFER = 4;
    private static final ResourceLocation VILLAGES = ResourceLocation.withDefaultNamespace("villages");
    // 拼图扩展以首片中心为准；额外留一个区块容纳原版村庄首片中心相对起点的偏移。
    private static final int VILLAGE_START_REACH = JigsawStructure.MAX_TOTAL_STRUCTURE_RANGE + 16;
    public static final MapCodec<FixedTemplateStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Structure.settingsCodec(instance),
            ResourceLocation.CODEC.fieldOf("template").forGetter(structure -> structure.template),
            Codec.INT.fieldOf("y_offset").forGetter(structure -> structure.yOffset),
            Codec.INT.optionalFieldOf("minimum_surface_y", Integer.MIN_VALUE).forGetter(structure -> structure.minimumSurfaceY),
            Codec.INT.optionalFieldOf("maximum_corner_height_difference", -1).forGetter(structure -> structure.maximumCornerHeightDifference),
            Codec.BOOL.optionalFieldOf("forest_or_plains", false).forGetter(structure -> structure.forestOrPlains),
            Codec.BOOL.optionalFieldOf("overworld_surface", false).forGetter(structure -> structure.overworldSurface)
    ).apply(instance, FixedTemplateStructure::new));

    private final ResourceLocation template;
    private final int yOffset;
    private final int minimumSurfaceY;
    private final int maximumCornerHeightDifference;
    private final boolean forestOrPlains;
    private final boolean overworldSurface;

    private FixedTemplateStructure(StructureSettings settings, ResourceLocation template, int yOffset,
                                   int minimumSurfaceY, int maximumCornerHeightDifference,
                                   boolean forestOrPlains, boolean overworldSurface) {
        super(settings);
        this.template = template;
        this.yOffset = yOffset;
        this.minimumSurfaceY = minimumSurfaceY;
        this.maximumCornerHeightDifference = maximumCornerHeightDifference;
        this.forestOrPlains = forestOrPlains;
        this.overworldSurface = overworldSurface;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        // 墓园候选区块中约一半通过筛选，使用坐标奇偶保持不同区块生成结果稳定。
        if (this.template.getPath().equals("cemetery")
                && Math.floorMod(chunk.x + chunk.z + 76290411, 2) != 0) return Optional.empty();
        int centerX = chunk.getMiddleBlockX();
        int centerZ = chunk.getMiddleBlockZ();
        ChunkGenerator generator = context.chunkGenerator();
        LevelHeightAccessor height = context.heightAccessor();
        int surfaceY = generator.getFirstFreeHeight(centerX, centerZ, Heightmap.Types.WORLD_SURFACE_WG,
                height, context.randomState());
        if (surfaceY < this.minimumSurfaceY || surfaceY <= height.getMinBuildHeight()
                || surfaceY >= height.getMaxBuildHeight()) return Optional.empty();
        if (generator.getBaseColumn(centerX, centerZ, height, context.randomState()).getBlock(surfaceY - 1)
                .getFluidState().isSource()) return Optional.empty();

        Holder<Biome> centerBiome = context.biomeSource().getNoiseBiome(QuartPos.fromBlock(centerX),
                QuartPos.fromBlock(surfaceY - 1), QuartPos.fromBlock(centerZ), context.randomState().sampler());
        if (!validBiome(centerBiome)) return Optional.empty();

        ResourceLocation selectedTemplate = CAMP_TEMPLATE.equals(this.template) ? CampTemplates.choose(context.random()) : this.template;
        var templateSize = context.structureTemplateManager().get(selectedTemplate)
                .map(StructureTemplate::getSize).orElse(null);
        if (templateSize == null || templateSize.getX() <= 0
                || templateSize.getY() <= 0 || templateSize.getZ() <= 0) return Optional.empty();
        int originY = surfaceY + this.yOffset;
        if (originY < height.getMinBuildHeight()
                || originY + templateSize.getY() > height.getMaxBuildHeight()) return Optional.empty();
        // 营地不再限制占地高差（默认 -1），改由胡须地形过渡 + 放置时补填地基来适应坡地；
        // 但仍对采样角落做生物群系与水源校验，避免营地一半压进海洋、河流或山地。
        if (this.maximumCornerHeightDifference >= 0 || this.overworldSurface) {
            int minimumY = surfaceY;
            int maximumY = surfaceY;
            // 每隔四格检查地形，并包含模板最后一行、列，避免漏掉边缘土坡。
            int lastX = templateSize.getX() - 1;
            int lastZ = templateSize.getZ() - 1;
            for (int dx = 0; dx < lastX + 4; dx += 4) {
                for (int dz = 0; dz < lastZ + 4; dz += 4) {
                    int x = centerX - templateSize.getX() / 2 + Math.min(dx, lastX);
                    int z = centerZ - templateSize.getZ() / 2 + Math.min(dz, lastZ);
                    int cornerY = generator.getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,
                            height, context.randomState());
                    if (cornerY <= height.getMinBuildHeight()) return Optional.empty();
                    if (this.maximumCornerHeightDifference >= 0) {
                        minimumY = Math.min(minimumY, cornerY);
                        maximumY = Math.max(maximumY, cornerY);
                        // 限制整片占地的最高、最低差，而不只是相对中心的高度差。
                        if (maximumY - minimumY > this.maximumCornerHeightDifference) return Optional.empty();
                    }
                    Holder<Biome> biome = context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x),
                            QuartPos.fromBlock(cornerY - 1), QuartPos.fromBlock(z), context.randomState().sampler());
                    if (!validBiome(biome)) return Optional.empty();
                    if (generator.getBaseColumn(x, z, height, context.randomState()).getBlock(cornerY - 1)
                            .getFluidState().isSource()) return Optional.empty();
                }
            }
        }

        BlockPos origin = new BlockPos(centerX - templateSize.getX() / 2, originY,
                centerZ - templateSize.getZ() / 2);
        if (CAMP_TEMPLATE.equals(this.template) && overlapsVanillaVillage(context, BoundingBox.fromCorners(origin,
                origin.offset(templateSize.getX() - 1, templateSize.getY() - 1, templateSize.getZ() - 1)))) {
            return Optional.empty();
        }
        return Optional.of(new GenerationStub(new BlockPos(centerX, surfaceY, centerZ),
                pieces -> pieces.addPiece(new FixedTemplateStructurePiece(context.structureTemplateManager(),
                        selectedTemplate, origin))));
    }

    // STRUCTURE_STARTS 阶段查不到邻区块的实际起点；用原版相同的种子、选权与生物群系验证重算布局，
    // 不请求区块、不写入起点。仅处理原版 villages 的随机散布，不尝试模拟任意第三方结构集。
    private static boolean overlapsVanillaVillage(GenerationContext context, BoundingBox camp) {
        StructureSet villages = context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(VILLAGES);
        if (villages == null || !(villages.placement() instanceof RandomSpreadStructurePlacement placement)
                || !villages.structures().stream().allMatch(entry -> entry.structure().value() instanceof JigsawStructure)) {
            return false;
        }
        int minX = camp.minX() - VILLAGE_BUFFER;
        int minZ = camp.minZ() - VILLAGE_BUFFER;
        int maxX = camp.maxX() + VILLAGE_BUFFER;
        int maxZ = camp.maxZ() + VILLAGE_BUFFER;
        int firstX = (minX - VILLAGE_START_REACH) >> 4;
        int firstZ = (minZ - VILLAGE_START_REACH) >> 4;
        int lastX = (maxX + VILLAGE_START_REACH) >> 4;
        int lastZ = (maxZ + VILLAGE_START_REACH) >> 4;
        int spacing = placement.spacing();
        // 每个随机散布网格仅有一个候选区块，支持负坐标与跨网格的营地边缘。
        for (int rx = Math.floorDiv(firstX, spacing); rx <= Math.floorDiv(lastX, spacing); rx++) {
            for (int rz = Math.floorDiv(firstZ, spacing); rz <= Math.floorDiv(lastZ, spacing); rz++) {
                ChunkPos candidate = placement.getPotentialStructureChunk(context.seed(), rx * spacing, rz * spacing);
                if (candidate.x < firstX || candidate.x > lastX || candidate.z < firstZ || candidate.z > lastZ
                        || !placement.applyAdditionalChunkRestrictions(candidate.x, candidate.z, context.seed())) continue;
                StructureStart start = predictVillageStart(context, villages, candidate);
                if (start.isValid() && start.getPieces().stream().anyMatch(piece ->
                        piece.getBoundingBox().intersects(minX, minZ, maxX, maxZ))) return true;
            }
        }
        return false;
    }

    private static StructureStart predictVillageStart(GenerationContext context, StructureSet villages, ChunkPos candidate) {
        var entries = new ArrayList<>(villages.structures());
        int weight = entries.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(context.seed(), candidate.x, candidate.z);
        while (!entries.isEmpty()) {
            int roll = random.nextInt(weight);
            int index = 0;
            while ((roll -= entries.get(index).weight()) >= 0) index++;
            var entry = entries.remove(index);
            Structure structure = entry.structure().value();
            StructureStart start = structure.generate(context.registryAccess(), context.chunkGenerator(), context.biomeSource(),
                    context.randomState(), context.structureTemplateManager(), context.seed(), candidate, 0,
                    context.heightAccessor(), structure.biomes()::contains);
            if (start.isValid()) return start;
            weight -= entry.weight();
        }
        return StructureStart.INVALID_START;
    }

    private boolean validBiome(Holder<Biome> biome) {
        if (this.forestOrPlains) return biome.is(BiomeTags.IS_FOREST) || biome.is(Tags.Biomes.IS_PLAINS);
        if (this.overworldSurface) {
            return biome.is(BiomeTags.IS_OVERWORLD) && !biome.is(BiomeTags.IS_OCEAN)
                    && !biome.is(BiomeTags.IS_RIVER) && !biome.is(BiomeTags.IS_MOUNTAIN);
        }
        return true;
    }

    @Override
    public StructureType<?> type() {
        return this.template.getPath().equals("cemetery") ? ModStructures.CEMETERY.get() : ModStructures.CAMP.get();
    }
}
