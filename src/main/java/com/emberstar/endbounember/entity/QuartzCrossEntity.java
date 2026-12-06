package com.emberstar.endbounember.entity;

import java.util.UUID;

import org.joml.Vector3f;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 阿娜希塔的临时石英十字架；只提供力场查询，技能调度由所有者负责。 */
public class QuartzCrossEntity extends Entity {
    public static final double FIELD_RADIUS = 4.0D;
    private static final int DESTRUCTION_DELAY = 80;
    private static final int MAX_FALL_TICKS = 200;
    private static final byte LAND_EVENT = 60;
    private static final byte BREAK_EVENT = 61;
    private static final EntityDataAccessor<Boolean> LANDED = SynchedEntityData.defineId(
            QuartzCrossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DESTRUCTION_WARNING = SynchedEntityData.defineId(
            QuartzCrossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions FIELD_PARTICLE = new DustParticleOptions(
            new Vector3f(0.82F, 0.94F, 1.0F), 0.85F);
    private static final DustParticleOptions WARNING_PARTICLE = new DustParticleOptions(
            new Vector3f(1.0F, 0.55F, 0.3F), 1.1F);

    // 仅服务端读写，不存盘、不同步，也不保留所有者实体的强引用。
    private UUID ownerUuid;
    private int groundedTicks;
    private int fallingTicks;

    public QuartzCrossEntity(EntityType<? extends QuartzCrossEntity> type, Level level) {
        super(type, level);
        // 必须保留方块碰撞，不能设置 noPhysics。
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(LANDED, false);
        builder.define(DESTRUCTION_WARNING, false);
    }

    public void setOwner(Anahita owner) {
        if (!this.level().isClientSide) {
            this.ownerUuid = owner.getUUID();
        }
    }

    public boolean belongsTo(Anahita owner) {
        return !this.level().isClientSide && this.ownerUuid != null
                && owner.level() == this.level() && this.ownerUuid.equals(owner.getUUID());
    }

    /** 同一维度、水平圆形半径 4 格、与落地点垂直距离不超过 3 格。 */
    public boolean protects(Player player) {
        if (this.isRemoved() || !this.hasLanded() || player.level() != this.level()
                || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        double dx = player.getX() - this.getX();
        double dz = player.getZ() - this.getZ();
        return dx * dx + dz * dz <= FIELD_RADIUS * FIELD_RADIUS
                && Math.abs(player.getY() - this.getY()) <= 3.0D;
    }

    /** 连续落地满 80 tick 后允许所有者破坏；计时只在服务端维护。 */
    public boolean canBeDestroyed() {
        return !this.level().isClientSide && !this.isRemoved()
                && this.hasLanded() && this.groundedTicks >= DESTRUCTION_DELAY;
    }

    public void setDestructionWarning(boolean warning) {
        if (!this.level().isClientSide) {
            this.entityData.set(DESTRUCTION_WARNING, warning);
        }
    }

    public boolean hasLanded() {
        return this.entityData.get(LANDED);
    }

    public boolean isDestructionWarning() {
        return this.entityData.get(DESTRUCTION_WARNING);
    }

    public void destroyByOwner(Anahita owner) {
        if (this.level() instanceof ServerLevel serverLevel && this.belongsTo(owner)
                && owner.isAlive() && owner.isInBattle() && this.canBeDestroyed()) {
            serverLevel.broadcastEntityEvent(this, BREAK_EVENT);
            this.discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            if (this.hasLanded()) {
                this.spawnFieldRing();
            }
            return;
        }
        if (!(this.level() instanceof ServerLevel serverLevel)) return;
        Entity owner = this.ownerUuid == null ? null : serverLevel.getEntity(this.ownerUuid);
        if (!(owner instanceof Anahita anahita) || !anahita.isAlive() || !anahita.isInBattle()
                || this.getY() < this.level().getMinBuildHeight() - 16.0D
                || this.getY() > this.level().getMaxBuildHeight() + 128.0D
                || !this.level().getWorldBorder().isWithinBounds(this.blockPosition())) {
            this.discard();
            return;
        }

        boolean wasLanded = this.hasLanded();
        // 落地后仍探测支撑；地板消失时继续下落，不遗留悬空力场。
        if (wasLanded && !this.level().getBlockState(this.blockPosition().below()).isSolidRender(this.level(), this.blockPosition().below())) {
            this.setOnGround(false);
        }
        double velocityY = Math.max(-1.5D, this.getDeltaMovement().y - 0.08D);
        this.setDeltaMovement(0.0D, velocityY, 0.0D);
        this.move(MoverType.SELF, this.getDeltaMovement());
        boolean landed = this.onGround();
        this.entityData.set(LANDED, landed);
        if (landed) {
            this.setDeltaMovement(Vec3.ZERO);
            this.fallingTicks = 0;
            if (wasLanded) {
                this.groundedTicks++;
            } else {
                this.groundedTicks = 0;
                serverLevel.broadcastEntityEvent(this, LAND_EVENT);
            }
        } else {
            this.groundedTicks = 0;
            if (++this.fallingTicks >= MAX_FALL_TICKS) {
                this.discard();
            }
        }
    }

    /** 每 tick 8 个粒子，四帧覆盖 32 个圆周采样点；不发送持续粒子包。 */
    private void spawnFieldRing() {
        DustParticleOptions particle = this.isDestructionWarning() ? WARNING_PARTICLE : FIELD_PARTICLE;
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2.0D * (i * 4 + (this.tickCount & 3)) / 32.0D;
            this.level().addParticle(particle,
                    this.getX() + Math.cos(angle) * FIELD_RADIUS, this.getY() + 0.08D,
                    this.getZ() + Math.sin(angle) * FIELD_RADIUS, 0.0D, 0.0D, 0.0D);
        }
        if (this.isDestructionWarning() && this.tickCount % 4 == 0) {
            this.level().addParticle(ParticleTypes.ELECTRIC_SPARK,
                    this.getX(), this.getY() + 1.8D, this.getZ(), 0.0D, 0.02D, 0.0D);
        }
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == LAND_EVENT || event == BREAK_EVENT) {
            if (!this.level().isClientSide) return;
            boolean broken = event == BREAK_EVENT;
            BlockParticleOption quartz = new BlockParticleOption(
                    ParticleTypes.BLOCK, Blocks.QUARTZ_BLOCK.defaultBlockState());
            for (int i = 0; i < (broken ? 32 : 20); i++) {
                this.level().addParticle(quartz,
                        this.getX() + (this.random.nextDouble() - 0.5D) * (broken ? 1.3D : 0.6D),
                        this.getY() + (broken ? this.random.nextDouble() * 2.5D : 0.1D),
                        this.getZ() + (this.random.nextDouble() - 0.5D) * 0.6D,
                        (this.random.nextDouble() - 0.5D) * 0.2D, 0.08D,
                        (this.random.nextDouble() - 0.5D) * 0.2D);
            }
            for (int i = 0; i < 16; i++) {
                double angle = Math.PI * 2.0D * i / 16.0D;
                this.level().addParticle(broken ? ParticleTypes.END_ROD : FIELD_PARTICLE,
                        this.getX() + Math.cos(angle) * (broken ? 0.5D : FIELD_RADIUS),
                        this.getY() + (broken ? 1.2D : 0.1D),
                        this.getZ() + Math.sin(angle) * (broken ? 0.5D : FIELD_RADIUS),
                        Math.cos(angle) * 0.04D, 0.025D, Math.sin(angle) * 0.04D);
            }
        } else {
            super.handleEntityEvent(event);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(FIELD_RADIUS + 0.25D, 0.5D, FIELD_RADIUS + 0.25D);
    }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean canBeHitByProjectile() { return false; }

    @Override
    public boolean isAttackable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean canBeCollidedWith() { return false; }

    @Override
    public boolean canCollideWith(Entity other) { return false; }

    @Override
    public void push(Entity other) { }

    @Override
    public boolean hurt(DamageSource source, float amount) { return false; }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) { }
}
