package com.emberstar.endbounember.enchantment;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class UtilityExpansionEvents {
    private UtilityExpansionEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        var tool = event.getEntity().getMainHandItem();
        int efficiency = UtilityExpansionHooks.level(tool, ProtectionExpansion.Type.EFFICIENCY);
        int silk = UtilityExpansionHooks.level(tool, ProtectionExpansion.Type.SILK_TOUCH);
        event.setNewSpeed(event.getNewSpeed() * (1.0F + efficiency * 0.1F) * (1.0F + silk * 0.1F));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof net.minecraft.world.entity.player.Player)) return;
        // ServerPlayerGameMode passes a COPY of the main-hand tool before mining durability.
        // Reading that snapshot also preserves the effect when this break destroys the tool.
        int level = UtilityExpansionHooks.level(event.getTool(), ProtectionExpansion.Type.FORTUNE);
        event.setDroppedExperience(UtilityExpansionHooks.increaseByFifths(
                event.getDroppedExperience(), level, event.getLevel().getRandom()));
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (!event.getEntity().level().isClientSide()) UtilityExpansionHooks.updateBindingArmor(event.getEntity());
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        // Also handles expansion components edited in place, without replacing the equipped stack.
        if (event.getEntity() instanceof LivingEntity living && !living.level().isClientSide()) {
            UtilityExpansionHooks.updateBindingArmor(living);
        }
    }
}
