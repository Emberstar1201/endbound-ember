package com.emberstar.endbounember.client;

import com.emberstar.endbounember.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

/**
 * 火焰粒子提供器：根据客户端配置在 16×16 与 64×64 贴图之间切换。
 * <p>低分辨率贴图由粒子 JSON 提供；高分辨率贴图直接按资源路径从粒子图集取。
 * 粒子图集由 ParticleEngine 内部创建并注册到 TextureManager，
 * 不能用 Minecraft#getTextureAtlas（那里的 AtlasSet 不包含粒子图集）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class FlameParticleProvider implements ParticleProvider<SimpleParticleType> {
    private final SpriteSet lowResolution;
    private final ResourceLocation highResolutionTexture;

    public FlameParticleProvider(SpriteSet lowResolution, ResourceLocation highResolutionTexture) {
        this.lowResolution = lowResolution;
        this.highResolutionTexture = highResolutionTexture;
    }

    @Nullable
    @Override
    public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed) {
        // FlameParticle 的构造器是 protected，跨包只能通过子类创建。
        FlameParticle particle = new ConfigFlameParticle(level, x, y, z, xSpeed, ySpeed, zSpeed);
        // 每次生成粒子时读取配置，改动开关后新粒子立即使用新贴图。
        particle.pickSprite(this.resolveSpriteSet());
        return particle;
    }

    /** 高分辨率贴图不可用时退回粒子 JSON 提供的低分辨率贴图，避免出现紫黑方块。 */
    private SpriteSet resolveSpriteSet() {
        if (Config.HIGH_RESOLUTION_FLAME_PARTICLES.get()) {
            // 两参数版本不会像单参数版本那样为缺失路径新建贴图，避免覆盖粒子图集。
            if (Minecraft.getInstance().getTextureManager()
                    .getTexture(TextureAtlas.LOCATION_PARTICLES, null) instanceof TextureAtlas atlas) {
                TextureAtlasSprite sprite = atlas.getSprite(this.highResolutionTexture);
                if (sprite != null) {
                    return new SingleSpriteSet(sprite);
                }
            }
        }
        return this.lowResolution;
    }

    private static final class ConfigFlameParticle extends FlameParticle {
        private ConfigFlameParticle(ClientLevel level, double x, double y, double z,
                double xSpeed, double ySpeed, double zSpeed) {
            super(level, x, y, z, xSpeed, ySpeed, zSpeed);
        }
    }

    /** 只有一张贴图时不必再查图集。 */
    private record SingleSpriteSet(TextureAtlasSprite sprite) implements SpriteSet {
        @Override
        public TextureAtlasSprite get(int age, int lifetime) {
            return this.sprite;
        }

        @Override
        public TextureAtlasSprite get(RandomSource random) {
            return this.sprite;
        }
    }
}
