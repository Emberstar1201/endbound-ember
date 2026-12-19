package com.emberstar.endbounember.entity;

import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 阿娜希塔的决斗剑气：只检查锁定的挑战者，并在撞到方块时消失。 */
public class AnahitaSwordQiEntity extends Entity {
    private static final EntityDataAccessor<Boolean> DATA_DANMAKU = SynchedEntityData.defineId(
            AnahitaSwordQiEntity.class, EntityDataSerializers.BOOLEAN);
    private static final double DANMAKU_SPEED = 0.34D;
    private static final double DANMAKU_MAX_DISTANCE = 24.0D;
    private static final int DANMAKU_MAX_TICKS = 70;
    private static final float DANMAKU_DAMAGE = 8.0F;
    private static final double SPEED = 0.9D;
    private static final double MAX_DISTANCE = 30.0D;
    private static final int MAX_TICKS = 40;
    private static final float DAMAGE = 18.0F;
    private static final ResourceKey<DamageType> MELEE_QI_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            EndboundEmber.id("anahita_melee_qi"));
    private static final DustParticleOptions QI_PARTICLE =
            new DustParticleOptions(new Vector3f(0.35F, 0.9F, 1.0F), 1.1F);

    private UUID ownerId;
    private UUID challengerId;
    private Vec3 direction = Vec3.ZERO;
    private double distanceTraveled;
    private boolean empoweredMelee;

    public AnahitaSwordQiEntity(EntityType<? extends AnahitaSwordQiEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    static AnahitaSwordQiEntity launch(ServerLevel level, Anahita owner, UUID challengerId, Vec3 origin, Vec3 direction) {
        return launch(level, owner, challengerId, origin, direction, false);
    }

    static AnahitaSwordQiEntity launchMelee(ServerLevel level, Anahita owner, UUID challengerId, Vec3 origin, Vec3 direction) {
        return launch(level, owner, challengerId, origin, direction, true);
    }

    static AnahitaSwordQiEntity launchDanmaku(ServerLevel level, Anahita owner, UUID challengerId, Vec3 origin,
            Vec3 direction) {
        AnahitaSwordQiEntity qi = new AnahitaSwordQiEntity(ModEntities.ANAHITA_SWORD_QI.get(), level);
        qi.entityData.set(DATA_DANMAKU, true);
        qi.ownerId = owner.getUUID();
        qi.challengerId = challengerId;
        qi.direction = direction.normalize();
        qi.setDeltaMovement(qi.direction.scale(DANMAKU_SPEED));
        qi.setPos(origin);
        return level.addFreshEntity(qi) ? qi : null;
    }

    public boolean isDanmaku() {
        return this.entityData.get(DATA_DANMAKU);
    }

    private static AnahitaSwordQiEntity launch(ServerLevel level, Anahita owner, UUID challengerId, Vec3 origin,
            Vec3 direction, boolean empoweredMelee) {
        AnahitaSwordQiEntity qi = new AnahitaSwordQiEntity(ModEntities.ANAHITA_SWORD_QI.get(), level);
        qi.empoweredMelee = empoweredMelee;
        qi.ownerId = owner.getUUID();
        qi.challengerId = challengerId;
        qi.direction = direction;
        // 原有服务端方向仍用于逐段判定；标准速度同步同时为客户端提供朝向和推进速度。
        qi.setDeltaMovement(direction.normalize().scale(SPEED));
        qi.setPos(origin);
        return level.addFreshEntity(qi) ? qi : null;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            // 普通 Entity 不会自动按速度移动；每 tick 本地推进，服务端位置包负责校正。
            this.setPos(this.position().add(this.getDeltaMovement()));
            return;
        }
        if (!(this.level() instanceof ServerLevel level)) return;
        boolean danmaku = this.isDanmaku();
        double speed = danmaku ? DANMAKU_SPEED : SPEED;
        double maxDistance = danmaku ? DANMAKU_MAX_DISTANCE : MAX_DISTANCE;
        int maxTicks = danmaku ? DANMAKU_MAX_TICKS : MAX_TICKS;
        if (this.tickCount > maxTicks || this.ownerId == null || this.challengerId == null
                || !(level.getEntity(this.ownerId) instanceof Anahita owner)
                || !(level.getEntity(this.challengerId) instanceof LivingEntity challenger)
                || (danmaku ? !owner.canDanmakuHit(challenger)
                        : !owner.canSwordQiHit(challenger, this.empoweredMelee))) {
            this.discard();
            return;
        }

        Vec3 start = this.position();
        double step = Math.min(speed, maxDistance - this.distanceTraveled);
        Vec3 end = start.add(this.direction.scale(step));
        if (danmaku) {
            // 检查整段覆盖的区块（包括对角跨界），再 clip，避免方块查询加载区块。
            int minChunkX = BlockPos.containing(Math.min(start.x, end.x), start.y, start.z).getX() >> 4;
            int maxChunkX = BlockPos.containing(Math.max(start.x, end.x), start.y, start.z).getX() >> 4;
            int minChunkZ = BlockPos.containing(start.x, start.y, Math.min(start.z, end.z)).getZ() >> 4;
            int maxChunkZ = BlockPos.containing(start.x, start.y, Math.max(start.z, end.z)).getZ() >> 4;
            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
                for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                    if (!level.hasChunk(chunkX, chunkZ)) {
                        this.discard();
                        return;
                    }
                }
            }
        }
        if (!level.hasChunkAt(BlockPos.containing(end))) {
            this.discard();
            return;
        }
        var block = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        boolean blocked = block.getType() == HitResult.Type.BLOCK;
        var box = danmaku ? challenger.getBoundingBox().inflate(0.16D) : challenger.getBoundingBox();
        Vec3 hit = box.contains(start) ? start : box.clip(start, end).orElse(null);
        if (hit != null && (!blocked || start.distanceToSqr(hit) < start.distanceToSqr(block.getLocation()))) {
            this.discard();
            // 强化剑气不被触发它的近战挥击所留下的受击无敌帧吞掉。
            var source = !danmaku && this.empoweredMelee ? this.damageSources().source(MELEE_QI_DAMAGE, this, owner)
                    : this.damageSources().mobProjectile(this, owner);
            challenger.hurt(source, danmaku ? DANMAKU_DAMAGE : DAMAGE);
            return;
        }

        Vec3 destination = blocked ? block.getLocation() : end;
        this.setPos(destination);
        this.distanceTraveled += step;
        if (blocked || this.distanceTraveled >= maxDistance || this.tickCount >= maxTicks) this.discard();
    }

    static void sendQiParticle(ServerLevel level, Vec3 position) {
        level.sendParticles(QI_PARTICLE, position.x, position.y, position.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_DANMAKU, false);
    }

    // 仅在本次挑战存活，不写入存档。
    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
