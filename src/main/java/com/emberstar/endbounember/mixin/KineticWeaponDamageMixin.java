package com.emberstar.endbounember.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** 冲势只强化长矛持续使用时的冲刺伤害，普通左键突刺不经过此入口。 */
@Mixin(KineticWeapon.class)
public abstract class KineticWeaponDamageMixin {
    @Unique
    private static final ResourceKey<Enchantment> endboundEmber$momentum = ResourceKey.create(
            Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath(EndboundEmber.MODID, "momentum"));

    @Redirect(method = "damageEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;stabAttack(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/Entity;FZZZ)Z"))
    private boolean endboundEmber$boostMomentum(LivingEntity attacker, EquipmentSlot weaponSlot,
            Entity target, float damage, boolean dealsDamage, boolean dealsKnockback, boolean dismounts,
            ItemStack stack, int ticksRemaining, LivingEntity user, EquipmentSlot usedSlot) {
        // 使用实际参与冲刺的物品读取附魔，兼容原版矛、晨曦长矛以及副手使用。
        int level = user.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .get(endboundEmber$momentum)
                .map(enchantment -> stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).getLevel(enchantment))
                .orElse(0);
        // 提升 100% / 150% / 200% 对应最终 2 / 2.5 / 3 倍，未附魔时保持原伤害。
        float multiplier = level > 0 ? 1.5F + 0.5F * Math.min(level, 3) : 1.0F;
        return attacker.stabAttack(weaponSlot, target, damage * multiplier, dealsDamage, dealsKnockback, dismounts);
    }
}
