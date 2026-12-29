package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class GirlTamingGameTests {
    private GirlTamingGameTests() {}

    private static void undeadTaming(GameTestHelper helper, EntityType<? extends ZombieGirl> type) {
        ZombieGirl girl = helper.spawn(type, 30, 2, 30);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (var rejected : new net.minecraft.world.item.Item[] {Items.ROTTEN_FLESH, Items.COOKED_BEEF, Items.BREAD}) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(rejected, 3));
            girl.mobInteract(player, InteractionHand.MAIN_HAND);
            helper.assertFalse(girl.isTamed(), "Rotten flesh, cooked meat and bread must not tame undead girls");
            helper.assertTrue(player.getMainHandItem().getCount() == 3, "Rejected food must not be consumed");
        }
        // 测试数据包把甜菜根加入生肉标签，模拟其他模组通过标签扩展驯服道具。
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEETROOT, 3));
        girl.mobInteract(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(girl.isOwnedBy(player), "A data-pack-tagged food must tame the girl for the feeding player");
        helper.assertTrue(player.getMainHandItem().getCount() == 2, "Taming must consume exactly one tagged food");

        girl.setHealth(girl.getMaxHealth() - 8);
        float before = girl.getHealth();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ROTTEN_FLESH, 3));
        girl.mobInteract(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(girl.getHealth() > before, "Rotten flesh must still heal an already tamed undead girl");
        helper.assertTrue(player.getMainHandItem().getCount() == 2, "Healing must consume exactly one rotten flesh");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void zombieUsesTaggedRawMeatForTaming(GameTestHelper helper) {
        undeadTaming(helper, ModEntities.ZOMBIE_GIRL.get());
    }

    @GameTest(template = "girl_combat")
    public static void drownedUsesTaggedRawMeatForTaming(GameTestHelper helper) {
        undeadTaming(helper, ModEntities.DROWNED_GIRL.get());
    }

    @GameTest(template = "girl_combat")
    public static void humanAcceptsVariedFoodForTaming(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        int x = 25;
        for (var food : new net.minecraft.world.item.Item[] {
                Items.BREAD, Items.APPLE, Items.COOKED_BEEF, Items.SWEET_BERRIES}) {
            HumanGirl girl = helper.spawn(ModEntities.HUMAN_GIRL.get(), x++, 2, 30);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK, 3));
            girl.mobInteract(player, InteractionHand.MAIN_HAND);
            helper.assertFalse(girl.isTamed(), "Non-food items must not tame human girls");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(food, 3));
            girl.mobInteract(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(girl.isOwnedBy(player), "Human girl must accept ordinary edible food");
            helper.assertTrue(player.getMainHandItem().getCount() == 2, "Taming must consume exactly one food");
        }
        helper.succeed();
    }
}
