package com.emberstar.endbounember.compat;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.item.SwordOfTheFreeWillItem;
import com.notunanancyowen.spears.Spears;
import com.notunanancyowen.spears.components.AttackRange;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SpearCompat {
    public static final DeferredItem<Item> DAWN_SPEAR = EndboundEmber.ITEMS.register("dawn_spear",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()) {
                @Override
                public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
                    Spears.NETHERITE_SPEAR.inventoryTick(stack, level, entity, slot, selected);
                    SwordOfTheFreeWillItem.applyBuiltInEnchantments(stack, level);
                }

                @Override
                public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
                    return Spears.NETHERITE_SPEAR.canAttackBlock(state, level, pos, player);
                }

                @Override
                public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
                    return Spears.NETHERITE_SPEAR.hurtEnemy(stack, target, attacker);
                }

                @Override
                public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
                    Spears.NETHERITE_SPEAR.postHurtEnemy(stack, target, attacker);
                }

                @Override
                public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                    return Spears.NETHERITE_SPEAR.use(level, player, hand);
                }

                @Override
                public int getUseDuration(ItemStack stack, LivingEntity user) {
                    return Spears.NETHERITE_SPEAR.getUseDuration(stack, user);
                }
            });

    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, SpearCompat::modifyComponents);
    }

    private static void modifyComponents(ModifyDefaultComponentsEvent event) {
        event.modify(DAWN_SPEAR, patch -> {
            for (var component : Spears.NETHERITE_SPEAR.components()) {
                if (component.type() != net.minecraft.core.component.DataComponents.ITEM_NAME
                        && component.type() != net.minecraft.core.component.DataComponents.RARITY) {
                    copyComponent(patch, component);
                }
            }
            patch.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                    .add(Attributes.ATTACK_DAMAGE,
                            new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 11.0,
                                    AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(Attributes.ATTACK_SPEED,
                            new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.8,
                                    AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .build());
            AttackRange range = Spears.NETHERITE_SPEAR.components().get(Spears.ATTACK_RANGE);
            patch.set(Spears.ATTACK_RANGE, new AttackRange(range.minReach(), range.maxReach() + 2.5F));
        });
    }

    private static <T> void copyComponent(net.minecraft.core.component.DataComponentPatch.Builder patch,
            net.minecraft.core.component.TypedDataComponent<T> component) {
        patch.set(component.type(), component.value());
    }
}
