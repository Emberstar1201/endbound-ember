package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.meteor.*;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class MeteorGameTests {
    @GameTest(template = "girl_combat")
    public static void meteorVariationsAreSynchronizedAndBounded(GameTestHelper h) {
        var random = net.minecraft.util.RandomSource.create(7301);
        int[] kinds = new int[3];
        var appearances = new java.util.HashSet<MeteorAppearance>();
        for (int i = 0; i < 1000; i++) {
            long seed = random.nextLong();
            var appearance = MeteorAppearance.fromSeed(seed);
            h.assertTrue(appearance.equals(MeteorAppearance.fromSeed(seed)), "Observers must reconstruct exactly the same appearance");
            h.assertTrue(appearance.lifetime() < 80 && appearance.length() < 20 && appearance.width() < 1,
                    "Lifetime and geometry remain bounded even for rare fireballs");
            kinds[appearance.kind()]++;
            appearances.add(appearance);
            h.assertTrue(MeteorRhythm.waveSize(random, 1) == 1, "Single-meteor performance setting must cap waves");
        }
        h.assertTrue(kinds[0] > kinds[1] && kinds[1] > kinds[2] && kinds[2] > 0,
                "Short streaks dominate, long trails are less common, fireballs remain rare");
        h.assertTrue(appearances.size() > 900, "Variation also exists inside each type");
        var offsets = new java.util.HashSet<Integer>();
        for (int window = 0; window < 20; window++) {
            int count = 0;
            for (int tick = 0; tick < 60; tick++) if (MeteorRhythm.due(window * 60L + tick, 60, 891)) {
                count++;
                offsets.add(tick);
            }
            h.assertTrue(count == 1, "Each window has exactly one bounded wave opportunity");
        }
        h.assertTrue(offsets.size() > 5, "Shower opportunities must not fall at the same offset every time");
        h.succeed();
    }
    @GameTest(template = "girl_combat")
    public static void meteorPacketsPreserveAppearanceAndDelayedStart(GameTestHelper h) {
        var packet = new com.emberstar.endbounember.network.MeteorPayload(12.5, 184, -39.25, 0.5, -0.1, 0.2, Long.MIN_VALUE + 31, 120045);
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            com.emberstar.endbounember.network.MeteorPayload.CODEC.encode(buffer, packet);
            h.assertTrue(com.emberstar.endbounember.network.MeteorPayload.CODEC.decode(buffer).equals(packet),
                    "Position, velocity, seed and delayed start must survive transmission exactly");
        } finally { buffer.release(); }
        h.succeed();
    }
    @GameTest(template = "girl_combat")
    public static void meteorScheduleSurvivesReloadAndTimeReversal(GameTestHelper h) {
        var data = new MeteorSavedData();
        h.assertTrue(data.roll(0, 1, 3, 0), "First eligible night may be a shower");
        var restored = MeteorSavedData.load(data.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(!restored.roll(0, 1, 3, 0), "Reload cannot roll the same night again");
        h.assertTrue(!restored.roll(-1, 1, 3, 0), "Backward time cannot roll again");
        h.assertTrue(!restored.roll(1, 1, 3, 0), "Cooldown blocks the next night");
        h.assertTrue(restored.roll(3, 1, 3, 0), "Cooldown expires at its boundary");
        restored.select(3, false);
        h.assertTrue(!restored.roll(3, 1, 3, 0) && restored.showerDay == -1, "Ending a shower prevents a reroll that night");
        h.assertTrue(!restored.roll(6, 0, 3, 0), "Zero chance disables natural showers");
        h.succeed();
    }
    @GameTest(template = "girl_combat")
    public static void meteorsHaveIndependentNightWindow(GameTestHelper h) {
        h.assertTrue(!MeteorEvents.isNight(12999) && MeteorEvents.isNight(13000), "Start at full night");
        h.assertTrue(MeteorEvents.isNight(22999) && !MeteorEvents.isNight(23000), "End before dawn");
        h.assertTrue(MeteorEvents.isNight(37000) && !MeteorEvents.isNight(0), "Day wrapping must preserve night window");
        var empty = MeteorSavedData.load(new CompoundTag(), h.getLevel().registryAccess());
        h.assertTrue(empty.showerDay == -1 && empty.roll(0, 1, 3, 0), "Missing saved fields retain safe defaults");
        h.succeed();
    }
}
