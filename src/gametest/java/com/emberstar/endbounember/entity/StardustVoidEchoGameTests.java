package com.emberstar.endbounember.entity;

import java.util.function.Consumer;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.enchantment.FreeWillEnchantments;
import com.emberstar.endbounember.world.StardustHaloSkills;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class StardustVoidEchoGameTests {
    private StardustVoidEchoGameTests() {}

    private static Cow target(GameTestHelper helper) {
        Cow target = helper.spawn(EntityType.COW, 30, 2, 30);
        target.setNoAi(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        target.setHealth(1000);
        return target;
    }

    private static Player wearer(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(EndboundEmber.STARDUST_WITCH_HALO.get()));
        return player;
    }

    private static void health(GameTestHelper helper, Cow target, float expected, String message) {
        helper.assertTrue(Math.abs(target.getHealth() - expected) < 0.001F,
                message + "; expected=" + expected + ", actual=" + target.getHealth());
    }

    @GameTest(template = "girl_combat")
    public static void hundredDamageAddsExactlyTenVoidDamage(GameTestHelper helper) {
        Cow target = target(helper);
        Player player = wearer(helper);
        target.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
        health(helper, target, 890, "100 damage must add exactly 10 Void damage, without recursion");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void haloRequiredAndRemovalStopsEcho(GameTestHelper helper) {
        Cow target = target(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        target.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
        health(helper, target, 900, "No halo must mean no bonus damage");
        target.invulnerableTime = 0;
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(EndboundEmber.STARDUST_WITCH_HALO.get()));
        target.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
        health(helper, target, 790, "Equipping the halo must enable the bonus immediately");
        target.invulnerableTime = 0;
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        target.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
        health(helper, target, 690, "Removing the halo must stop the bonus immediately");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void echoUsesDamageBeforeArmorAndResistance(GameTestHelper helper) {
        Cow target = target(helper);
        Player player = wearer(helper);
        Cow control = target(helper);
        Player unbuffed = helper.makeMockPlayer(GameType.SURVIVAL);
        control.getAttribute(Attributes.ARMOR).setBaseValue(20);
        control.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 3));
        control.hurt(helper.getLevel().damageSources().playerAttack(unbuffed), 100);
        float normalDamage = 1000 - control.getHealth();
        target.getAttribute(Attributes.ARMOR).setBaseValue(20);
        target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 3));
        target.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
        health(helper, target, 1000 - normalDamage - 10,
                "Armor and Resistance must reduce the normal hit, while Void bonus remains 10");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void absorptionCountsAsAnEffectiveHit(GameTestHelper helper) {
        Cow target = target(helper);
        Player player = wearer(helper);
        target.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(200);
        target.setAbsorptionAmount(150);
        target.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
        health(helper, target, 1000, "Health should remain intact while absorption covers both hits");
        helper.assertTrue(Math.abs(target.getAbsorptionAmount() - 40) < 0.001F,
                "100 normal plus 10 Void must consume 110 absorption");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void voidDamageDoesNotTriggerAnotherEcho(GameTestHelper helper) {
        Cow target = target(helper);
        Player player = wearer(helper);
        target.hurt(helper.getLevel().damageSources().source(FreeWillEnchantments.VOID_SPARK, player), 100);
        health(helper, target, 900, "Void Spark must not trigger an echo");
        target.hurt(helper.getLevel().damageSources().source(StardustHaloSkills.VOID_DAMAGE_TYPE, player), 100);
        health(helper, target, 800, "Void Erasure must not trigger an echo");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void canceledAttackDoesNotTriggerEcho(GameTestHelper helper) {
        Cow target = target(helper);
        Player player = wearer(helper);
        Consumer<LivingIncomingDamageEvent> cancel = event -> {
            if (event.getEntity() == target) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(cancel);
        try {
            target.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
            health(helper, target, 1000, "Canceled hit must cause neither normal nor bonus damage");
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void projectileRetainsItsOwnerForEcho(GameTestHelper helper) {
        Cow target = target(helper);
        Player player = wearer(helper);
        Arrow arrow = new Arrow(helper.getLevel(), player, new ItemStack(Items.ARROW), null);
        target.hurt(helper.getLevel().damageSources().arrow(arrow, player), 100);
        health(helper, target, 890, "Owned projectile must get the same 10 percent bonus");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void bonusDoesNotChangeNormalHurtCooldown(GameTestHelper helper) {
        Cow target = target(helper);
        Player player = wearer(helper);
        var source = helper.getLevel().damageSources().playerAttack(player);
        target.hurt(source, 100);
        health(helper, target, 890, "First hit should total 110");
        target.hurt(source, 100);
        health(helper, target, 890, "Equal second hit during hurt cooldown must still be blocked");
        target.invulnerableTime = 0;
        target.hurt(source, 100);
        health(helper, target, 780, "Next accepted hit must receive its own 10 percent bonus");
        helper.succeed();
    }
}
