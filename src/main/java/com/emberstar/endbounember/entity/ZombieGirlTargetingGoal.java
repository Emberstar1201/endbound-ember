package com.emberstar.endbounember.entity;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 丧尸娘的索敌 AI：
 * <ul>
 *   <li>主动索敌只仇视原版亡灵（{@link ModTags.EntityTypes#ZOMBIE_GIRL_ENEMIES}）；</li>
 *   <li>驯服后协助主人战斗：主人正在攻击、或攻击主人的任意生物都会成为协助目标（含牛羊猪等动物）；</li>
 *   <li>白名单（同类丧尸娘/溺尸娘、车万女仆）永远不会成为目标。</li>
 * </ul>
 */
public class ZombieGirlTargetingGoal extends TargetGoal {
    private static final TargetingConditions HATE_TARGETING = TargetingConditions.forCombat().ignoreLineOfSight();
    /*
     * 协助主人战斗时使用：不能走 forCombat，因为它的 test 内部还会再校验一次
     * canAttackType，而友好生物标签（牛、羊、猪等）会在那里被否决，
     * 结果就是主人打了动物、少女却只跟随不动手。
     */
    private static final TargetingConditions ASSIST_TARGETING = TargetingConditions.forNonCombat().ignoreLineOfSight();

    private static final long UNREACHABLE_COOLDOWN_TICKS = 100L;
    private static final long NO_PROGRESS_TIMEOUT_TICKS = 120L;

    private final Map<UUID, Long> unreachableTargets = new HashMap<>();
    private LivingEntity potentialTarget;
    @Nullable
    private LivingEntity trackedTarget;
    @Nullable
    private Vec3 progressAnchor;
    private long lastProgressTime;
    private int cooldown;

    public ZombieGirlTargetingGoal(PathfinderMob mob) {
        super(mob, false, false);
        this.setFlags(EnumSet.of(Goal.Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        long now = this.mob.level().getGameTime();
        this.unreachableTargets.entrySet().removeIf(entry -> entry.getValue() <= now);
        LivingEntity currentTarget = this.mob.getTarget();
        if (currentTarget != null && isCoolingDown(currentTarget)) {
            clearTarget();
            currentTarget = null;
        }
        if (this.cooldown > 0) {
            this.cooldown--;
            return false;
        }
        this.cooldown = 20;
        // 伤害事件指定的非亡灵支援目标（如攻击玩家的模组 BOSS）优先于附近亡灵，
        // 防止目标刚被设置为模组怪物，就被附近普通僵尸抢走。
        if (currentTarget != null && !ZombieGirl.isHated(currentTarget.getType())
                && this.mob.distanceToSqr(currentTarget) <= this.getFollowDistance() * this.getFollowDistance()
                && isValidTarget(currentTarget, false)) {
            this.potentialTarget = currentTarget;
            return true;
        }
        this.potentialTarget = findHatedTarget();
        if (this.potentialTarget == null && this.mob instanceof ZombieGirl girl && girl.isCampGuard()) {
            this.potentialTarget = findNearestCampEnemy(girl);
        }
        // 反击与增援可由伤害事件直接设置非亡灵目标，也需要接管其进展监测。
        if (this.potentialTarget == null && currentTarget != null
                && this.mob.distanceToSqr(currentTarget) <= this.getFollowDistance() * this.getFollowDistance()
                && isValidTarget(currentTarget, false)) {
            this.potentialTarget = currentTarget;
        }
        return this.potentialTarget != null;
    }

    @Nullable
    private LivingEntity findHatedTarget() {
        if (this.mob instanceof ZombieGirl zombieGirl && zombieGirl.isTamed()) {
            Player owner = zombieGirl.getOwnerPlayer();
            if (owner != null) {
                // 优先级 1：主人当前攻击的目标（辅助主人战斗，覆盖任意非友好生物）
                LivingEntity ownerTarget = owner.getLastHurtMob();
                if (isValidTarget(ownerTarget, false) && ASSIST_TARGETING.test(this.mob, ownerTarget)) {
                    return ownerTarget;
                }
                // 优先级 2：攻击主人的生物
                LivingEntity attacker = owner.getLastHurtByMob();
                if (isValidTarget(attacker, false) && ASSIST_TARGETING.test(this.mob, attacker)) {
                    return attacker;
                }

                // 优先级 3：主人附近的其他天生仇视目标（仅亡灵）
                AABB ownerArea = owner.getBoundingBox().inflate(this.getFollowDistance(), 4.0D, this.getFollowDistance());
                LivingEntity nearby = findNearestValid(ownerArea, true);
                if (nearby != null) {
                    return nearby;
                }
            }
        }

        // 优先级 4：自身附近的天生仇视目标（仅亡灵）
        return findNearestValid(this.mob.getBoundingBox().inflate(this.getFollowDistance(), 4.0D, this.getFollowDistance()), true);
    }

    @Nullable
    private LivingEntity findNearestCampEnemy(ZombieGirl girl) {
        AABB area = girl.getBoundingBox().inflate(24.0D, 8.0D, 24.0D);
        LivingEntity best = null;
        boolean bestAttackPosition = false;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : this.mob.level().getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity instanceof Enemy && isValidTarget(entity, true)
                        && girl.isInsideCampGuardRange(entity))) {
            if (!HATE_TARGETING.test(this.mob, candidate)) continue;
            boolean attackPosition = girl.isInAttackPosition(candidate);
            double distance = this.mob.distanceToSqr(candidate);
            if (best == null || (attackPosition && !bestAttackPosition)
                    || (attackPosition == bestAttackPosition && distance < bestDistance)) {
                bestAttackPosition = attackPosition;
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    @Nullable
    private LivingEntity findNearestValid(AABB area, boolean requireInnateHate) {
        LivingEntity best = null;
        boolean bestAttackPosition = false;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : this.mob.level().getEntitiesOfClass(LivingEntity.class, area,
                candidate -> isValidTarget(candidate, requireInnateHate))) {
            if (!HATE_TARGETING.test(this.mob, candidate)) continue;
            boolean attackPosition = this.mob instanceof ZombieGirl girl && girl.isInAttackPosition(candidate);
            double distance = this.mob.distanceToSqr(candidate);
            if (best == null || (attackPosition && !bestAttackPosition)
                    || (attackPosition == bestAttackPosition && distance < bestDistance)) {
                bestAttackPosition = attackPosition;
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    /**
     * 判断是否可以作为攻击目标。
     *
     * @param requireInnateHate 主动索敌为 true（只攻击天生仇视的原版亡灵）；
     *                          协助主人战斗为 false（主人攻击的任意生物均可协助攻击）。
     */
    private boolean isValidTarget(@Nullable LivingEntity entity, boolean requireInnateHate) {
        if (entity == null || !entity.isAlive() || isCoolingDown(entity)) return false;
        if (entity instanceof Anahita boss
                && (!(this.mob instanceof ZombieGirl girl) || !boss.isChallengerCompanion(girl))) return false;
        // 白名单：同类（丧尸娘、溺尸娘）与车万女仆（野生/驯服）永远不攻击
        if (isWhitelisted(entity)) return false;
        EntityType<?> type = entity.getType();
        /*
         * 协助主人战斗：除玩家与白名单外一律可打（含牛羊猪等友好生物）。
         * 这里刻意不调用 canAttackType，否则会被友好生物标签拦下，导致少女只跟随不出手。
         */
        if (!requireInnateHate) {
            return !(entity instanceof Player) && this.mob.canAttack(entity);
        }
        // 主动索敌只打天生仇视的原版亡灵
        return ZombieGirl.isHated(type) && this.mob.canAttack(entity) && this.mob.canAttackType(type);
    }

    /** 白名单：同类与车万女仆即便被主人攻击也不协助攻击（敌对女仆妖精不在此列）。 */
    private static boolean isWhitelisted(LivingEntity entity) {
        if (entity instanceof ZombieGirl || entity instanceof DrownedGirl) return true;
        return ZombieGirl.isProtectedMaid(entity.getType());
    }

    private boolean isCoolingDown(LivingEntity target) {
        Long retryTime = this.unreachableTargets.get(target.getUUID());
        return retryTime != null && this.mob.level().getGameTime() < retryTime;
    }

    private void resetTracking(@Nullable LivingEntity target) {
        this.trackedTarget = target;
        this.targetMob = target;
        this.progressAnchor = this.mob.position();
        this.lastProgressTime = this.mob.level().getGameTime();
    }

    private void clearTarget() {
        this.mob.setTarget(null);
        this.targetMob = null;
        this.mob.getNavigation().stop();
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.mob.getTarget();
        // 父类会回退到 targetMob 并重新设置目标，必须先尊重外部清空目标的操作。
        if (target == null) return false;
        if (!isValidTarget(target, false)
                || (this.mob instanceof ZombieGirl girl && girl.isCampGuard()
                && target instanceof Enemy && !girl.isInsideCampGuardRange(target))) {
            clearTarget();
            return false;
        }
        // 持枪时先清理挡在当前敌人前方的同类敌怪，避免双方重叠导致一直等待射界。
        // 只切换到原本就允许攻击且更近的目标，不放宽玩家、同伴与女仆白名单。
        if (this.mob instanceof ZombieGirl girl
                && com.emberstar.endbounember.compat.TaczCompat.isGun(girl.getMainHandItem())
                && this.mob.tickCount % 10 == 0) {
            Vec3 eye = this.mob.getEyePosition();
            Vec3 end = target.getEyePosition();
            EntityType<?> targetType = target.getType();
            LivingEntity nearest = target;
            double nearestDistance = this.mob.distanceToSqr(target);
            for (LivingEntity candidate : this.mob.level().getEntitiesOfClass(LivingEntity.class,
                    new AABB(eye, end).inflate(0.3),
                    entity -> entity != this.mob && entity.getType() == targetType)) {
                double distance = this.mob.distanceToSqr(candidate);
                if (distance < nearestDistance && isValidTarget(candidate, false)
                        && (!girl.isCampGuard() || girl.isInsideCampGuardRange(candidate))
                        && girl.isInAttackPosition(candidate)
                        && candidate.getBoundingBox().inflate(0.15).clip(eye, end).isPresent()) {
                    nearest = candidate;
                    nearestDistance = distance;
                }
            }
            if (nearest != target) {
                this.mob.setTarget(nearest);
                target = this.mob.getTarget();
                if (target == null) return false;
                resetTracking(target);
            }
        }
        if (!super.canContinueToUse()) return false;

        long now = this.mob.level().getGameTime();
        // 仅少女自身的实际位移计为进展；绕路无需接近目标，目标移动也不会刷新计时。
        if (target != this.trackedTarget || this.progressAnchor == null
                || (this.mob instanceof ZombieGirl girl && girl.isInAttackPosition(target))
                || this.mob.position().distanceToSqr(this.progressAnchor) >= 1.0D) {
            resetTracking(target);
        } else if (now - this.lastProgressTime >= NO_PROGRESS_TIMEOUT_TICKS) {
            this.unreachableTargets.put(target.getUUID(), now + UNREACHABLE_COOLDOWN_TICKS);
            clearTarget();
            return false;
        }
        return true;
    }

    @Override
    public void start() {
        this.mob.setTarget(this.potentialTarget);
        super.start();
        resetTracking(this.mob.getTarget());
    }

    @Override
    public void stop() {
        this.potentialTarget = null;
        this.trackedTarget = null;
        this.progressAnchor = null;
        this.lastProgressTime = 0L;
        super.stop();
    }
}
