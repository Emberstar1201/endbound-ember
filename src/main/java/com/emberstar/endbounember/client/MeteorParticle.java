package com.emberstar.endbounember.client;

import com.emberstar.endbounember.compat.IrisCompat;
import com.emberstar.endbounember.world.meteor.MeteorAppearance;
import com.emberstar.endbounember.world.meteor.MeteorEvents;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Original layered particle geometry; reference designs and licenses are recorded in THIRD-PARTY-NOTICES.md. */
public final class MeteorParticle extends TextureSheetParticle {
    private final Vec3 origin, baseVelocity;
    private final TextureAtlasSprite headSprite;
    private MeteorAppearance appearance;
    private Vec3 velocity;
    private long startsAt;

    private MeteorParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
        super(level, x, y, z);
        origin = new Vec3(x, y, z);
        baseVelocity = new Vec3(vx, vy, vz);
        hasPhysics = false;
        setSprite(sprites.get(0, 1));
        headSprite = sprites.get(1, 1);
        configure(level.random.nextLong(), level.getGameTime());
    }
    public void configure(long seed, long startsAt) {
        this.startsAt = startsAt;
        appearance = MeteorAppearance.fromSeed(seed);
        velocity = baseVelocity.scale(appearance.speed());
        lifetime = appearance.lifetime();
        updatePosition();
    }
    private void updatePosition() {
        age = (int) Math.min(lifetime, Math.max(0, level.getGameTime() - startsAt));
        Vec3 pos = origin.add(velocity.scale(Math.min(age, appearance.flightTicks())));
        setPos(pos.x, pos.y, pos.z);
    }
    @Override public void tick() {
        xo = x; yo = y; zo = z;
        if (level.getGameTime() - startsAt >= lifetime || level.isRaining() || !MeteorVisualConfig.ENABLED.get()
                || !MeteorEvents.isNight(level.getDayTime())) { remove(); return; }
        updatePosition();
    }
    @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(float partialTick) { return getBoundingBox().inflate(22); }
    @Override protected int getLightColor(float partialTick) { return 0xF000F0; }

    @Override public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        if (IrisCompat.isRenderingShadowPass()) return;
        float t = level.getGameTime() - startsAt + partialTick;
        if (t < 0 || t >= lifetime) return;
        Vec3 head = origin.add(velocity.scale(Math.min(t, appearance.flightTicks()))).subtract(camera.getPosition());
        if (head.y < 8) return;
        float reveal = Mth.clamp(t / 4, 0, 1);
        float trailFade = reveal * Mth.clamp((lifetime - t) / appearance.afterglowTicks(), 0, 1);
        float headFade = reveal * Mth.clamp((appearance.flightTicks() - t) / 4, 0, 1);
        float length = Math.min(appearance.length(), t * (float) velocity.length() * 1.1F);
        ribbon(buffer, head, velocity, length, appearance.width(), trailFade,
                appearance.red(), appearance.green(), appearance.blue());
        // Narrow opaque core survives temporal transparency used by shader packs.
        ribbon(buffer, head.subtract(head.normalize().scale(0.01)), velocity, length * 0.82F,
                appearance.width() * 0.30F, trailFade, 0.98F, 0.98F, 1.0F);
        flare(buffer, camera, head, appearance.headSize(), headFade, 1, 0.97F, 0.88F);

        if (appearance.kind() == MeteorAppearance.FIREBALL && t > appearance.flightTicks() * 0.42F) {
            float splitAge = t - appearance.flightTicks() * 0.42F;
            Vec3 across = velocity.cross(new Vec3(0, 1, 0)).normalize();
            for (int i = 0; i < 2; i++) {
                double sign = i == 0 ? -1 : 1;
                Vec3 splitVelocity = velocity.add(across.scale(sign * 0.045)).add(0, -0.015 * (i + 1), 0);
                Vec3 fragment = head.subtract(velocity.scale(2 + i)).add(across.scale(sign * splitAge * 0.045))
                        .add(0, -splitAge * 0.015 * (i + 1), 0);
                float splitFade = headFade * Mth.clamp(splitAge / 3, 0, 1);
                ribbon(buffer, fragment, splitVelocity, Math.min(3, splitAge * 0.4F), appearance.width() * 0.25F,
                        splitFade, 1, 0.68F, 0.3F);
                flare(buffer, camera, fragment, appearance.headSize() * 0.4F, splitFade, 1, 0.85F, 0.5F);
            }
        }
    }
    private void ribbon(VertexConsumer b, Vec3 head, Vec3 direction, float length, float width, float alpha,
                        float r, float g, float blue) {
        if (alpha <= 0 || length <= 0) return;
        Vec3 tail = head.subtract(direction.normalize().scale(length));
        Vec3 side = direction.cross(head).normalize().scale(width);
        vertex(b, head.subtract(side), getU1(), getV1(), r, g, blue, alpha);
        vertex(b, head.add(side), getU1(), getV0(), r, g, blue, alpha);
        vertex(b, tail.add(side.scale(0.06)), getU0(), getV0(), r, g, blue, alpha);
        vertex(b, tail.subtract(side.scale(0.06)), getU0(), getV1(), r, g, blue, alpha);
    }
    private void flare(VertexConsumer b, Camera camera, Vec3 center, float size, float alpha, float r, float g, float blue) {
        if (alpha <= 0) return;
        Vec3 front = center.subtract(center.normalize().scale(0.03));
        float[] xs = {1, 1, -1, -1}, ys = {-1, 1, 1, -1};
        for (int i = 0; i < 4; i++) {
            var corner = new Vector3f(xs[i], ys[i], 0).rotate(camera.rotation()).mul(size);
            vertex(b, front.add(corner.x, corner.y, corner.z), xs[i] > 0 ? headSprite.getU1() : headSprite.getU0(),
                    ys[i] > 0 ? headSprite.getV0() : headSprite.getV1(), r, g, blue, alpha);
        }
    }
    private void vertex(VertexConsumer b, Vec3 p, float u, float v, float r, float g, float blue, float opacity) {
        b.addVertex((float)p.x, (float)p.y, (float)p.z).setUv(u, v)
                .setColor(r, g, blue, opacity).setLight(0xF000F0);
    }
    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new MeteorParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }
}
