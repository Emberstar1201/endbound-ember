/*
 * Combat behavior references and adapts Touhou Little Maid 1.5.3 (MIT).
 * Upstream: https://github.com/TartaricAcid/TouhouLittleMaid
 * Upstream notice: Copyright (c) 2019-2024 tartaric_acid, for the code part
 * License: META-INF/licenses/TouhouLittleMaid-MIT.txt
 * Reference files and adaptation scope: THIRD-PARTY-NOTICES.md
 */
package com.emberstar.endbounember.entity;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** 最近可见目标、自卫优先、持续追踪与不可达目标退避，供三类少女共同使用。 */
public final class ZombieGirlTargetingGoal extends Goal {
    private final ZombieGirl girl;
    private final Map<UUID, Long> retryAfter = new HashMap<>();
    @Nullable private LivingEntity selected;
    @Nullable private LivingEntity tracked;
    private Vec3 progressAnchor;
    private long nextScan;
    private long lastSeen;
    private long lastProgress;

    public ZombieGirlTargetingGoal(ZombieGirl girl) {
        this.girl = girl;
        setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override public boolean canUse() {
        if (!GirlCombatRules.canFight(girl)) {
            if (girl.getTarget() != null) girl.setTarget(null);
            return false;
        }
        long now = girl.level().getGameTime();
        LivingEntity current = girl.getTarget();
        if (valid(current)) {
            selected = current;
            return true;
        }
        if (current != null) girl.setTarget(null);
        if (now < nextScan) return false;
        nextScan = now + 10;
        retryAfter.entrySet().removeIf(entry -> entry.getValue() <= now);
        selected = findTarget();
        return selected != null;
    }

    @Nullable private LivingEntity findTarget() {
        LivingEntity attacker = girl.getLastHurtByMob();
        if (valid(attacker) && GirlCombatRules.canSee(girl, attacker)) return attacker;
        LivingEntity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        double range = GirlCombatRules.searchRange(girl);
        for (LivingEntity candidate : girl.level().getEntitiesOfClass(LivingEntity.class,
                girl.getBoundingBox().inflate(range), this::valid)) {
            double distance = girl.distanceToSqr(candidate);
            if (distance < nearestDistance && GirlCombatRules.canSee(girl, candidate)) {
                nearest = candidate;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private boolean valid(@Nullable LivingEntity target) {
        return GirlCombatRules.canAttack(girl, target) && GirlCombatRules.withinCombatArea(girl, target)
                && retryAfter.getOrDefault(target.getUUID(), 0L) <= girl.level().getGameTime();
    }

    @Override public boolean canContinueToUse() {
        return GirlCombatRules.canFight(girl) && valid(girl.getTarget());
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        girl.setTarget(selected);
        track(girl.getTarget());
    }

    private void track(@Nullable LivingEntity target) {
        tracked = target;
        progressAnchor = girl.position();
        lastSeen = lastProgress = girl.level().getGameTime();
    }

    @Override public void tick() {
        LivingEntity target = girl.getTarget();
        if (target == null) return;
        if (target != tracked) track(target);
        long now = girl.level().getGameTime();
        boolean visible = GirlCombatRules.canSee(girl, target);
        if (visible) lastSeen = now;
        if (girl.isInAttackPosition(target) || girl.position().distanceToSqr(progressAnchor) >= 1.0D) {
            lastProgress = now;
            progressAnchor = girl.position();
        }
        if (now - lastSeen >= 60 || now - lastProgress >= 120) {
            retryAfter.put(target.getUUID(), now + 100);
            girl.setTarget(null);
        }
    }

    @Override public void stop() {
        selected = tracked = null;
        girl.setTarget(null);
        girl.getNavigation().stop();
    }
}
