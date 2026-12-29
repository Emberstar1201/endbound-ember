package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.TaczCompat;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.item.IAmmo;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.init.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 运行 .\gradlew.bat runGameTestServer -PgirlCombatTests --offline。 */
@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class GirlCombatGameTests {
    private GirlCombatGameTests() {}

    private static ZombieGirl girl(GameTestHelper helper, EntityType<? extends ZombieGirl> type) {
        // GameTest 模板从结构方块上方一格开始，模板地板对应 helper 的 y=1。
        ZombieGirl girl = helper.spawn(type, 30, 2, 30);
        // 测试服务端没有在线玩家，驯服标记防止独立补刷器按“96 格内无玩家”清理测试实体。
        girl.setOwnerUUID(java.util.UUID.randomUUID());
        girl.setHealth(girl.getMaxHealth());
        return girl;
    }

    private static <T extends Mob> T enemy(GameTestHelper helper, EntityType<T> type, int x, int z) {
        T target = helper.spawn(type, x, 2, z);
        target.setNoAi(true);
        if (target instanceof ZombieGirl girl) girl.setOwnerUUID(java.util.UUID.randomUUID());
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        target.setHealth(500);
        return target;
    }

    private static void nearestVisible(GameTestHelper helper, EntityType<? extends ZombieGirl> type) {
        ZombieGirl girl = girl(helper, type);
        girl.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        girl.setCompanionStack(0, new ItemStack(Items.ARROW, 64));
        var cow = enemy(helper, EntityType.COW, 31, 30);
        var close = enemy(helper, EntityType.SPIDER, 34, 30);
        var far = enemy(helper, EntityType.HUSK, 40, 30);
        helper.runAtTickTime(15, () -> {
            helper.assertTrue(girl.getTarget() == close, "Must choose nearest hostile. Actual=" + girl.getTarget()
                    + " fight=" + GirlCombatRules.canFight(girl) + " hostileAlive=" + close.isAlive()
                    + " canAttack=" + girl.canAttack(close) + " visible=" + GirlCombatRules.canSee(girl, close)
                    + " range=" + GirlCombatRules.withinCombatArea(girl, close) + " pos=" + girl.position()
                    + " targetPos=" + close.position() + " eyes=" + girl.getEyePosition() + "/" + close.getEyePosition()
                    + " eyeBlock=" + girl.level().getBlockState(BlockPos.containing(girl.getEyePosition())));
            close.discard();
        });
        helper.runAtTickTime(35, () -> {
            helper.assertTrue(girl.getTarget() == far, "Must acquire the next hostile after the first target is removed");
            helper.assertTrue(cow.getHealth() == 500, "Neutral cow must remain unharmed");
            helper.succeed();
        });
    }

    @GameTest(template = "girl_combat", timeoutTicks = 60)
    public static void zombieChoosesNearestHostile(GameTestHelper helper) { nearestVisible(helper, ModEntities.ZOMBIE_GIRL.get()); }

    @GameTest(template = "girl_combat", timeoutTicks = 60)
    public static void drownedChoosesNearestHostile(GameTestHelper helper) { nearestVisible(helper, ModEntities.DROWNED_GIRL.get()); }

    @GameTest(template = "girl_combat", timeoutTicks = 60)
    public static void humanChoosesNearestHostile(GameTestHelper helper) { nearestVisible(helper, ModEntities.HUMAN_GIRL.get()); }

    @GameTest(template = "girl_combat", timeoutTicks = 80)
    public static void visibilityAndStayOrder(GameTestHelper helper) {
        ZombieGirl girl = girl(helper, ModEntities.HUMAN_GIRL.get());
        var target = enemy(helper, EntityType.HUSK, 36, 30);
        for (int z = 25; z <= 35; z++) for (int y = 1; y <= 5; y++) helper.setBlock(33, y, z, Blocks.STONE);
        girl.setOrderedToSit(true);
        helper.runAtTickTime(10, () -> {
            helper.assertTrue(girl.getTarget() == null, "Stay order must suppress target acquisition");
            girl.setOrderedToSit(false);
        });
        helper.runAtTickTime(25, () -> {
            helper.assertTrue(girl.getTarget() == null, "Must not acquire a target through a solid wall");
            for (int z = 25; z <= 35; z++) for (int y = 1; y <= 5; y++) helper.setBlock(33, y, z, Blocks.AIR);
        });
        helper.runAtTickTime(45, () -> {
            helper.assertTrue(girl.getTarget() == target, "Must acquire the target after line of sight opens");
            girl.setOrderedToSit(true);
        });
        helper.runAtTickTime(50, () -> {
            helper.assertTrue(girl.getTarget() == null && !girl.isUsingItem(), "Stay order must stop an active attack");
            helper.succeed();
        });
    }

    @GameTest(template = "girl_combat", timeoutTicks = 30)
    public static void protectsPetsNpcsAndGirls(GameTestHelper helper) {
        ZombieGirl girl = girl(helper, ModEntities.ZOMBIE_GIRL.get());
        for (Mob friend : new Mob[] {
                enemy(helper, EntityType.WOLF, 31, 30), enemy(helper, EntityType.VILLAGER, 32, 30),
                enemy(helper, ModEntities.HUMAN_GIRL.get(), 33, 30)}) {
            girl.setLastHurtByMob(friend);
            girl.assistAgainst(friend);
            helper.assertFalse(girl.canAttack(friend), "Pets, NPCs and girls must stay protected even when retaliating");
            helper.assertTrue(girl.getTarget() == null, "Protected entity must not become an assigned target");
        }
        var cow = enemy(helper, EntityType.COW, 34, 30);
        helper.assertFalse(girl.canAttack(cow), "Neutral cow must not be attacked proactively");
        girl.setLastHurtByMob(cow);
        helper.assertTrue(girl.canAttack(cow), "Neutral aggressor must allow self-defense");
        helper.succeed();
    }

    @GameTest(template = "girl_combat", timeoutTicks = 110)
    public static void releasesTargetAfterLosingSight(GameTestHelper helper) {
        ZombieGirl girl = girl(helper, ModEntities.HUMAN_GIRL.get());
        girl.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        var target = enemy(helper, EntityType.HUSK, 39, 30);
        helper.runAtTickTime(15, () -> {
            helper.assertTrue(girl.getTarget() == target, "Must acquire visible enemy before the wall is placed");
            for (int z = 0; z < 64; z++) for (int y = 2; y <= 5; y++) helper.setBlock(34, y, z, Blocks.STONE);
        });
        helper.runAtTickTime(90, () -> {
            helper.assertTrue(girl.getTarget() == null, "Must release enemy after prolonged loss of sight");
            helper.succeed();
        });
    }

    @GameTest(template = "girl_combat", timeoutTicks = 120)
    public static void switchesToSwordAndBackWhenAmmoReturns(GameTestHelper helper) {
        ZombieGirl girl = girl(helper, ModEntities.HUMAN_GIRL.get());
        girl.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        girl.setCompanionStack(0, new ItemStack(Items.IRON_SWORD));
        enemy(helper, EntityType.HUSK, 40, 30);
        helper.runAtTickTime(15, () -> {
            helper.assertTrue(girl.getMainHandItem().is(Items.IRON_SWORD), "Empty ranged weapon must fall back to the stored sword");
            girl.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.ARROW, 8));
        });
        helper.runAtTickTime(35, () -> {
            helper.assertTrue(girl.getMainHandItem().is(Items.BOW), "Offhand ammo must restore the original ranged weapon");
            helper.succeed();
        });
    }

    @GameTest(template = "girl_combat", timeoutTicks = 150)
    public static void meleePursuesAndAttacks(GameTestHelper helper) {
        ZombieGirl girl = girl(helper, ModEntities.HUMAN_GIRL.get());
        girl.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        var target = enemy(helper, EntityType.HUSK, 40, 30);
        helper.succeedWhen(() -> helper.assertTrue(target.getHealth() < 500, "Melee girl must navigate into range and damage the enemy"));
    }

    @GameTest(template = "girl_combat", timeoutTicks = 160)
    public static void drownedThrowsTrident(GameTestHelper helper) {
        ZombieGirl girl = girl(helper, ModEntities.DROWNED_GIRL.get());
        girl.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
        var target = enemy(helper, EntityType.HUSK, 39, 30);
        helper.succeedWhen(() -> helper.assertTrue(target.getHealth() < 500, "Drowned girl must throw her trident at the target"));
    }

    @GameTest(template = "girl_combat", timeoutTicks = 60)
    public static void assistsOwnerAndStopsAtOwnerBoundary(GameTestHelper helper) {
        var owner = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        ZombieGirl girl = new HumanGirl(ModEntities.HUMAN_GIRL.get(), helper.getLevel()) {
            @Override public net.minecraft.world.entity.player.Player getOwnerPlayer() { return owner; }
        };
        var origin = helper.absoluteVec(new net.minecraft.world.phys.Vec3(30, 2, 29));
        owner.moveTo(origin.x, origin.y, origin.z);
        girl.moveTo(origin.x, origin.y, origin.z + 1);
        helper.getLevel().addFreshEntity(girl);
        girl.setOwnerUUID(owner.getUUID());
        var cow = enemy(helper, EntityType.COW, 35, 30);
        helper.assertFalse(girl.canAttack(owner), "Owner must never be a valid target");
        owner.setLastHurtMob(cow);
        helper.assertTrue(girl.canAttack(cow), "Owner's neutral target must be a valid assist target");
        helper.runAtTickTime(15, () -> {
            helper.assertTrue(girl.getTarget() == cow, "Must acquire the owner's attacked neutral target");
            owner.setLastHurtMob(null);
            helper.assertFalse(girl.canAttack(cow), "Neutral target must stop being eligible when owner's combat record changes");
        });
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(girl.getTarget() == null, "Must release a neutral target after assist eligibility ends");
            var far = enemy(helper, EntityType.HUSK, 69, 30);
            helper.assertFalse(GirlCombatRules.withinCombatArea(girl, far), "Must respect the owner's combat boundary");
            // 此目标在测试结构边界外，必须主动移除，避免进入相邻测试的索敌范围。
            far.discard();
            owner.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "girl_combat", timeoutTicks = 200)
    public static void crossbowLoadsLastArrowAndFires(GameTestHelper helper) {
        ZombieGirl girl = girl(helper, ModEntities.HUMAN_GIRL.get());
        girl.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        girl.setCompanionStack(0, new ItemStack(Items.ARROW));
        var target = enemy(helper, EntityType.HUSK, 38, 30);
        helper.succeedWhen(() -> {
            helper.assertTrue(target.getHealth() < 500, "Unloaded crossbow must load and shoot its last reserve arrow");
            helper.assertTrue(girl.countUsableAmmo(girl.getMainHandItem()) == 0, "Crossbow must consume one arrow exactly once");
        });
    }

    @GameTest(template = "girl_combat", timeoutTicks = 220)
    public static void bowDoesNotShootThroughFriendlyGirl(GameTestHelper helper) {
        ZombieGirl girl = girl(helper, ModEntities.ZOMBIE_GIRL.get());
        girl.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        girl.setCompanionStack(0, new ItemStack(Items.ARROW, 16));
        ZombieGirl friend = enemy(helper, ModEntities.HUMAN_GIRL.get(), 34, 30);
        var target = enemy(helper, EntityType.HUSK, 39, 30);
        girl.setTarget(target);
        helper.succeedWhen(() -> {
            helper.assertTrue(target.getHealth() < 500, "Bow must move and shoot. pos=" + girl.position()
                    + " target=" + girl.getTarget() + " blocker=" + GirlCombatRules.firstShotBlocker(girl, target)
                    + " ammo=" + girl.countUsableAmmo(girl.getMainHandItem()) + " using=" + girl.getTicksUsingItem()
                    + " path=" + girl.getNavigation().isInProgress());
            helper.assertTrue(friend.getHealth() == 500, "Friendly blocker must remain unharmed");
        });
    }

    @GameTest(template = "girl_combat", timeoutTicks = 2400)
    public static void gunReloadsFromOffhandAndKeepsFiring(GameTestHelper helper) {
        ZombieGirl girl = girl(helper, ModEntities.HUMAN_GIRL.get());
        ItemStack gun = GunItemBuilder.create().setId(ResourceLocation.parse("tacz:glock_17"))
                .setFireMode(FireMode.SEMI).setAmmoCount(1).build();
        helper.assertFalse(gun.isEmpty(), "Default TaCZ Glock must be available");
        girl.setItemSlot(EquipmentSlot.MAINHAND, gun);
        ItemStack ammo = new ItemStack(ModItems.AMMO.get(), 60);
        ((IAmmo) ammo.getItem()).setAmmoId(ammo, ResourceLocation.parse("tacz:9mm"));
        girl.setItemSlot(EquipmentSlot.OFFHAND, ammo);
        var target = enemy(helper, EntityType.HUSK, 39, 30);
        int total = TaczCompat.getGunTotalAmmo(girl, gun);
        helper.onEachTick(() -> {
            if (girl.tickCount % 500 == 0) {
                var data = IGunOperator.fromLivingEntity(girl).getDataHolder();
                EndboundEmber.LOGGER.info("Gun regression tick={} ammo={} aim={} reload={} shootCD={} visible={} blocker={}",
                        girl.tickCount, TaczCompat.getGunTotalAmmo(girl, gun), data.aimingProgress, data.reloadStateType,
                        IGunOperator.fromLivingEntity(girl).getSynShootCoolDown(), GirlCombatRules.canSee(girl, target),
                        GirlCombatRules.firstShotBlocker(girl, target));
            }
        });
        helper.succeedWhen(() -> {
            var gunData = IGunOperator.fromLivingEntity(girl).getDataHolder();
            helper.assertTrue(TaczCompat.getGunTotalAmmo(girl, gun) <= total - 20,
                    "Gun must fire across two reloads. total=" + TaczCompat.getGunTotalAmmo(girl, gun)
                    + " health=" + target.getHealth() + " target=" + girl.getTarget() + " aim=" + gunData.aimingProgress
                    + " reload=" + gunData.reloadStateType + " draw=" + IGunOperator.fromLivingEntity(girl).getSynDrawCoolDown()
                    + " scriptFailed=" + gunData.gunScriptFailed);
            helper.assertTrue(target.getHealth() < 500, "Shots must damage the target");
            var data = IGunOperator.fromLivingEntity(girl).getDataHolder();
            helper.assertFalse(data.reloadStateType.isReloading() && data.reloadTimestamp < 0,
                    "Reload must never leave an orphaned state");
        });
    }
}
