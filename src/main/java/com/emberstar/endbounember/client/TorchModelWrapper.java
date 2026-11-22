package com.emberstar.endbounember.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.emberstar.endbounember.Config;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * 加速火把模型包装：按客户端配置在 16×16 与 64×64 贴图之间切换。
 * <p>烘焙时为每种朝向预先准备一份替换过高清精灵的四边形列表，
 * 渲染时再按配置挑选，因此切换开关不需要重新加载资源包；
 * 已烘焙进区块网格的方块由客户端 tick 里重建区块刷新。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class TorchModelWrapper extends BakedModelWrapper<BakedModel> {
    private final Map<Direction, List<BakedQuad>> highResolutionQuads = new EnumMap<>(Direction.class);
    private final List<BakedQuad> highResolutionAllQuads;
    private final TextureAtlasSprite highResolutionSprite;

    public TorchModelWrapper(BakedModel originalModel, TextureAtlasSprite highResolutionSprite) {
        super(originalModel);
        this.highResolutionSprite = highResolutionSprite;
        // 方块模型按面渲染，物品模型走 side == null 的全量列表，两种都要准备。
        RandomSource random = RandomSource.create(42L);
        for (Direction direction : Direction.values()) {
            this.highResolutionQuads.put(direction, this.replaceSprites(originalModel.getQuads(null, direction, random)));
        }
        this.highResolutionAllQuads = this.replaceSprites(originalModel.getQuads(null, null, random));
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        if (!Config.HIGH_RESOLUTION_FLAME_PARTICLES.get()) {
            return super.getQuads(state, side, random);
        }
        return side == null ? this.highResolutionAllQuads
                : this.highResolutionQuads.getOrDefault(side, List.of());
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
            ModelData extraData, @Nullable RenderType renderType) {
        if (!Config.HIGH_RESOLUTION_FLAME_PARTICLES.get()) {
            return super.getQuads(state, side, random, extraData, renderType);
        }
        return side == null ? this.highResolutionAllQuads
                : this.highResolutionQuads.getOrDefault(side, List.of());
    }

    /** 破坏方块时的粒子也用高清贴图，避免碎屑突然变糊。 */
    @Override
    public TextureAtlasSprite getParticleIcon() {
        return Config.HIGH_RESOLUTION_FLAME_PARTICLES.get()
                ? this.highResolutionSprite
                : super.getParticleIcon();
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        return Config.HIGH_RESOLUTION_FLAME_PARTICLES.get()
                ? this.highResolutionSprite
                : super.getParticleIcon(data);
    }

    /** 替换精灵时同步把原 UV 坐标映射到高清精灵范围。 */
    private List<BakedQuad> replaceSprites(List<BakedQuad> quads) {
        List<BakedQuad> replaced = new ArrayList<>(quads.size());
        for (BakedQuad quad : quads) {
            int[] vertices = quad.getVertices().clone();
            int stride = DefaultVertexFormat.BLOCK.getVertexSize() / Integer.BYTES;
            int uvOffset = DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.UV0) / Integer.BYTES;
            TextureAtlasSprite originalSprite = quad.getSprite();
            for (int vertex = 0; vertex < 4; vertex++) {
                int uvIndex = vertex * stride + uvOffset;
                float oldU = Float.intBitsToFloat(vertices[uvIndex]);
                float oldV = Float.intBitsToFloat(vertices[uvIndex + 1]);
                float localU = originalSprite.getU0() == originalSprite.getU1() ? 0.0F
                        : (oldU - originalSprite.getU0()) / (originalSprite.getU1() - originalSprite.getU0());
                float localV = originalSprite.getV0() == originalSprite.getV1() ? 0.0F
                        : (oldV - originalSprite.getV0()) / (originalSprite.getV1() - originalSprite.getV0());
                vertices[uvIndex] = Float.floatToRawIntBits(this.highResolutionSprite.getU(localU));
                vertices[uvIndex + 1] = Float.floatToRawIntBits(this.highResolutionSprite.getV(localV));
            }
            replaced.add(new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(),
                    this.highResolutionSprite, quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return List.copyOf(replaced);
    }
}
