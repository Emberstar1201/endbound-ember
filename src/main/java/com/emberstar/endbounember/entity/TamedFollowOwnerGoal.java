package com.emberstar.endbounember.entity;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;

/** 三类已驯服少女共用的变速跟随，接近主人后保持停步距离。 */
public final class TamedFollowOwnerGoal extends Goal {
    private final ZombieGirl mob;
    private final double speed;
    private Player owner;
    private double currentSpeed;
    private Vec3 lastDestination;
    private int repathTicks;
    private int farTicks;

    public TamedFollowOwnerGoal(ZombieGirl mob, double speed) {
        this.mob = mob;
        this.speed = speed;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!canFollow()) return false;
        Player player = mob.getOwnerPlayer();
        if (player == null || !player.isAlive() || player.isSpectator() || mob.distanceToSqr(player) < 12.25D) return false;
        this.owner = player;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return owner != null && canFollow() && owner.isAlive() && !owner.isSpectator()
                && owner.getUUID().equals(mob.getOwnerUUID())
                && mob.distanceToSqr(owner) > 5.0625D;
    }

    private boolean canFollow() {
        return mob.isTamed() && !mob.isOrderedToSit() && !mob.hasHandCrankJob() && !mob.isSleeping()
                && !mob.isPassenger() && !mob.isLeashed() && !mob.isEatingMeal() && mob.getTarget() == null;
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        currentSpeed = speed * 0.65D;
        repathTicks = farTicks = 0;
        lastDestination = null;
    }

    static double speedForDistance(double distance, double baseSpeed) {
        return baseSpeed * Mth.lerp(Mth.clamp((distance - 2.25D) / 6.75D, 0.0D, 1.0D), 0.6D, 1.3D);
    }

    @Override
    public void tick() {
        if (owner == null || mob.isSleeping()) return;
        mob.getLookControl().setLookAt(owner, 10.0F, mob.getMaxHeadXRot());
        double distance = mob.distanceTo(owner);
        farTicks = distance > 12.0D ? farTicks + 1 : 0;
        if ((distance > 24.0D || farTicks >= 100) && tryTeleport()) {
            farTicks = 0;
            mob.setSprinting(false);
            return;
        }
        currentSpeed += Mth.clamp(speedForDistance(distance, speed) - currentSpeed, -0.045D, 0.045D);
        mob.setSprinting(distance > (mob.isSprinting() ? 6.0D : 8.0D));
        mob.getNavigation().setSpeedModifier(currentSpeed);
        if (--repathTicks > 0) return;
        repathTicks = 8;
        // Approach a point beside the owner instead of continuously steering into their feet.
        Vec3 away = mob.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
        Vec3 destination = owner.position().add(away.scale(1.75D));
        if (lastDestination == null || lastDestination.distanceToSqr(destination) > 0.64D || mob.getNavigation().isDone()) {
            boolean moved = ZombieGirl.isSafeGroundDestination(BlockPos.containing(destination), mob.level())
                    && mob.getNavigation().moveTo(destination.x, destination.y, destination.z, currentSpeed);
            if (!moved) mob.getNavigation().moveTo(owner, currentSpeed);
            lastDestination = destination;
        }
    }

    private boolean tryTeleport() {
        if (mob.isSleeping() || !owner.onGround() || !mob.onGround()) return false;
        BlockPos origin = owner.blockPosition();
        for (int radius = 2; radius <= 4; radius++) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (Math.abs(x) != radius && Math.abs(z) != radius) continue;
                    for (int y = 0; y <= 2; y++) {
                        BlockPos feet = origin.offset(x, y, z);
                        if (!isSafe(feet)) continue;
                        mob.teleportTo(feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D);
                        mob.getNavigation().stop();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isSafe(BlockPos feet) {
        return ZombieGirl.isSafeGroundDestination(feet, mob.level())
                && mob.level().noCollision(mob, new AABB(feet).move(0.5D, 0.0D, 0.5D));
    }

    @Override
    public void stop() {
        owner = null;
        mob.setSprinting(false);
        mob.getNavigation().stop();
    }
}
