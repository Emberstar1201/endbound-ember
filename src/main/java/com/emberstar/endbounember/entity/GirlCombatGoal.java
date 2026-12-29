/*
 * Combat behavior references and adapts Touhou Little Maid 1.5.3 (MIT).
 * Upstream: https://github.com/TartaricAcid/TouhouLittleMaid
 * Upstream notice: Copyright (c) 2019-2024 tartaric_acid, for the code part
 * License: META-INF/licenses/TouhouLittleMaid-MIT.txt
 * Reference files and adaptation scope: THIRD-PARTY-NOTICES.md
 */
package com.emberstar.endbounember.entity;

import java.util.EnumSet;

import com.emberstar.endbounember.compat.TaczCompat;
import com.emberstar.endbounember.item.DawnBreakBowItem;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** 共用一条追击/瞄准流程，武器变化只切换攻击动作，不再由多个 Goal 争用移动与视线。 */
public final class GirlCombatGoal extends Goal {
    private enum WeaponMode { MELEE, BOW, CROSSBOW, TRIDENT, GUN }

    private final ZombieGirl girl;
    private WeaponMode mode = WeaponMode.MELEE;
    private ItemStack weapon = ItemStack.EMPTY;
    private LivingEntity trackedTarget;
    private Vec3 lastPathTarget;
    private Vec3 lastPosition;
    private long lastMovement;
    private long nextPath;
    private long nextStep;
    private long nextAttack;
    private int visibleTicks;
    private int tridentDrawTicks;

    public GirlCombatGoal(ZombieGirl girl) {
        this.girl = girl;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override public boolean canUse() {
        return GirlCombatRules.canFight(girl) && GirlCombatRules.canAttack(girl, girl.getTarget())
                && GirlCombatRules.withinCombatArea(girl, girl.getTarget());
    }

    @Override public boolean canContinueToUse() { return canUse(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        trackedTarget = null;
        weapon = ItemStack.EMPTY;
        nextPath = nextStep = 0;
        visibleTicks = tridentDrawTicks = 0;
        lastPosition = girl.position();
        lastMovement = girl.level().getGameTime();
        girl.setAggressive(true);
    }

    private WeaponMode selectMode(ItemStack stack) {
        if (!girl.hasUsableAmmoFor(stack)) return WeaponMode.MELEE;
        if (TaczCompat.isGun(stack)) return WeaponMode.GUN;
        if (stack.getItem() instanceof BowItem) return WeaponMode.BOW;
        if (stack.getItem() instanceof CrossbowItem) return WeaponMode.CROSSBOW;
        if (stack.is(Items.TRIDENT)) return WeaponMode.TRIDENT;
        return WeaponMode.MELEE;
    }

    @Override public void tick() {
        LivingEntity target = girl.getTarget();
        if (target == null || !canUse()) return;
        long now = girl.level().getGameTime();
        ItemStack currentWeapon = girl.getWeaponForCombat();
        WeaponMode currentMode = selectMode(currentWeapon);
        if (weapon != currentWeapon || mode != currentMode) {
            girl.stopUsingItem();
            TaczCompat.stopAim(girl);
            weapon = currentWeapon;
            mode = currentMode;
            tridentDrawTicks = 0;
            nextPath = 0;
        }
        if (trackedTarget != target) {
            trackedTarget = target;
            visibleTicks = 0;
            nextPath = 0;
            lastPathTarget = null;
        }

        girl.getLookControl().setLookAt(target, 30.0F, 30.0F);
        boolean visible = GirlCombatRules.canSee(girl, target);
        visibleTicks = visible ? visibleTicks + 1 : 0;
        boolean inPosition = girl.isInAttackPosition(target);
        boolean clearShot = true;
        if (mode != WeaponMode.MELEE && inPosition) {
            LivingEntity blocker = GirlCombatRules.firstShotBlocker(girl, target);
            clearShot = blocker == null;
            if (blocker != null && GirlCombatRules.canAttack(girl, blocker)
                    && GirlCombatRules.withinCombatArea(girl, blocker) && GirlCombatRules.canSee(girl, blocker)) {
                girl.setTarget(blocker);
                return;
            }
        }
        move(target, inPosition, clearShot, now);
        if (mode == WeaponMode.GUN) {
            girl.setSprinting(false);
            if (inPosition && clearShot && now >= nextAttack) {
                nextAttack = now + Math.max(1, TaczCompat.attack(girl, target));
            } else if (!visible) {
                TaczCompat.stopAim(girl);
            }
            return;
        }
        if (mode == WeaponMode.MELEE) {
            if (inPosition && now >= nextAttack) {
                girl.swing(InteractionHand.MAIN_HAND);
                girl.doHurtTarget(target);
                nextAttack = now + (StardustWitchHaloEvents.wearingStardustHalo(girl) ? 6 : 20);
            }
            return;
        }
        if (mode == WeaponMode.CROSSBOW) {
            tickCrossbow(target, inPosition && clearShot, now);
            return;
        }
        if (!inPosition || !clearShot) {
            girl.stopUsingItem();
            tridentDrawTicks = 0;
            return;
        }
        if (now < nextAttack || visibleTicks < 5) return;
        if (mode == WeaponMode.BOW) {
            if (!girl.isUsingItem()) girl.startUsingItem(InteractionHand.MAIN_HAND);
            int charge = weapon.getItem() instanceof DawnBreakBowItem ? DawnBreakBowItem.FULL_DRAW_TICKS : 20;
            if (girl.getTicksUsingItem() >= charge) {
                girl.performRangedAttack(target, 1.0F);
                girl.stopUsingItem();
                nextAttack = now + 10;
            }
        } else if (mode == WeaponMode.TRIDENT) {
            // 溺尸娘可从背包取用三叉戟，主手为空时也能正常推进准备动作。
            if (!girl.getMainHandItem().isEmpty() && !girl.isUsingItem()) {
                girl.startUsingItem(InteractionHand.MAIN_HAND);
            }
            if (++tridentDrawTicks >= 10) {
                girl.performRangedAttack(target, 1.0F);
                girl.stopUsingItem();
                tridentDrawTicks = 0;
                nextAttack = now + 40;
            }
        }
    }

    private void tickCrossbow(LivingEntity target, boolean canShoot, long now) {
        if (CrossbowItem.isCharged(weapon)) {
            if (canShoot && visibleTicks >= 5 && now >= nextAttack) {
                girl.performCrossbowAttack(target, 1.0F);
                nextAttack = now + 20;
            }
        } else if (girl.isUsingItem()) {
            // 追击或短暂遮挡时继续装填，装填成功后等待射界，而非反复清空进度。
            if (girl.getTicksUsingItem() >= CrossbowItem.getChargeDuration(weapon, girl)) {
                girl.releaseUsingItem();
                nextAttack = Math.max(nextAttack, now + 5);
            }
        } else if (now >= nextAttack && visibleTicks >= 5) {
            girl.startUsingItem(InteractionHand.MAIN_HAND);
        }
    }

    private void move(LivingEntity target, boolean inPosition, boolean clearShot, long now) {
        if (!inPosition) {
            pursue(target, now);
            return;
        }
        if (mode == WeaponMode.MELEE) {
            girl.getNavigation().stop();
            return;
        }
        if (now < nextStep) return;
        nextStep = now + 20;
        girl.getNavigation().stop();
        // 与女仆持枪走位一致，近距离后撤、射界被挡时侧移；沿安全导航路径移动。
        boolean retreat = girl.distanceToSqr(target) < 16.0D;
        if (retreat || !clearShot || girl.getRandom().nextFloat() < 0.3F) {
            Vec3 away = girl.position().subtract(target.position()).multiply(1, 0, 1).normalize();
            if (away.lengthSqr() < 0.01D) away = new Vec3(1, 0, 0);
            for (int direction : new int[] {1, -1}) {
                Vec3 side = new Vec3(-away.z, 0, away.x).scale(direction * 3);
                Vec3 destination = girl.position().add(side).add(away.scale(retreat ? 2 : 0));
                BlockPos feet = BlockPos.containing(destination);
                if (!GirlCombatRules.withinCombatArea(girl, destination) || !girl.level().hasChunkAt(feet)
                        || !ZombieGirl.isSafeGroundDestination(feet, girl.level())) continue;
                Path path = girl.getNavigation().createPath(feet, 0);
                if (path != null && path.canReach()) {
                    girl.getNavigation().moveTo(path, 1.0D);
                    break;
                }
            }
        }
    }

    private void pursue(LivingEntity target, long now) {
        if (girl.position().distanceToSqr(lastPosition) >= 0.25D) {
            lastPosition = girl.position();
            lastMovement = now;
        }
        if (now < nextPath) return;
        nextPath = now + 10;
        if (lastPathTarget != null && target.position().distanceToSqr(lastPathTarget) < 1.0D
                && girl.getNavigation().isInProgress() && now - lastMovement < 40) return;
        girl.getNavigation().stop();
        Path path = girl.getNavigation().createPath(target, 0);
        if (path != null) girl.getNavigation().moveTo(path, 1.2D);
        lastPathTarget = target.position();
    }

    @Override public void stop() {
        girl.stopUsingItem();
        girl.setAggressive(false);
        girl.setSprinting(false);
        TaczCompat.stopAim(girl);
        girl.getMoveControl().strafe(0, 0);
        girl.getNavigation().stop();
        trackedTarget = null;
        visibleTicks = tridentDrawTicks = 0;
        // nextAttack 使用世界时间，保留冷却，避免换目标或高优先级 Goal 打断时跳过攻击间隔。
    }
}
