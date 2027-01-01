package com.emberstar.endbounember.world.meteor;

import net.minecraft.util.RandomSource;

/** Seeded on the server, reconstructed identically by every observer. No client-local random appearance. */
public record MeteorAppearance(int kind, int flightTicks, int afterglowTicks, double speed,
                               float width, float length, float headSize, float red, float green, float blue) {
    public static final int SWIFT = 0, LONG = 1, FIREBALL = 2;

    public static MeteorAppearance fromSeed(long seed) {
        var random = RandomSource.create(seed);
        double selection = random.nextDouble();
        int kind = selection < 0.65 ? SWIFT : selection < 0.93 ? LONG : FIREBALL;
        float size = 0.82F + random.nextFloat() * 0.36F;
        return switch (kind) {
            // 延长飞行但适当降速，避免轨迹延伸到低视距雾区；余辉复用同一条带，不产生拖尾粒子。
            case SWIFT -> new MeteorAppearance(kind, 40 + random.nextInt(13), 10,
                    0.75 + random.nextDouble() * 0.25, 0.32F * size, (4.5F + random.nextFloat() * 2) * size,
                    0.16F * size, 0.88F, 0.94F, 1.0F);
            case LONG -> new MeteorAppearance(kind, 64 + random.nextInt(17), 20,
                    0.45 + random.nextDouble() * 0.18, 0.48F * size, (11 + random.nextFloat() * 3) * size,
                    0.22F * size, 0.58F, 0.83F, 1.0F);
            default -> new MeteorAppearance(kind, 54 + random.nextInt(15), 16,
                    0.58 + random.nextDouble() * 0.22, 0.70F * size, (9 + random.nextFloat() * 3) * size,
                    0.34F * size, 1.0F, 0.76F, 0.42F);
        };
    }
    public int lifetime() { return flightTicks + afterglowTicks; }
}
