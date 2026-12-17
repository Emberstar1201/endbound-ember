package com.emberstar.endbounember.entity;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

import com.emberstar.endbounember.EndboundEmber;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class HandCrankWorkGoal extends Goal {
    private static final ResourceLocation HAND_CRANK = ResourceLocation.fromNamespaceAndPath("create", "hand_crank");
    private static final int SEARCH_RADIUS = 8;
    private static final int TURN_INTERVAL = 8;
    private static final double REACH_SQR = 6.25D;
    private static Method turnMethod;
    private static boolean incompatible;

    private final ZombieGirl girl;
    private BlockPos crank;
    private int nextAction;

    HandCrankWorkGoal(ZombieGirl girl) {
        this.girl = girl;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    void toggle(ServerPlayer owner) {
        if (crank != null) {
            clearAssignment();
            owner.displayClientMessage(Component.translatable("gui.endbound_ember.girl.crank.stopped"), true);
            return;
        }

        Level level = girl.level();
        BlockPos origin = girl.blockPosition();
        List<BlockPos> candidates = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-SEARCH_RADIUS, -SEARCH_RADIUS, -SEARCH_RADIUS),
                origin.offset(SEARCH_RADIUS, SEARCH_RADIUS, SEARCH_RADIUS))) {
            if (girl.position().distanceToSqr(Vec3.atCenterOf(pos)) <= SEARCH_RADIUS * SEARCH_RADIUS
                    && isCrank(level, pos) && level.mayInteract(owner, pos)) candidates.add(pos.immutable());
        }
        candidates.sort(Comparator.comparingDouble(pos -> girl.position().distanceToSqr(Vec3.atCenterOf(pos))));
        for (BlockPos pos : candidates) {
            if (!resolveTurnMethod(level.getBlockEntity(pos))) continue;
            if (findStation(pos) == null) continue;
            crank = pos;
            girl.setOrderedToSit(false);
            girl.setHandCrankJob(true);
            owner.displayClientMessage(Component.translatable("gui.endbound_ember.girl.crank.assigned",
                    pos.getX(), pos.getY(), pos.getZ()), true);
            return;
        }
        owner.displayClientMessage(Component.translatable(incompatible
                ? "gui.endbound_ember.girl.crank.incompatible" : "gui.endbound_ember.girl.crank.none"), true);
    }

    private BlockPos findStation(BlockPos pos) {
        Level level = girl.level();
        Direction facing = level.getBlockState(pos).getValue(BlockStateProperties.FACING);
        Vec3 handle = handlePosition(pos, facing);
        List<BlockPos> candidates = new ArrayList<>();
        for (BlockPos feet : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 1, 2))) {
            if (feet.equals(pos) || !level.hasChunkAt(feet) || !ZombieGirl.isSafeGroundDestination(feet, level)) continue;
            Vec3 base = Vec3.atBottomCenterOf(feet);
            Vec3 eyes = base.add(0, girl.getEyeHeight(), 0);
            if (canReach(eyes, pos, handle, facing)
                    && level.noCollision(girl, girl.getBoundingBox().move(base.subtract(girl.position())))) {
                candidates.add(feet.immutable());
            }
        }
        candidates.sort(Comparator.comparingDouble(feet -> Vec3.atBottomCenterOf(feet).distanceToSqr(handle)
                + 0.1D * Vec3.atBottomCenterOf(feet).distanceToSqr(girl.position())));
        for (BlockPos feet : candidates) {
            if (feet.equals(girl.blockPosition())) return feet;
            Path path = girl.getNavigation().createPath(feet, 0);
            if (path != null && path.canReach()) return feet;
        }
        return null;
    }

    private static boolean isCrank(Level level, BlockPos pos) {
        return level.hasChunkAt(pos) && BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).equals(HAND_CRANK);
    }

    private static Vec3 handlePosition(BlockPos pos, Direction facing) {
        return Vec3.atCenterOf(pos).relative(facing, 0.5D);
    }

    private boolean canReach(Vec3 eyes, BlockPos pos, Vec3 handle, Direction facing) {
        if (eyes.distanceToSqr(handle) > REACH_SQR
                || eyes.subtract(Vec3.atCenterOf(pos)).dot(Vec3.atLowerCornerOf(facing.getNormal())) < 0.0D) return false;
        var hit = girl.level().clip(new ClipContext(eyes, handle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, girl));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos);
    }

    void checkAssignment() {
        if (crank == null || girl.tickCount % 20 != 0) return;
        if (girl.isOrderedToSit() || !isCrank(girl.level(), crank) || !(girl.getOwnerPlayer() instanceof ServerPlayer owner)
                || !owner.isAlive() || owner.isSpectator() || owner.distanceToSqr(Vec3.atCenterOf(crank)) > 32 * 32
                || !girl.level().mayInteract(owner, crank)) clearAssignment();
    }

    private void clearAssignment() {
        crank = null;
        girl.setHandCrankJob(false);
    }

    @Override
    public boolean canUse() {
        return crank != null && !girl.isOrderedToSit() && !girl.isSleeping()
                && girl.getTarget() == null && girl.hurtTime == 0;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        nextAction = 0;
    }

    @Override
    public void tick() {
        if (!canUse() || --nextAction > 0) return;
        Level level = girl.level();
        if (!isCrank(level, crank) || !(girl.getOwnerPlayer() instanceof ServerPlayer owner)
                || !level.mayInteract(owner, crank)) {
            clearAssignment();
            return;
        }
        Direction facing = level.getBlockState(crank).getValue(BlockStateProperties.FACING);
        Vec3 handle = handlePosition(crank, facing);
        if (!girl.onGround() || girl.isInWater() || !canReach(girl.getEyePosition(), crank, handle, facing)) {
            if (girl.getNavigation().isDone()) {
                BlockPos station = findStation(crank);
                if (station == null || !girl.getNavigation().moveTo(station.getX() + 0.5D, station.getY(), station.getZ() + 0.5D, 1.0D)) {
                    clearAssignment();
                    owner.displayClientMessage(Component.translatable("gui.endbound_ember.girl.crank.none"), true);
                }
            }
            nextAction = TURN_INTERVAL;
            return;
        }
        girl.getNavigation().stop();
        girl.getLookControl().setLookAt(handle.x, handle.y, handle.z, 30.0F, girl.getMaxHeadXRot());
        BlockEntity blockEntity = level.getBlockEntity(crank);
        if (!turn(blockEntity)) {
            clearAssignment();
            return;
        }
        var state = level.getBlockState(crank);
        level.sendBlockUpdated(crank, state, state, Block.UPDATE_CLIENTS);
        if (girl instanceof HumanGirl) girl.swing(InteractionHand.MAIN_HAND, true);
        nextAction = TURN_INTERVAL;
    }

    @Override
    public void stop() {
        girl.getNavigation().stop();
    }

    private static boolean resolveTurnMethod(BlockEntity blockEntity) {
        if (incompatible || blockEntity == null) return false;
        if (turnMethod != null) return true;
        try {
            turnMethod = blockEntity.getClass().getMethod("turn", boolean.class);
            return true;
        } catch (NoSuchMethodException exception) {
            reportIncompatible(exception);
            return false;
        }
    }

    private static boolean turn(BlockEntity blockEntity) {
        if (!resolveTurnMethod(blockEntity)) return false;
        try {
            turnMethod.invoke(blockEntity, false);
            return true;
        } catch (ReflectiveOperationException | IllegalArgumentException exception) {
            reportIncompatible(exception);
            return false;
        }
    }

    private static void reportIncompatible(Exception exception) {
        incompatible = true;
        LogUtils.getLogger().warn("{}: 机械动力手摇曲柄接口不可用", EndboundEmber.MODID, exception);
    }
}
