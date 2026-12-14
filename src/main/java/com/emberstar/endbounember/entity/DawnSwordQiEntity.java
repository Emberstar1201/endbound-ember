package com.emberstar.endbounember.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 「刺破长夜的黎明」剑气视觉实体。
 *
 * 沿视线直线飞行、无重力、可穿透方块，伤害由施放方在释放瞬间结算；
 * 月牙形斩击由客户端渲染器随实体绘制，不再沿途反复生成粒子圆弧。
 */
public class DawnSwordQiEntity extends Projectile {
    private static final double SPEED = 1.2D;
    private static final EntityDataAccessor<Boolean> DATA_SOUL_FIRE =
            SynchedEntityData.defineId(DawnSwordQiEntity.class, EntityDataSerializers.BOOLEAN);

    private double maxDistance = 15.0D;
    private Vec3 startPos;

    public DawnSwordQiEntity(EntityType<? extends DawnSwordQiEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public DawnSwordQiEntity(Level level, LivingEntity owner, Vec3 pos, Vec3 direction, double maxDistance) {
        this(ModEntities.DAWN_SWORD_QI.get(), level);
        this.setOwner(owner);
        this.setPos(pos.x, pos.y, pos.z);
        this.setDeltaMovement(direction.normalize().scale(SPEED));
        this.maxDistance = maxDistance;
        this.startPos = pos;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SOUL_FIRE, false);
    }

    /** 是否使用蓝火配色。 */
    public boolean isSoulFire() {
        return this.entityData.get(DATA_SOUL_FIRE);
    }

    public void setSoulFire(boolean soulFire) {
        this.entityData.set(DATA_SOUL_FIRE, soulFire);
    }

    @Override
    public void tick() {
        this.baseTick();

        if (this.startPos == null) this.startPos = this.position();

        if (!this.level().isClientSide) {
            Entity owner = this.getOwner();
            if (owner != null && owner.isRemoved()) {
                this.discard();
                return;
            }
            // 只按飞行距离判定消失，穿透方块
            if (this.startPos.distanceToSqr(this.position()) >= this.maxDistance * this.maxDistance) {
                this.discard();
                return;
            }
        }

        this.move(MoverType.SELF, this.getDeltaMovement());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("QiMaxDistance", this.maxDistance);
        tag.putBoolean("QiSoulFire", this.isSoulFire());
        if (this.startPos != null) {
            tag.putDouble("QiStartX", this.startPos.x);
            tag.putDouble("QiStartY", this.startPos.y);
            tag.putDouble("QiStartZ", this.startPos.z);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.maxDistance = tag.getDouble("QiMaxDistance");
        this.setSoulFire(tag.getBoolean("QiSoulFire"));
        if (tag.contains("QiStartX")) {
            this.startPos = new Vec3(tag.getDouble("QiStartX"), tag.getDouble("QiStartY"), tag.getDouble("QiStartZ"));
        }
    }
}
