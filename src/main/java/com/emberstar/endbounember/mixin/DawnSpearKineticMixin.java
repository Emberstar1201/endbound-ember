package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.DawnSpearSkill;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "com.notunanancyowen.spears.components.KineticWeapon", remap = false)
public abstract class DawnSpearKineticMixin {
    @WrapOperation(method = "usageTick", at = @At(value = "INVOKE",
            target = "Lcom/notunanancyowen/spears/dataholders/SpearUser;pierce(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/Entity;FZZZ)Z"), remap = false)
    private boolean endboundEmber$charge(@Coerce Object spearUser, EquipmentSlot slot, Entity target,
            float damage, boolean dealDamage, boolean knockback, boolean dismount, Operation<Boolean> original,
            @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) LivingEntity user) {
        return DawnSpearSkill.charge(user, target, stack,
                () -> original.call(spearUser, slot, target, damage, dealDamage, knockback, dismount));
    }
}
