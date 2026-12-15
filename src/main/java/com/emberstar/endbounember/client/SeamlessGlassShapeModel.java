package com.emberstar.endbounember.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.emberstar.endbounember.EndboundEmber;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

public final class SeamlessGlassShapeModel extends BakedModelWrapper<BakedModel> {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final int STRIDE = DefaultVertexFormat.BLOCK.getVertexSize() / Integer.BYTES;
    private static final int UV = DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.UV0) / Integer.BYTES;
    private static final ModelProperty<Integer> NEIGHBORS = new ModelProperty<>();

    private final Map<BlockState, Integer> materialFaces;
    private final Map<BakedQuad, Frame> frames;

    private SeamlessGlassShapeModel(BakedModel original, Map<BlockState, Integer> materialFaces,
            Map<BakedQuad, Frame> frames) {
        super(original);
        this.materialFaces = materialFaces;
        this.frames = frames;
    }

    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<String, List<Block>> shapesByMaterial = new HashMap<>();
        for (var holder : EndboundEmber.GLASS_SHAPE_BLOCKS) {
            String path = holder.getId().getPath();
            if (path.startsWith("seamless_")) {
                int suffix = path.endsWith("_vertical_slab") ? path.length() - "_vertical_slab".length()
                        : path.lastIndexOf('_');
                String material = path.substring(0, suffix);
                shapesByMaterial.computeIfAbsent(material, key -> new ArrayList<>(3)).add(holder.get());
            }
        }

        var models = event.getModels();
        RandomSource random = RandomSource.create(42L);
        for (var holder : EndboundEmber.SEAMLESS_GLASS_BLOCKS) {
            Map<BlockState, Integer> materialFaces = new IdentityHashMap<>();
            for (BlockState state : holder.get().getStateDefinition().getPossibleStates()) {
                materialFaces.put(state, 0xFFFFFF);
            }
            List<Block> shapes = shapesByMaterial.get(holder.getId().getPath());
            for (Block shape : shapes) {
                for (BlockState state : shape.getStateDefinition().getPossibleStates()) {
                    materialFaces.put(state, contactFaces(state));
                }
            }
            Map<BakedQuad, Frame> frames = new IdentityHashMap<>();
            for (Block shape : shapes) {
                for (BlockState state : shape.getStateDefinition().getPossibleStates()) {
                    var location = BlockModelShaper.stateToModelLocation(state);
                    BakedModel original = models.get(location);
                    if (original != null) {
                        prepareFrames(original, state, random, frames);
                        models.put(location, new SeamlessGlassShapeModel(original, materialFaces, frames));
                    }
                }
            }
        }
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData originalData) {
        ModelData data = super.getModelData(level, pos, state, originalData);
        int neighbors = 0;
        BlockPos.MutableBlockPos adjacent = new BlockPos.MutableBlockPos();
        for (Direction direction : DIRECTIONS) {
            Integer faces = materialFaces.get(level.getBlockState(adjacent.setWithOffset(pos, direction)));
            if (faces != null) {
                int opposite = direction.getOpposite().ordinal() * 4;
                neighbors |= ((faces >>> opposite) & 15) << (direction.ordinal() * 4);
            }
        }
        if (neighbors == 0) {
            return data;
        }
        return data == ModelData.EMPTY ? ModelData.of(NEIGHBORS, neighbors)
                : data.derive().with(NEIGHBORS, neighbors).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
            ModelData data, @Nullable RenderType layer) {
        List<BakedQuad> quads = super.getQuads(state, side, random, data, layer);
        Integer neighbors = data.get(NEIGHBORS);
        if (neighbors == null || layer == null) {
            return quads;
        }
        List<BakedQuad> adjusted = null;
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            Frame frame = frames.get(quad);
            BakedQuad visible = frame == null ? quad : frame.connectedQuad(quad, neighbors);
            if (adjusted != null) {
                if (visible != null) {
                    adjusted.add(visible);
                }
            } else if (visible != quad) {
                adjusted = new ArrayList<>(quads.size());
                adjusted.addAll(quads.subList(0, i));
                if (visible != null) {
                    adjusted.add(visible);
                }
            }
        }
        return adjusted == null ? quads : adjusted;
    }

    private static int contactFaces(BlockState state) {
        int[] faces = {0};
        // 方块仅以半格为单位切分，每个接触面用四位表示四个象限。
        state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
            int[] min = {(int) Math.round(x0 * 16), (int) Math.round(y0 * 16), (int) Math.round(z0 * 16)};
            int[] max = {(int) Math.round(x1 * 16), (int) Math.round(y1 * 16), (int) Math.round(z1 * 16)};
            for (Direction direction : DIRECTIONS) {
                int axis = direction.getAxis().ordinal();
                if (positive(direction) ? max[axis] == 16 : min[axis] == 0) {
                    faces[0] |= faceMask(direction, min, max);
                }
            }
        });
        return faces[0];
    }

    private static void prepareFrames(BakedModel model, BlockState state, RandomSource random,
            Map<BakedQuad, Frame> frames) {
        List<BakedQuad> quads = new ArrayList<>();
        for (Direction direction : DIRECTIONS) {
            random.setSeed(42L);
            quads.addAll(model.getQuads(state, direction, random, ModelData.EMPTY, null));
        }
        random.setSeed(42L);
        quads.addAll(model.getQuads(state, null, random, ModelData.EMPTY, null));

        BakedQuad[] fill = new BakedQuad[6];
        for (BakedQuad quad : quads) {
            if (isFill(quad)) {
                fill[quad.getDirection().ordinal()] = quad;
            }
        }
        for (BakedQuad quad : quads) {
            BakedQuad sample = fill[quad.getDirection().ordinal()];
            if (sample != null && !frames.containsKey(quad) && !isFill(quad)) {
                Frame frame = frame(quad, sample);
                if (frame != null) {
                    frames.put(quad, frame);
                }
            }
        }
    }

    private static boolean isFill(BakedQuad quad) {
        float u0 = Float.POSITIVE_INFINITY, v0 = u0;
        float u1 = Float.NEGATIVE_INFINITY, v1 = u1;
        int[] vertices = quad.getVertices();
        for (int i = UV; i < vertices.length; i += STRIDE) {
            float u = Float.intBitsToFloat(vertices[i]);
            float v = Float.intBitsToFloat(vertices[i + 1]);
            u0 = Math.min(u0, u);
            u1 = Math.max(u1, u);
            v0 = Math.min(v0, v);
            v1 = Math.max(v1, v);
        }
        TextureAtlasSprite sprite = quad.getSprite();
        float width = sprite.getU1() - sprite.getU0();
        float height = sprite.getV1() - sprite.getV0();
        // 模板填充面采样中央 1×1 像素；边框则采样 16×1，两者可能共用精灵。
        return u1 - u0 < width * 0.09F && v1 - v0 < height * 0.09F
                && u0 > sprite.getU0() + width * 0.35F && u1 < sprite.getU1() - width * 0.35F
                && v0 > sprite.getV0() + height * 0.35F && v1 < sprite.getV1() - height * 0.35F;
    }

    @Nullable
    private static Frame frame(BakedQuad quad, BakedQuad fill) {
        int[] min = {16, 16, 16};
        int[] max = {0, 0, 0};
        int[] vertices = quad.getVertices();
        for (int i = 0; i < vertices.length; i += STRIDE) {
            for (int axis = 0; axis < 3; axis++) {
                float coordinate = Float.intBitsToFloat(vertices[i + axis]) * 16;
                int pixel = Math.round(coordinate);
                if (pixel < 0 || pixel > 16 || Math.abs(pixel - coordinate) > 0.001F) {
                    return null;
                }
                min[axis] = Math.min(min[axis], pixel);
                max[axis] = Math.max(max[axis], pixel);
            }
        }
        Direction normal = quad.getDirection();
        int axis = normal.getAxis().ordinal();
        int plane = min[axis];
        if (plane != max[axis] || (plane != 0 && plane != 8 && plane != 16)) {
            return null;
        }
        int a = (axis + 1) % 3;
        int b = (axis + 2) % 3;
        if (max[a] == min[a] || max[b] == min[b] || (max[a] - min[a] != 1 && max[b] - min[b] != 1)) {
            return null;
        }

        int covered = plane == (positive(normal) ? 16 : 0) ? faceMask(normal, min, max) : 0;
        int[] behindMin = min.clone();
        int[] behindMax = max.clone();
        behindMin[axis] = positive(normal) ? plane - 1 : plane;
        behindMax[axis] = behindMin[axis] + 1;
        int[] aheadMin = min.clone();
        int[] aheadMax = max.clone();
        aheadMin[axis] = positive(normal) ? plane : plane - 1;
        aheadMax[axis] = aheadMin[axis] + 1;
        int canJoin = 0;
        int step = 0;
        for (Direction direction : DIRECTIONS) {
            int tangent = direction.getAxis().ordinal();
            if (tangent == axis || max[tangent] - min[tangent] != 1
                    || (positive(direction) ? max[tangent] != 16 : min[tangent] != 0)) {
                continue;
            }
            canJoin |= faceMask(direction, behindMin, behindMax);
            if (plane == 8) {
                // 邻居越过本面的高度时依然存在台阶，不能把轮廓同化掉。
                step |= faceMask(direction, aheadMin, aheadMax);
            }
        }
        return covered == 0 && canJoin == 0 ? null
                : new Frame(covered, canJoin, step, canJoin == 0 ? null : withFill(quad, fill));
    }

    private static BakedQuad withFill(BakedQuad quad, BakedQuad fill) {
        int[] vertices = quad.getVertices().clone();
        int[] sample = fill.getVertices();
        float u = 0F;
        float v = 0F;
        for (int i = UV; i < sample.length; i += STRIDE) {
            u += Float.intBitsToFloat(sample[i]);
            v += Float.intBitsToFloat(sample[i + 1]);
        }
        for (int i = UV; i < vertices.length; i += STRIDE) {
            vertices[i] = Float.floatToRawIntBits(u * 0.25F);
            vertices[i + 1] = Float.floatToRawIntBits(v * 0.25F);
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), fill.getSprite(),
                quad.isShade(), quad.hasAmbientOcclusion());
    }

    private static int faceMask(Direction direction, int[] min, int[] max) {
        int axis = direction.getAxis().ordinal();
        int a = (axis + 1) % 3;
        int b = (axis + 2) % 3;
        int mask = 0;
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                if (min[a] < (i + 1) * 8 && max[a] > i * 8 && min[b] < (j + 1) * 8 && max[b] > j * 8) {
                    mask |= 1 << (i * 2 + j);
                }
            }
        }
        return mask << (direction.ordinal() * 4);
    }

    private static boolean positive(Direction direction) {
        return direction.getAxisDirection() == Direction.AxisDirection.POSITIVE;
    }

    private record Frame(int covered, int canJoin, int step, @Nullable BakedQuad filled) {
        @Nullable
        BakedQuad connectedQuad(BakedQuad original, int neighbors) {
            if (covered != 0 && (neighbors & covered) == covered) {
                return null;
            }
            for (int shift = 0; (canJoin >>> shift) != 0; shift += 4) {
                int mask = 15 << shift;
                int required = canJoin & mask;
                if (required != 0 && (neighbors & required) == required && (neighbors & step & mask) == 0) {
                    return filled;
                }
            }
            return original;
        }
    }
}
