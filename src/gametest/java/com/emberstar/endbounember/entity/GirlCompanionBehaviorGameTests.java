package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class GirlCompanionBehaviorGameTests {
    private static void meal(GameTestHelper helper, EntityType<? extends ZombieGirl> type, ItemStack food) {
        ZombieGirl girl = helper.spawn(type, 30, 2, 30);
        girl.setOwnerUUID(java.util.UUID.randomUUID());
        girl.setNoAi(true);
        girl.setHealth(1);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack ammo = new ItemStack(Items.ARROW, 23);
        girl.setItemSlot(EquipmentSlot.MAINHAND, sword);
        girl.setItemSlot(EquipmentSlot.OFFHAND, ammo);
        girl.setCompanionStack(5, food.copyWithCount(5));
        helper.runAtTickTime(11, () -> {
            helper.assertTrue(girl.isEatingMeal(), "Automatic meal must have a synchronized eating animation");
            helper.assertTrue(girl.getMealAnimationItem().getItem() == food.getItem(), "Animation must show consumed food");
            helper.assertTrue(girl.getCompanionStack(5).getCount() == 4, "Consume exactly one real food");
            helper.assertTrue(girl.getMainHandItem() == sword && girl.getOffhandItem() == ammo && ammo.getCount() == 23,
                    "Food display must not replace weapons or ammunition");
            var loaded = type.create(helper.getLevel());
            var saved = new CompoundTag();
            girl.saveWithoutId(saved);
            loaded.load(saved);
            helper.assertFalse(loaded.isEatingMeal(), "Transient visual food must not become saved inventory");
            helper.assertTrue(loaded.getCompanionStack(5).getCount() == 4 && loaded.getOffhandItem().getCount() == 23,
                    "Save/load during a meal must neither lose nor duplicate items");
        });
        helper.runAtTickTime(21, () -> {
            helper.assertTrue(girl.getCompanionStack(5).getCount() == 4, "Animation must prevent eating again every ten ticks");
            // A newly assigned threat must cancel the pose immediately, even before its next AI tick.
            girl.setNoAi(false);
            girl.setTarget(helper.spawn(EntityType.HUSK, 35, 2, 30));
            helper.assertFalse(girl.isEatingMeal(), "Combat must interrupt eating display");
            helper.succeed();
        });
    }

    @GameTest(template = "girl_combat") public static void zombieMealPreservesEquipment(GameTestHelper helper) {
        meal(helper, ModEntities.ZOMBIE_GIRL.get(), new ItemStack(Items.ROTTEN_FLESH));
    }
    @GameTest(template = "girl_combat") public static void humanMealPreservesEquipment(GameTestHelper helper) {
        meal(helper, ModEntities.HUMAN_GIRL.get(), new ItemStack(Items.BREAD));
    }

    @GameTest(template = "girl_combat")
    public static void ownerFeedingAlsoAnimates(GameTestHelper helper) {
        var girl = helper.spawn(ModEntities.HUMAN_GIRL.get(), 30, 2, 30);
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        girl.setOwnerUUID(owner.getUUID());
        girl.setHealth(girl.getMaxHealth() - 10);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE, 3));
        girl.mobInteract(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(girl.isEatingMeal(), "Owner feeding must animate too");
        helper.assertTrue(owner.getMainHandItem().getCount() == 2, "Feeding must consume exactly one apple");
        helper.assertTrue(girl.getMealAnimationItem().getCount() == 1, "Synced food is only a single-item visual");
        helper.assertTrue(new GirlMealPauseGoal(girl).canUse(), "Meal must pause idle movement");
        girl.setOrderedToSit(true);
        helper.runAtTickTime(40, () -> {
            helper.assertFalse(girl.isEatingMeal(), "Eating must finish after the item's native use duration");
            helper.assertTrue(girl.getMealAnimationItem().isEmpty(), "Expired visual food must be cleared");
            helper.assertTrue(owner.getMainHandItem().getCount() == 2, "Finishing an animation must not consume food again");
            helper.succeed();
        });
    }

    @GameTest(template = "girl_combat")
    public static void followUsesDistanceSpeedAndStandingDistance(GameTestHelper helper) {
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        var girl = new HumanGirl(ModEntities.HUMAN_GIRL.get(), helper.getLevel()) {
            @Override public net.minecraft.world.entity.player.Player getOwnerPlayer() { return owner; }
        };
        var origin = helper.absolutePos(new net.minecraft.core.BlockPos(30, 2, 30));
        girl.setPos(origin.getX(), origin.getY(), origin.getZ());
        girl.setOwnerUUID(owner.getUUID());
        owner.setPos(girl.getX() + 10, girl.getY(), girl.getZ());
        var follow = new TamedFollowOwnerGoal(girl, 1.15D);
        helper.assertTrue(follow.canUse(), "Distant owner must trigger following");
        follow.start();
        follow.tick();
        helper.assertTrue(girl.isSprinting(), "Large gap must show sprinting");
        owner.setPos(girl.getX() + 2, girl.getY(), girl.getZ());
        helper.assertFalse(follow.canContinueToUse(), "Stop outside the owner's collision box");
        follow.stop();
        helper.assertFalse(girl.isSprinting(), "Stopping must clear sprint state");
        helper.assertFalse(follow.canUse(), "Do not restart immediately at the stopping distance");
        owner.setPos(girl.getX() + 3, girl.getY(), girl.getZ());
        helper.assertFalse(follow.canUse(), "Hysteresis must prevent start/stop jitter");
        double near = TamedFollowOwnerGoal.speedForDistance(3, 1.15);
        double mid = TamedFollowOwnerGoal.speedForDistance(6, 1.15);
        double far = TamedFollowOwnerGoal.speedForDistance(10, 1.15);
        helper.assertTrue(near < mid && mid < far, "Approaching the owner must progressively slow movement");
        helper.succeed();
    }
}
