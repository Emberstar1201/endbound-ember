package com.emberstar.endbounember.world.lunar;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class LunarConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED, BLOOD_BLOCKS_SLEEP;
    public static final ModConfigSpec.DoubleValue BLOOD_CHANCE, HARVEST_CHANCE, BLUE_CHANCE, SUPER_CHANCE;
    public static final ModConfigSpec.DoubleValue BLOOD_CAP, HARVEST_DROPS, BLUE_XP, BLUE_COST, BLUE_BEACON;
    public static final ModConfigSpec.DoubleValue SUPER_BLOOD_CHANCE, SUPER_HARVEST_CHANCE, SUPER_BLUE_CHANCE;
    public static final ModConfigSpec.DoubleValue SUPER_BLOOD_CAP, SUPER_HARVEST_DROPS, SUPER_BLUE_XP, SUPER_BLUE_COST, SUPER_BLUE_BEACON;
    public static final ModConfigSpec.IntValue NORMAL_GAP, SUPER_GAP;
    static {
        var b = new ModConfigSpec.Builder();
        ENABLED = b.comment("Enable standalone lunar events in the Overworld.").define("enabled", true);
        BLOOD_CHANCE = b.comment("Probabilities use one roll per night. If eligible chances total over 1, they are normalized.")
                .defineInRange("bloodChance", 0.10, 0, 1);
        HARVEST_CHANCE = b.defineInRange("harvestChance", 0.10, 0, 1);
        BLUE_CHANCE = b.defineInRange("blueChance", 0.10, 0, 1);
        SUPER_CHANCE = b.defineInRange("superChance", 0.05, 0, 1);
        SUPER_BLOOD_CHANCE = b.defineInRange("superBloodChance", 0.05, 0, 1);
        SUPER_HARVEST_CHANCE = b.defineInRange("superHarvestChance", 0.05, 0, 1);
        SUPER_BLUE_CHANCE = b.defineInRange("superBlueChance", 0.05, 0, 1);
        NORMAL_GAP = b.comment("Minimum elapsed world days since the last special moon; all ordinary events share this cooldown.")
                .defineInRange("minimumDaysBetweenEvents", 4, 1, 10000);
        SUPER_GAP = b.comment("Super moons require a full moon and this many days since the previous super moon.")
                .defineInRange("minimumDaysBetweenSuperMoons", 20, 1, 10000);
        BLOOD_BLOCKS_SLEEP = b.define("bloodBlocksSleep", true);
        BLOOD_CAP = b.comment("Multiplier for natural monster spawn caps; peaceful difficulty is still respected.")
                .defineInRange("bloodMonsterCapMultiplier", 2.25, 1, 5);
        HARVEST_DROPS = b.comment("Multiplier for items in endbound_ember:lunar_harvest_crops, from mature crop blocks only.")
                .defineInRange("harvestCropMultiplier", 2.0, 1, 8);
        BLUE_XP = b.defineInRange("blueExperienceMultiplier", 2.0, 1, 8);
        BLUE_COST = b.comment("Actual enchantment level consumption and anvil cost. Enchanting requirements, power and lapis are unchanged; rounded up, minimum 1.")
                .defineInRange("blueLevelCostMultiplier", 0.5, 0.1, 1);
        BLUE_BEACON = b.defineInRange("blueBeaconRadiusMultiplier", 1.5, 1, 4);
        SUPER_BLOOD_CAP = b.defineInRange("superBloodMonsterCapMultiplier", 4.5, 1, 8);
        SUPER_HARVEST_DROPS = b.defineInRange("superHarvestCropMultiplier", 4.0, 1, 8);
        SUPER_BLUE_XP = b.defineInRange("superBlueExperienceMultiplier", 4.0, 1, 8);
        SUPER_BLUE_COST = b.defineInRange("superBlueLevelCostMultiplier", 0.25, 0.1, 1);
        SUPER_BLUE_BEACON = b.defineInRange("superBlueBeaconRadiusMultiplier", 2.0, 1, 4);
        SPEC = b.build();
    }
    private LunarConfig() {}
}
