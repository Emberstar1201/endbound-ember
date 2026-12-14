package com.emberstar.endbounember.enchantment;

import com.emberstar.endbounember.enchantment.ProtectionExpansion.Type;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** 共享ProtectionExpansion数据，仅保存发射/攻击时快照，不定义第二套物品等级。 */
public final class CombatExpansionHooks {
    private static final String SNAPSHOT = "endbound_ember:combat_projectile";
    private static final String RIPTIDE_LEVEL = "endbound_ember:combat_riptide";
    private record Attack(ItemStack weapon, float fallDistance, boolean smash) {}
    private static final java.util.Map<LivingEntity, Attack> ATTACKS = new java.util.WeakHashMap<>();
    private static final java.util.Map<LivingEntity, Integer> WIND = new java.util.WeakHashMap<>();

    public static void beginAttack(Player player) {
        if (player.level().isClientSide) return;
        ATTACKS.put(player, new Attack(player.getMainHandItem().copy(), player.fallDistance,
                net.minecraft.world.item.MaceItem.canSmashAttack(player)));
        WIND.remove(player);
    }

    public static ItemStack attackWeapon(LivingEntity entity) {
        Attack attack = ATTACKS.get(entity);
        return attack == null ? entity.getMainHandItem() : attack.weapon;
    }

    public static float attackFallDistance(LivingEntity entity) {
        Attack attack = ATTACKS.get(entity);
        return attack == null ? entity.fallDistance : attack.fallDistance;
    }

    public static boolean smashAttack(LivingEntity entity) {
        Attack attack = ATTACKS.get(entity);
        return attack == null ? net.minecraft.world.item.MaceItem.canSmashAttack(entity) : attack.smash;
    }

    private CombatExpansionHooks() {}

    public static int levelOf(ItemStack stack, Type type) {
        if (stack == null || stack.isEmpty() || stack.is(Items.ENCHANTED_BOOK)) return 0;
        return ProtectionExpansion.levelOf(stack, type);
    }

    private static int clamp(int level) {
        return Math.max(0, Math.min(5, level));
    }

    /** 入世界时只执行一次；绝不回退到射手当前手持物。 */
    public static void snapshot(AbstractArrow arrow) {
        if (arrow.level().isClientSide || arrow.getPersistentData().contains(SNAPSHOT)) return;
        ItemStack weapon = arrow instanceof ThrownTrident
                ? arrow.getPickupItemStackOrigin() : arrow.getWeaponItem();
        CompoundTag levels = new CompoundTag();
        for (Type type : Type.values()) levels.putInt(type.name(), levelOf(weapon, type));
        levels.putBoolean("crossbow", weapon != null && weapon.is(Items.CROSSBOW));
        arrow.getPersistentData().put(SNAPSHOT, levels);
        if (!(arrow instanceof ThrownTrident)) {
            int infinity = projectileLevel(arrow, Type.INFINITY);
            if (infinity > 0) arrow.setDeltaMovement(arrow.getDeltaMovement().scale(1.0 + 0.05 * infinity));
        }
    }

    public static int projectileLevel(AbstractArrow arrow, Type type) {
        return clamp(arrow.getPersistentData().getCompound(SNAPSHOT).getInt(type.name()));
    }

    public static boolean crossbow(AbstractArrow arrow) {
        return arrow.getPersistentData().getCompound(SNAPSHOT).getBoolean("crossbow");
    }

    public static int chargeDuration(ItemStack stack, int vanillaFinal) {
        return Math.max(1, (int)Math.floor(vanillaFinal * (1.0 - 0.05 * levelOf(stack, Type.QUICK_CHARGE))));
    }

    /** 仅在原版忠诚返回分支修改目标速度，不在飞出阶段或每tick复乘已有速度。 */
    public static Vec3 loyaltyMovement(ThrownTrident trident, Vec3 vanilla) {
        if (trident.level().isClientSide) return vanilla;
        Entity owner = trident.getOwner();
        int level = projectileLevel(trident, Type.LOYALTY);
        if (owner == null || level == 0) return vanilla;
        double factor = 1.0 + 0.15 * level;
        // 阻尼保持0.95；放大回归驱动力，使稳定返回速度精确乘以factor。
        Vec3 old = trident.getDeltaMovement().scale(0.95);
        return old.add(vanilla.subtract(old).scale(factor));
    }

    public static void beginRiptide(Player player, ItemStack stack) {
        if (player.level().isClientSide) return;
        player.getPersistentData().putInt(RIPTIDE_LEVEL, levelOf(stack, Type.RIPTIDE));

    }

    public static void tickRiptide(Player player) {
        if (player.level().isClientSide) return;
        CompoundTag data = player.getPersistentData();
        if (!player.isAutoSpinAttack()) {
            data.remove(RIPTIDE_LEVEL);
            return;
        }
        int level = clamp(data.getInt(RIPTIDE_LEVEL));
        if (level > 0) {
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 40 * level, 0));
        }
    }

    public static void queueWind(LivingEntity attacker, int level) {
        if (level > 0) WIND.put(attacker, level);
    }

    /** Player.attack RETURN在MaceItem.hurtEnemy及原版风爆之后，避免Y速度被覆盖。 */
    public static void finishAttack(Player attacker) {
        if (attacker.level().isClientSide) return;
        ATTACKS.remove(attacker);
        int level = clamp(WIND.getOrDefault(attacker, 0));
        WIND.remove(attacker);
        if (level > 0) {
            attacker.setDeltaMovement(attacker.getDeltaMovement().add(0.0, 0.1 * level, 0.0));
            attacker.hurtMarked = true;
        }
    }
}
