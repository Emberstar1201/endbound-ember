package com.emberstar.endbounember.compat;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import top.theillusivec4.curios.api.CuriosCapability;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio;

/** 让原版鞘翅具备 Curios 饰品行为，并保留原版的飞行耐久规则。 */
public final class ElytraCurio implements ICurio {
    private final ItemStack stack;

    public ElytraCurio(ItemStack stack) {
        this.stack = stack;
    }

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerItem(CuriosCapability.ITEM,
                (stack, context) -> new ElytraCurio(stack), Items.ELYTRA);
    }

    @Override
    public ItemStack getStack() {
        return this.stack;
    }

    @Override
    public void curioTick(SlotContext slotContext) {
        LivingEntity entity = slotContext.entity();
        int flightTicks = entity.getFallFlyingTicks();

        // 原版胸甲鞘翅由 LivingEntity 每 tick 调用 elytraFlightTick。
        // 饰品鞘翅不在胸甲栏，必须在这里补上同一调用，才能正常消耗耐久并在耐久耗尽后损坏。
        if (flightTicks > 0 && entity.isFallFlying()) {
            this.stack.elytraFlightTick(entity, flightTicks);
        }
    }

    @Override
    public boolean canEquip(SlotContext slotContext) {
        // 胸甲栏已经穿着鞘翅时无需再占一个饰品槽，也避免两件鞘翅同时消耗耐久。
        return !slotContext.entity().getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
    }

    @Override
    public SoundInfo getEquipSound(SlotContext slotContext) {
        return new SoundInfo(SoundEvents.ARMOR_EQUIP_ELYTRA.value(), 1.0F, 1.0F);
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext) {
        return true;
    }
}
