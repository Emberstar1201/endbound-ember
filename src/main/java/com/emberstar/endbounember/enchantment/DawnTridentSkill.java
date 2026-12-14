package com.emberstar.endbounember.enchantment;

import java.util.Map;
import java.util.WeakHashMap;

import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** 破晓雷潮：投掷时锁定伤害，在首次实际落点释放。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class DawnTridentSkill {
    private static final double RADIUS = 4.0D;
    private static final String CHECKED = "EndboundEmberDawnTridentChecked";
    private static final String CHARGE = "EndboundEmberDawnTridentCharge";
    // 命中候选仅在服务端当前投掷物 tick 内使用，不存档。
    private static final Map<ThrownTrident, Vec3> IMPACT_POINTS = new WeakHashMap<>();

    private DawnTridentSkill() {}

    static boolean isTrident(ItemStack stack) {
        return stack.getItem() instanceof TridentItem;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel) || event.loadedFromDisk()
                || !(event.getEntity() instanceof ThrownTrident trident) || trident.isRemoved()
                || trident.tickCount != 0) return;
        CompoundTag data = trident.getPersistentData();
        if (data.getBoolean(CHECKED)) return;
        // 连未蓄能的投掷也标记；反射、重入或重载不能重新扣能量。
        data.putBoolean(CHECKED, true);
        if (!(trident.getOwner() instanceof ServerPlayer player)) return;
        // 1.21.1 的 ThrownTrident#getWeaponItem 返回弹射物自带的三叉戟快照（可来自副手）。
        ItemStack weapon = trident.getWeaponItem();
        int growth = DawnEnchantment.levelOf(weapon);
        if (!isTrident(weapon) || growth <= 0) return;
        float damage = (float) (TridentItem.BASE_DAMAGE * DawnEnchantment.skillGrowthMultiplier(growth)
                * DawnEnchantment.skillExpansionMultiplier(weapon));
        if (!DawnEnchantment.consumeRangedEnergy(player)) return;

        CompoundTag charge = new CompoundTag();
        charge.putUUID("Thrower", player.getUUID());
        charge.putFloat("Damage", damage);
        data.put(CHARGE, charge);
    }

    @SubscribeEvent
    public static void onDamageApplied(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide || event.getNewDamage() <= 0
                || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.TRIDENT)
                || !(event.getSource().getDirectEntity() instanceof ThrownTrident trident)
                || !(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        ItemStack weapon = trident.getWeaponItem();
        LivingEntity target = event.getEntity();
        if (weapon == null || !isTrident(weapon) || DawnEnchantment.levelOf(weapon) < DawnEnchantment.PASSIVE_LEVEL
                || !target.isAttackable() || !DawnEnchantment.isHostile(target)
                || !DawnEnchantment.canHit(player, target)) return;
        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 1), player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof ThrownTrident trident) || !(trident.level() instanceof ServerLevel)) return;
        CompoundTag data = trident.getPersistentData();
        if (!data.contains(CHARGE)) return;
        IMPACT_POINTS.remove(trident);
        // 现有反射先改所有者并取消碰撞；丢弃旧蓄能，不交给反射者，也不干预弹回或忠诚。
        if (!isOriginalOwner(trident, data.getCompound(CHARGE))) {
            data.remove(CHARGE);
            return;
        }
        HitResult hit = event.getRayTraceResult();
        if (!event.isCanceled() && !trident.isRemoved() && hit.getType() != HitResult.Type.MISS) {
            IMPACT_POINTS.put(trident, hit.getLocation());
        }
    }

    @SubscribeEvent(receiveCanceled = true)
    public static void onLand(VanillaGameEvent event) {
        // 原版先完成命中，再发出 PROJECTILE_LAND；原版偏转不会发出该事件。
        if (!(event.getLevel() instanceof ServerLevel level) || !event.getVanillaEvent().is(GameEvent.PROJECTILE_LAND)
                || !(event.getContext().sourceEntity() instanceof ThrownTrident trident)) return;
        Vec3 pos = IMPACT_POINTS.remove(trident);
        if (pos == null) return;
        CompoundTag data = trident.getPersistentData();
        CompoundTag charge = data.getCompound(CHARGE);
        // 先清除蓄能，再结算范围伤害，防止受击事件重入或存档后重复释放。
        data.remove(CHARGE);
        if (!isOriginalOwner(trident, charge) || !(trident.getOwner() instanceof ServerPlayer player)) return;

        // 不使用 minecraft:trident；雷潮不作为原版三叉戟直击触发命中特效。
        DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DawnEnchantment.DAMAGE_TYPE), trident, player, pos);
        float damage = charge.getFloat("Damage");
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(RADIUS),
                candidate -> DawnEnchantment.canHit(player, candidate)
                        && candidate.getBoundingBox().distanceToSqr(pos) <= RADIUS * RADIUS)) {
            target.hurt(source, damage);
        }
        level.sendParticles(ParticleTypes.FLASH, pos.x, pos.y, pos.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y, pos.z, 48, 1.4, 0.45, 1.4, 0.12);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.0F, 1.15F);
    }

    @SubscribeEvent
    public static void afterTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof ThrownTrident trident && trident.level() instanceof ServerLevel) {
            // 原版偏转或后来取消的碰撞没有落地事件，清掉未确认的坐标。
            IMPACT_POINTS.remove(trident);
        }
    }

    private static boolean isOriginalOwner(ThrownTrident trident, CompoundTag charge) {
        return charge.hasUUID("Thrower") && trident.getOwner() instanceof ServerPlayer player
                && charge.getUUID("Thrower").equals(player.getUUID());
    }
}
