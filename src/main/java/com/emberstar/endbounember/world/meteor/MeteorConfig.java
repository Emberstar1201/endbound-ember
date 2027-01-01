package com.emberstar.endbounember.world.meteor;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Independent from lunar events: all scheduling is server-owned. */
public final class MeteorConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.DoubleValue SHOWER_CHANCE, SPORADIC_CHANCE;
    public static final ModConfigSpec.IntValue COOLDOWN_DAYS, SHOWER_INTERVAL, SPORADIC_INTERVAL, MAX_WAVE_SIZE;
    static {
        var b = new ModConfigSpec.Builder();
        ENABLED = b.comment("Enable visual meteors in clear Overworld nights. No terrain damage or loot.").define("enabled", true);
        SHOWER_CHANCE = b.comment("Independent roll once per night, unaffected by special moons.").defineInRange("showerChance", 0.12, 0, 1);
        COOLDOWN_DAYS = b.defineInRange("minimumDaysBetweenShowers", 3, 1, 10000);
        SHOWER_INTERVAL = b.comment("Average ticks between shower waves, with randomized timing inside each interval. Existing values remain valid.").defineInRange("showerIntervalTicks", 60, 20, 12000);
        MAX_WAVE_SIZE = b.comment("Maximum meteors per wave. Waves contain roughly half to all of this count, staggered over time. Existing configured values are preserved.").defineInRange("maximumMeteorsPerWave", 8, 1, 12);
        SPORADIC_INTERVAL = b.defineInRange("sporadicAttemptIntervalTicks", 600, 20, 12000);
        SPORADIC_CHANCE = b.comment("Chance of a meteor at each ordinary-night attempt.").defineInRange("sporadicChance", 0.35, 0, 1);
        SPEC = b.build();
    }
    private MeteorConfig() {}
}
