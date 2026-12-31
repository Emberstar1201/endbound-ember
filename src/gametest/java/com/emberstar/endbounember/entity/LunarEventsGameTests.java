package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.lunar.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class LunarEventsGameTests {
    @GameTest(template = "girl_combat")
    public static void coloredSuperMoonsRespectPhaseCooldownAndStorage(GameTestHelper helper) {
        var types = new LunarEventType[]{LunarEventType.SUPER_BLOOD, LunarEventType.SUPER_HARVEST, LunarEventType.SUPER_BLUE};
        double[] rolls = {0.375, 0.425, 0.475};
        for (int i = 0; i < types.length; i++) {
            helper.assertTrue(LunarEvents.choose(40, 0, 0, 0, rolls[i]) == types[i], "Full moon must select the expected super variant");
            helper.assertTrue(LunarEvents.choose(40, 1, 0, 0, rolls[i]) == LunarEventType.NONE, "Super variants require full moons");
            helper.assertTrue(LunarEvents.choose(40, 0, 0, 30, rolls[i]) == LunarEventType.NONE, "All super variants share their cooldown");
            var data = new LunarSavedData();
            data.select(40, types[i]);
            var restored = LunarSavedData.load(data.save(new net.minecraft.nbt.CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            helper.assertTrue(restored.selected == types[i] && restored.lastSuperDay == 40, "Super variant and cooldown must survive restart");
        }
        helper.assertTrue(LunarEventType.SUPER_BLOOD.isBlood() && LunarEventType.SUPER_BLUE.isBlue()
                && LunarEventType.SUPER_HARVEST.isHarvest(), "Variants must inherit the correct event family");
        helper.assertTrue(LunarEvents.discountedCost(12, LunarEventType.SUPER_BLUE) == 3,
                "Super blue costs should be one quarter, not an additional stacked half");
        LunarSpawnContext.MULTIPLIER.set(LunarEventType.SUPER_BLOOD.monsterCapMultiplier());
        try {
            helper.assertTrue(MobCategory.MONSTER.getMaxInstancesPerChunk() == 315, "Super blood moon should use 4.5x monster cap");
            helper.assertTrue(MobCategory.CREATURE.getMaxInstancesPerChunk() == 10, "Animal cap stays unchanged");
        } finally { LunarSpawnContext.MULTIPLIER.remove(); }
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void moonTextureTintPreservesTransparencyAndOrdinaryColors(GameTestHelper helper) {
        var dark = new net.minecraft.world.phys.Vec3(0.001, 0.001, 0.003);
        var redSky = LunarMoonColors.atmosphere(dark, 0xe84646, 1);
        helper.assertTrue(redSky.x > 0.04 && redSky.x > redSky.z * 2,
                "Blood moon atmosphere must remain visible even against the near-black midnight sky");
        var blueSky = LunarMoonColors.atmosphere(dark, 0x55dddd, 1);
        helper.assertTrue(blueSky.z > blueSky.x * 2, "Blue moon midnight sky must retain its blue atmosphere");
        helper.assertTrue(LunarMoonColors.atmosphere(dark, 0xe84646, 0).equals(dark),
                "Atmosphere must return exactly to vanilla when event strength reaches zero");
        int pixel = 0x7f80a0c0;
        helper.assertTrue(LunarMoonColors.tintPixel(pixel, 0xff0000, 0) == pixel,
                "Zero event strength must preserve the resource-pack texture exactly");
        helper.assertTrue(LunarMoonColors.tintPixel(pixel, 0xffffff, 1) == pixel,
                "White super moons must preserve every original channel");
        int red = LunarMoonColors.tintPixel(pixel, 0xff0000, 1);
        helper.assertTrue(red == 0x7f0000c0, "Only the moon RGB channels should change; ABGR alpha must survive");
        helper.assertTrue((LunarMoonColors.tintPixel(0x00808080, 0x55dddd, 1) >>> 24) == 0,
                "Transparent moon-atlas backgrounds must stay transparent");
        helper.assertTrue((LunarMoonColors.tintPixel(0xffffffff, 0xffd46a, 0.5F) >>> 24) == 255,
                "Night transitions must preserve opaque moon pixels");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void lunarSelectionHonorsCooldownAndPhase(GameTestHelper helper) {
        helper.assertTrue(LunarEvents.choose(10, 0, 9, -100, 0) == LunarEventType.NONE, "Shared cooldown must block all natural events");
        helper.assertTrue(LunarEvents.choose(30, 0, 0, 0, 0) == LunarEventType.BLOOD, "Eligible blood moon");
        helper.assertTrue(LunarEvents.choose(30, 0, 0, 0, 0.15) == LunarEventType.HARVEST, "Eligible harvest moon");
        helper.assertTrue(LunarEvents.choose(30, 0, 0, 0, 0.25) == LunarEventType.BLUE, "Eligible blue moon");
        helper.assertTrue(LunarEvents.choose(30, 0, 0, 0, 0.325) == LunarEventType.SUPER, "Super moon must be possible on a full moon");
        helper.assertTrue(LunarEvents.choose(30, 1, 0, 0, 0.325) == LunarEventType.NONE, "Other moon phases must exclude super moons");
        helper.assertTrue(LunarEvents.choose(30, 0, 0, 20, 0.325) == LunarEventType.NONE, "Super moon has its own longer cooldown");
        helper.assertTrue(LunarEvents.choose(30, 0, 0, 0, 0.9) == LunarEventType.NONE, "Most eligible nights stay ordinary");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void lunarStoragePreservesOneDrawAndTimeBoundaries(GameTestHelper helper) {
        var data = new LunarSavedData();
        data.select(25, LunarEventType.BLUE);
        var loaded = LunarSavedData.load(data.save(new net.minecraft.nbt.CompoundTag(), helper.getLevel().registryAccess()),
                helper.getLevel().registryAccess());
        helper.assertTrue(loaded.selected == LunarEventType.BLUE && loaded.eventDay == 25 && loaded.rolledDay == 25,
                "Restart must preserve the same selected moon and day");
        loaded.select(20, LunarEventType.NONE);
        helper.assertTrue(loaded.rolledDay == 25, "Moving time backwards must preserve the last processed day");
        helper.assertFalse(LunarEvents.isNight(11999), "No event before sunset");
        helper.assertTrue(LunarEvents.isNight(12000) && LunarEvents.isNight(23999), "Event lasts through the night");
        helper.assertFalse(LunarEvents.isNight(24000), "Event must stop at sunrise");
        helper.succeed();
    }

    @GameTest(template = "girl_combat", batch = "lunar_effects")
    public static void lunarEffectsAreScopedAndCropRewardsAreSafe(GameTestHelper helper) {
        var level = helper.getLevel();
        long originalTime = level.getDayTime();
        var data = LunarSavedData.get(level);
        long originalRolled = data.rolledDay, originalDay = data.eventDay;
        long originalSpecial = data.lastSpecialDay, originalSuper = data.lastSuperDay;
        var originalType = data.selected;
        try {
            level.setDayTime(13000);
            data.select(0, LunarEventType.BLUE);
            helper.assertTrue(LunarEvents.current(level) == LunarEventType.BLUE, "Blue moon should be active at night");
            var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            data.select(0, LunarEventType.NONE);
            var anvil = new net.minecraft.world.inventory.AnvilMenu(1, player.getInventory());
            var damagedSword = new ItemStack(Items.DIAMOND_SWORD);
            damagedSword.setDamageValue(1200);
            anvil.getSlot(0).set(damagedSword);
            anvil.getSlot(1).set(new ItemStack(Items.DIAMOND, 4));
            anvil.createResult();
            int ordinaryCost = anvil.getCost();
            helper.assertTrue(ordinaryCost > 1 && !anvil.getSlot(2).getItem().isEmpty(), "Repair fixture must have a valid paid output");
            data.select(0, LunarEventType.BLUE);
            anvil.createResult();
            helper.assertTrue(anvil.getCost() == LunarEvents.discountedCost(ordinaryCost), "Blue moon must discount anvil output cost");
            anvil.createResult();
            helper.assertTrue(anvil.getCost() == LunarEvents.discountedCost(ordinaryCost), "Recomputing an anvil must not repeatedly halve the fee");
            data.select(0, LunarEventType.NONE);
            anvil.createResult();
            helper.assertTrue(anvil.getCost() == ordinaryCost, "Anvil fees must restore after the blue moon");
            data.select(0, LunarEventType.BLUE);
            var xp = new PlayerXpEvent.XpChange(player, 7);
            LunarEvents.experience(xp);
            helper.assertTrue(xp.getAmount() == 14, "Blue moon should double positive experience");
            data.select(0, LunarEventType.SUPER_BLUE);
            var superXp = new PlayerXpEvent.XpChange(player, 7);
            LunarEvents.experience(superXp);
            helper.assertTrue(superXp.getAmount() == 28, "Super blue should quadruple XP without stacking the ordinary bonus");
            anvil.createResult();
            helper.assertTrue(anvil.getCost() == LunarEvents.discountedCost(ordinaryCost, LunarEventType.SUPER_BLUE),
                    "Actual anvil result should use super blue fees");
            var loss = new PlayerXpEvent.XpChange(player, -7);
            LunarEvents.experience(loss);
            helper.assertTrue(loss.getAmount() == -7, "Experience deductions must not be multiplied");
            helper.assertTrue(LunarEvents.discountedCost(3) == 2 && LunarEvents.discountedCost(1) == 1
                    && LunarEvents.discountedCost(0) == 0, "Fees round up without making paid actions free");
            data.select(0, LunarEventType.HARVEST);
            var pos = helper.absolutePos(new BlockPos(30, 2, 30));
            var produce = new java.util.ArrayList<ItemEntity>();
            produce.add(new ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(Items.WHEAT, 2)));
            produce.add(new ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(Items.WHEAT_SEEDS, 3)));
            var mature = new BlockDropsEvent(level, pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7),
                    null, produce, player, ItemStack.EMPTY);
            LunarEvents.harvest(mature);
            helper.assertTrue(produce.stream().filter(e -> e.getItem().is(Items.WHEAT)).mapToInt(e -> e.getItem().getCount()).sum() == 4,
                    "Mature crop produce doubles exactly once");
            helper.assertTrue(produce.stream().filter(e -> e.getItem().is(Items.WHEAT_SEEDS)).mapToInt(e -> e.getItem().getCount()).sum() == 3,
                    "Seeds must retain original loot count");
            data.select(0, LunarEventType.SUPER_HARVEST);
            var superDrops = new java.util.ArrayList<ItemEntity>();
            superDrops.add(new ItemEntity(level, 0, 0, 0, new ItemStack(Items.WHEAT, 2)));
            LunarEvents.harvest(new BlockDropsEvent(level, pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7),
                    null, superDrops, player, ItemStack.EMPTY));
            helper.assertTrue(superDrops.stream().mapToInt(e -> e.getItem().getCount()).sum() == 8,
                    "Super harvest yields 4x mature produce without stacking another harvest event");
            var immatureDrops = new java.util.ArrayList<ItemEntity>();
            immatureDrops.add(new ItemEntity(level, 0, 0, 0, new ItemStack(Items.CARROT, 1)));
            LunarEvents.harvest(new BlockDropsEvent(level, pos, Blocks.CARROTS.defaultBlockState(), null, immatureDrops, player, ItemStack.EMPTY));
            helper.assertTrue(immatureDrops.size() == 1 && immatureDrops.getFirst().getItem().getCount() == 1,
                    "Replanting immature crops must not farm bonus items");
            LunarSpawnContext.MULTIPLIER.set(2.25);
            helper.assertTrue(MobCategory.MONSTER.getMaxInstancesPerChunk() == 158, "Blood moon must scale natural monster cap");
            helper.assertTrue(MobCategory.CREATURE.getMaxInstancesPerChunk() == 10, "Animal caps must not change");
            LunarSpawnContext.MULTIPLIER.set(1.0);
            helper.assertTrue(MobCategory.MONSTER.getMaxInstancesPerChunk() == 70, "Monster cap must restore outside its spawn scope");
            level.setDayTime(24000);
            helper.assertTrue(LunarEvents.current(level) == LunarEventType.NONE, "Sunrise invalidates the event even before scheduler tick");
            level.setDayTime(37000);
            helper.assertTrue(LunarEvents.current(level) == LunarEventType.NONE, "Yesterday's event cannot leak into another night");
        } finally {
            LunarSpawnContext.MULTIPLIER.remove();
            level.setDayTime(originalTime);
            data.rolledDay = originalRolled; data.eventDay = originalDay;
            data.lastSpecialDay = originalSpecial; data.lastSuperDay = originalSuper;
            data.selected = originalType; data.setDirty();
        }
        helper.succeed();
    }
}
