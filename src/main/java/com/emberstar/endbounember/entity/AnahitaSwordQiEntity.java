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
    /** 弹幕样式：星环为 360° 环绕、留出缺口的环形弹；扇符为瞄准当前站位展开的扇形弹。 */
    public static final int DANMAKU_RING = 0;
    public static final int DANMAKU_FAN = 1;
    private static final EntityDataAccessor<Boolean> DATA_DANMAKU = SynchedEntityData.defineId(
            AnahitaSwordQiEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_DANMAKU_PATTERN = SynchedEntityData.defineId(
            AnahitaSwordQiEntity.class, EntityDataSerializers.INT);
    private static final double DANMAKU_SPEED = 0.34D;
    private static final double DANMAKU_MAX_DISTANCE = 24.0D;
    private static final int DANMAKU_MAX_TICKS = 70;
    private static final float DANMAKU_DAMAGE = 10.0F;
    // 弹幕视为固定高度带内的点状弹体：侧向判定沿用玩家碰撞宽度，跳起也仍在判定带内。
    private static final double DANMAKU_HIT_MARGIN = 0.16D;
    private static final double DANMAKU_PLANE_HALF_HEIGHT = 1.6D;
    private static final DustParticleOptions RING_TRAIL =
            new DustParticleOptions(new Vector3f(0.35F, 0.9F, 1.0F), 0.55F);
    private static final DustParticleOptions FAN_TRAIL =
            new DustParticleOptions(new Vector3f(1.0F, 0.82F, 0.45F), 0.55F);
    private static final double SPEED = 0.9D;
    private static final double MAX_DISTANCE = 30.0D;
    private static final int MAX_TICKS = 40;
    private static final float DAMAGE = 22.0F;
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
            Vec3 direction, int pattern) {
        AnahitaSwordQiEntity qi = new AnahitaSwordQiEntity(ModEntities.ANAHITA_SWORD_QI.get(), level);
        qi.entityData.set(DATA_DANMAKU, true);
        qi.entityData.set(DATA_DANMAKU_PATTERN, pattern);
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

    public int getDanmakuPattern() {
        return this.entityData.get(DATA_DANMAKU_PATTERN);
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
            Vec3 step = this.getDeltaMovement();
            this.setPos(this.position().add(step));
            if (this.isDanmaku() && this.tickCount % 2 == 0) {
                // 纯客户端拖尾：沿来路留下同色微尘，弹体本身仍由渲染器绘制成发光光弹。
                Vec3 tail = this.position().subtract(step.scale(1.5D));
                this.level().addParticle(this.getDanmakuPattern() == DANMAKU_FAN ? FAN_TRAIL : RING_TRAIL,
                        tail.x, tail.y, tail.z, 0.0D, 0.0D, 0.0D);
            }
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
        Vec3 destination = blocked ? block.getLocation() : end;
        boolean hit;
        if (danmaku) {
            hit = touchesInDanmakuPlane(challenger, start, destination);
        } else {
            var box = challenger.getBoundingBox();
            Vec3 point = box.contains(start) ? start : box.clip(start, destination).orElse(null);
            hit = point != null && (!blocked || start.distanceToSqr(point) < start.distanceToSqr(destination));
        }
        if (hit) {
            this.discard();
            // 强化剑气不被触发它的近战挥击所留下的受击无敌帧吞掉。
            var source = !danmaku && this.empoweredMelee ? this.damageSources().source(MELEE_QI_DAMAGE, this, owner)
                    : this.damageSources().mobProjectile(this, owner);
            challenger.hurt(source, danmaku ? DANMAKU_DAMAGE : DAMAGE);
            return;
        }

        this.setPos(destination);
        this.distanceTraveled += step;
        if (blocked || this.distanceTraveled >= maxDistance || this.tickCount >= maxTicks) this.discard();
    }

    /** 弹幕在固定高度的水平带内判定：横向按玩家碰撞宽度算点与线段距离，跳起也无法越过。 */
    private static boolean touchesInDanmakuPlane(LivingEntity challenger, Vec3 from, Vec3 to) {
        double centerY = challenger.getY() + challenger.getBbHeight() * 0.5D;
        if (Math.abs(from.y - centerY) > DANMAKU_PLANE_HALF_HEIGHT) return false;
        double radius = challenger.getBbWidth() * 0.5D + DANMAKU_HIT_MARGIN;
        double px = challenger.getX(), pz = challenger.getZ();
        double dx = to.x - from.x, dz = to.z - from.z;
        double lengthSqr = dx * dx + dz * dz;
        double t = lengthSqr < 1.0E-7D ? 0.0D
                : Math.max(0.0D, Math.min(1.0D, ((px - from.x) * dx + (pz - from.z) * dz) / lengthSqr));
        double cx = from.x + dx * t, cz = from.z + dz * t;
        double ox = px - cx, oz = pz - cz;
        return ox * ox + oz * oz <= radius * radius;
    }

    static void sendQiParticle(ServerLevel level, Vec3 position) {
        level.sendParticles(QI_PARTICLE, position.x, position.y, position.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_DANMAKU, false);
        builder.define(DATA_DANMAKU_PATTERN, DANMAKU_RING);
    }

    // 仅在本次挑战存活，不写入存档。
    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
