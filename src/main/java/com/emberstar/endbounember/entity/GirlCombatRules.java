/*
 * Combat behavior references and adapts Touhou Little Maid 1.5.3 (MIT).
 * Upstream: https://github.com/TartaricAcid/TouhouLittleMaid
 * Upstream notice: Copyright (c) 2019-2024 tartaric_acid, for the code part
 * License: META-INF/licenses/TouhouLittleMaid-MIT.txt
 * Reference files and adaptation scope: THIRD-PARTY-NOTICES.md
 */
package com.emberstar.endbounember.entity;

import javax.annotation.Nullable;

import com.emberstar.endbounember.compat.TaczCompat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 参考并适配车万女仆攻击指令的敌我分类与可见目标原则，供少女 Goal AI 使用。 */
public final class GirlCombatRules {
    private GirlCombatRules() {}

    public static boolean canFight(ZombieGirl girl) {
        return girl.isAlive() && !girl.isNoAi() && !girl.isSleeping() && !girl.isOrderedToSit();
    }

    /** 保护判定也用于外部指定目标、反击、增援和远程射界，避免各入口规则不一致。 */
    public static boolean isProtected(ZombieGirl girl, LivingEntity target) {
        if (target == girl || target instanceof Player || target instanceof ZombieGirl
                || target instanceof ArmorStand || ZombieGirl.isProtectedMaid(target.getType())) return true;
        if (target instanceof Anahita boss) return !boss.isChallengerCompanion(girl);
        if (target instanceof TamableAnimal || target instanceof Npc) return true;
        if (target instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) return true;
        if (target.hasCustomName() && target.getCustomName().getString().startsWith("MaidNoAttack")) return true;
        Player owner = girl.getOwnerPlayer();
        return girl.isAlliedTo(target) || owner != null && owner.isAlliedTo(target);
    }

    public static boolean canAttack(ZombieGirl girl, @Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || target.level() != girl.level()
                || !target.canBeSeenAsEnemy() || isProtected(girl, target)) return false;
        if (target instanceof Enemy || girl.isAssignedCombatThreat(target)) return true;
        if (target == girl.getLastHurtByMob()) return true;
        Player owner = girl.getOwnerPlayer();
        return owner != null && (target == owner.getLastHurtByMob() || target == owner.getLastHurtMob());
    }

    public static double searchRange(ZombieGirl girl) {
        double range = Math.max(16.0D, girl.getAttributeValue(Attributes.FOLLOW_RANGE));
        if (TaczCompat.isGun(girl.getMainHandItem())) {
            range = Math.max(range, Math.sqrt(TaczCompat.rangeSquared(girl.getMainHandItem())));
        }
        return range;
    }

    public static boolean withinCombatArea(ZombieGirl girl, LivingEntity target) {
        double range = searchRange(girl);
        return girl.distanceToSqr(target) <= range * range && withinCombatArea(girl, target.position());
    }

    static boolean withinCombatArea(ZombieGirl girl, Vec3 position) {
        if (girl.isCampGuard()) return girl.isInsideCampGuardRange(position);
        Player owner = girl.getOwnerPlayer();
        double range = searchRange(girl);
        return owner == null || !owner.isAlive() || owner.position().distanceToSqr(position) <= range * range;
    }

    public static boolean canSee(ZombieGirl girl, LivingEntity target) {
        return girl.getSensing().hasLineOfSight(target) && !target.isInvisible();
    }

    /** 瞄准线上第一个挡住目标的生物；友军让位，合法敌人可以改为近处目标。 */
    @Nullable
    public static LivingEntity firstShotBlocker(ZombieGirl girl, LivingEntity target) {
        Vec3 start = girl.getEyePosition();
        Vec3 end = target.getEyePosition();
        LivingEntity nearest = null;
        double nearestDistance = start.distanceToSqr(end);
        for (LivingEntity other : girl.level().getEntitiesOfClass(LivingEntity.class,
                new AABB(start, end).inflate(0.3D),
                entity -> entity != girl && entity != target && entity.isAlive() && !entity.isSpectator())) {
            var hit = other.getBoundingBox().inflate(0.15D).clip(start, end);
            if (hit.isPresent()) {
                double distance = start.distanceToSqr(hit.get());
                if (distance < nearestDistance) {
                    nearest = other;
                    nearestDistance = distance;
                }
            }
        }
        return nearest;
    }
}
