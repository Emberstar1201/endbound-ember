package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class GirlRemovalMigrationGameTests {
    @GameTest(template = "girl_combat")
    public static void legacyDrownedEntityLoadsAsZombieWithInventory(GameTestHelper helper) {
        var girl = ModEntities.ZOMBIE_GIRL.get().create(helper.getLevel());
        var owner = java.util.UUID.randomUUID();
        girl.setOwnerUUID(owner);
        girl.setAffection(65);
        girl.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
        girl.setCompanionStack(5, new ItemStack(Items.DIAMOND, 7));
        CompoundTag saved = new CompoundTag();
        girl.saveWithoutId(saved);
        saved.putString("id", "endbound_ember:drowned_girl");
        var loaded = EntityType.loadEntityRecursive(saved, helper.getLevel(), entity -> entity);
        helper.assertTrue(loaded instanceof ZombieGirl && loaded.getType() == ModEntities.ZOMBIE_GIRL.get(),
                "Removed entity ID must migrate to the existing zombie girl type");
        var migrated = (ZombieGirl) loaded;
        helper.assertTrue(owner.equals(migrated.getOwnerUUID()) && migrated.getAffection() == 65,
                "Migration must retain owner and affection");
        helper.assertTrue(migrated.getMainHandItem().is(Items.TRIDENT)
                        && migrated.getCompanionStack(5).is(Items.DIAMOND) && migrated.getCompanionStack(5).getCount() == 7,
                "Migration must retain equipment and companion inventory");
        helper.assertTrue(BuiltInRegistries.ENTITY_TYPE.keySet().stream().noneMatch(key -> key.equals(
                ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "drowned_girl"))),
                "Alias must not register another entity or expose a drowned girl type");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void legacySpawnEggAndHealedSurvivorRemainLoadable(GameTestHelper helper) {
        CompoundTag egg = new CompoundTag();
        egg.putString("id", "endbound_ember:drowned_girl_spawn_egg");
        egg.putInt("count", 1);
        var migrated = ItemStack.parseOptional(helper.getLevel().registryAccess(), egg);
        helper.assertTrue(migrated.is(EndboundEmber.ZOMBIE_GIRL_SPAWN_EGG.get()), "Legacy egg should become a zombie girl egg");
        var survivor = ModEntities.HUMAN_GIRL.get().create(helper.getLevel());
        var saved = new CompoundTag();
        survivor.saveWithoutId(saved);
        saved.putBoolean("DrownedSource", true);
        saved.putString("LifeStarDiarySource", "drowned_river");
        survivor.load(saved);
        helper.assertTrue(survivor.getType() == ModEntities.HUMAN_GIRL.get()
                        && survivor.diaryVariant().equals("healed_drowned_river"),
                "Already healed survivors must keep their type and existing diary history");
        helper.succeed();
    }
}
