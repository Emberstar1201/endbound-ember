package com.emberstar.endbounember.world.meteor;

import net.minecraft.util.RandomSource;

/** One bounded opportunity per time window, at a different offset in every window. No pending server queue. */
public final class MeteorRhythm {
    private MeteorRhythm() {}
    public static boolean due(long gameTime, int interval, long worldSeed) {
        long window = Math.floorDiv(gameTime, interval);
        var random = RandomSource.create(worldSeed ^ window * 6364136223846793005L);
        return Math.floorMod(gameTime, interval) == random.nextInt(interval);
    }
    public static int waveSize(RandomSource random, int maximum) {
        int minimum = Math.max(1, (maximum + 1) / 2);
        return minimum + random.nextInt(maximum - minimum + 1);
    }
    public static double showerHeading(long worldSeed, long day) {
        return RandomSource.create(worldSeed ^ day * 1442695040888963407L).nextDouble() * Math.PI * 2;
    }
}
