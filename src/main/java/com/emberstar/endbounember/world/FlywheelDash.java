package com.emberstar.endbounember.world;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.ZombieGirl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 钢筋铁骨（原「飞轮效应」）：内置能力，默认按键 R（可在按键绑定中修改）。
 * 朝准心方向高速突进，期间免疫伤害并可穿过生物；主动冲刺和动能余速均跟随三维视线，
 * 撞墙时立即进入收尾并恢复正常移动。
 * 强化点：扫掠命中、动能余速、动能冲击、动能释放。
 * 充能上限 8 层（需完成「绝处逢生」解锁，未解锁时为 3 层），每 12 秒恢复 1 层。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class FlywheelDash {
    private static final String TAG_ROOT = "FlywheelData";
    private static final String TAG_CHARGES = "charges";
    private static final String TAG_RECHARGE_START = "rechargeStart";
    /** 独立来源标记：键存在即表示冲刺接管无敌，值保存接管前的原始状态。 */
    private static final String TAG_DASH_WAS_INVULNERABLE = "FlywheelDashWasInvulnerable";

    /** 陆地冲刺距离（格）。 */
    private static final double DASH_DISTANCE = 15.0D;
    /** 空中冲刺距离（格）。 */
    private static final double AIR_DASH_DISTANCE = 30.0D;
    /** 完成「绝处逢生」后的充能上限：可连续使用八次。 */
    private static final int MAX_CHARGES = 8;
    /** 未完成「绝处逢生」时的充能上限：可连续使用三次。 */
    private static final int BASE_CHARGES = 3;
    /** 每 12 秒恢复 1 层充能。 */
    private static final int CHARGE_RECHARGE_TICKS = 240;
    /** 「绝处逢生」：BOSS 血量占比不高于该值时被冲击终结才算达成。 */
    private static final double EXECUTE_HEALTH_RATIO = 0.10D;
    /** 「绝处逢生」：生命上限达到该值的生物视作 BOSS（覆盖模组 BOSS）。 */
    private static final double BOSS_MAX_HEALTH = 150.0D;

    /** 每 tick 移动距离。 */
    private static final double DASH_SPEED = 1.5D;
    /** 最短冲刺时长，保证手感。 */
    private static final int MIN_DASH_TICKS = 4;

    /** 动能余速：冲刺结束后的滑行 tick 数。 */
    private static final int COAST_TICKS = 8;
    /** 动能余速：滑行初始速度相对冲刺速度的比例。 */
    private static final double COAST_SPEED_RATIO = 0.55D;
    /** 冲刺收尾的额外无敌帧。 */
    private static final int END_INVULNERABLE_TICKS = 30;
    /** 空中冲刺结束后的下坠缓冲 tick 数。 */
    private static final int AIR_RELEASE_BUFFER_TICKS = 4;
    /** 空中缓冲与动能余速允许的最大下坠速度。 */
    private static final double MAX_COAST_FALL_SPEED = -0.2D;

    /** 动能冲击：伤害区间（越早命中越高）。最大 20 点（10 颗心），随命中时机与多目标衰减。 */
    private static final double IMPACT_MIN_DAMAGE = 10.0D;
    private static final double IMPACT_MAX_DAMAGE = 20.0D;
    /** 动能冲击：额外击退强度。 */
    private static final double IMPACT_KNOCKBACK = 0.75D;
    /** 动能冲击：短暂减速时长（tick）。 */
    private static final int IMPACT_SLOWNESS_TICKS = 40;
    /** 动能冲击：多目标逐个衰减系数与下限。 */
    private static final double IMPACT_DECAY_PER_TARGET = 0.25D;
    private static final double IMPACT_DECAY_MIN = 0.35D;

    /** 动能释放：冲刺结束后的近战增伤窗口（tick）。 */
    private static final int RELEASE_WINDOW_TICKS = 40;
    /** 动能释放：首次近战伤害倍率。 */
    private static final float RELEASE_DAMAGE_MULTIPLIER = 1.5F;
    /** 动能释放：额外击退强度。 */
    private static final double RELEASE_KNOCKBACK = 0.8D;

    private static final Map<UUID, DashState> DASHING = new HashMap<>();
    /** 动能释放窗口剩余 tick，0/缺失表示不可用。 */
    private static final Map<UUID, Integer> RELEASE_WINDOWS = new HashMap<>();

    private FlywheelDash() {
    }

    /** 单次冲刺的运行时状态。 */
    private static final class DashState {
        private Vec3 direction;
        private final int totalTicks;
        private final boolean wasInvulnerable;
        private final Set<UUID> hitEntities = new HashSet<>();
        private int ticksElapsed;
        private int coastTicks;
        private int endInvulnerableTicks;
        private int airReleaseBufferTicks;
        private boolean ending;

        private DashState(Vec3 direction, int totalTicks, boolean wasInvulnerable) {
            this.direction = direction;
            this.totalTicks = totalTicks;
            this.wasInvulnerable = wasInvulnerable;
        }
    }

    /** 客户端按键请求入口：校验通过后消耗一层充能开始冲刺。 */
    public static void tryDash(ServerPlayer player) {
        DashState previous = DASHING.get(player.getUUID());
        // 运行时丢失后先恢复持久化的原值，避免把残留无敌记作新冲刺的初始状态。
        if (previous == null) restoreDashInvulnerability(player);
        if (!Config.FLYWHEEL_DASH_ENABLED.get()) return;
        if (player.isPassenger()) return;

        int charges = chargeCount(player);
        if (charges <= 0) {
            player.displayClientMessage(
                    Component.translatable("endbound_ember.flywheel_effect.cooldown_active")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        // 满层时按下第一次冲刺才开始计算充能，避免空闲时白白消耗计时
        if (charges >= maxCharges(player)) setRechargeStart(player, player.level().getGameTime());
        setChargeCount(player, charges - 1);

        Vec3 direction = player.getLookAngle();
        double dashDistance = player.onGround() ? DASH_DISTANCE : AIR_DASH_DISTANCE;
        int totalTicks = Math.max(MIN_DASH_TICKS,
                (int) Math.ceil(dashDistance / DASH_SPEED));

        // 冲刺途中再次起跳时沿用最初的无敌状态，避免把冲刺自身提供的无敌当成原有状态，
        // 否则收尾时不会解除无敌，玩家会永久保持无敌并导致怪物无法锁定。
        boolean wasInvulnerable = previous != null ? previous.wasInvulnerable : player.isInvulnerable();
        // 必须在首次 applyMotion 设置无敌前写入；连冲不覆盖最初的状态。
        CompoundTag persistentData = player.getPersistentData();
        if (!persistentData.contains(TAG_DASH_WAS_INVULNERABLE)) {
            persistentData.putBoolean(TAG_DASH_WAS_INVULNERABLE, wasInvulnerable);
        }
        DashState state = new DashState(direction, totalTicks, wasInvulnerable);
        DASHING.put(player.getUUID(), state);

        if (com.emberstar.endbounember.item.StardustWitchHaloEvents.wearingStardustHalo(player)
                && player.serverLevel().random.nextBoolean()) {
            com.emberstar.endbounember.entity.StardustBlackHoleEntity.spawnAt(player);
        }

        applyMotion(player, direction.scale(DASH_SPEED));
        spawnBurstParticles(player.serverLevel(), player);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        if (!player.isAlive()) {
            clearDashState(player);
            return;
        }

        DashState state = DASHING.get(player.getUUID());
        if (state != null) {
            updateDash(player, state);
        } else {
            restoreDashInvulnerability(player);
        }
        tickReleaseWindow(player);
        tickRecharge(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clearDashState(player);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clearDashState(player);
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        // 登录得到的是新玩家对象，先清除同 UUID 的旧运行态，不能将旧冲刺续到新对象上。
        clearDashState(player);
    }

    private static void clearDashState(ServerPlayer player) {
        DASHING.remove(player.getUUID());
        RELEASE_WINDOWS.remove(player.getUUID());
        restoreDashInvulnerability(player);
    }

    private static void restoreDashInvulnerability(ServerPlayer player) {
        CompoundTag persistentData = player.getPersistentData();
        // 只恢复本能力明确接管过的状态；无标记的旧残留或其他来源无敌均不猜测处理。
        if (!persistentData.contains(TAG_DASH_WAS_INVULNERABLE)) return;
        player.setInvulnerable(persistentData.getBoolean(TAG_DASH_WAS_INVULNERABLE));
        persistentData.remove(TAG_DASH_WAS_INVULNERABLE);
    }

    private static void updateDash(ServerPlayer player, DashState state) {
        if (state.ending) {
            state.endInvulnerableTicks++;
            player.setInvulnerable(true);
            if (state.airReleaseBufferTicks > 0) {
                if (player.onGround()) {
                    state.airReleaseBufferTicks = 0;
                } else {
                    Vec3 velocity = player.getDeltaMovement();
                    if (velocity.y < MAX_COAST_FALL_SPEED) {
                        player.setDeltaMovement(velocity.x, MAX_COAST_FALL_SPEED, velocity.z);
                        player.hurtMarked = true;
                    }
                    state.airReleaseBufferTicks--;
                }
            }
            if (state.endInvulnerableTicks >= END_INVULNERABLE_TICKS) {
                stopDash(player);
            }
            return;
        }

        // 主动冲刺和余速都跟随三维视线，垂直俯仰不再被压成水平移动。
        state.direction = player.getLookAngle();
        // 客户端可能已经把位置截在墙边，服务端未必记录到水平碰撞。
        // 沿冲刺方向检查贴近的方块碰撞形状，受阻时直接交还移动控制。
        Vec3 horizontalProbe = new Vec3(state.direction.x, 0.0D, state.direction.z).scale(0.08D);
        if (horizontalProbe.lengthSqr() > 1.0E-8D) {
            Vec3 allowed = Entity.collideBoundingBox(player, horizontalProbe, player.getBoundingBox(),
                    player.level(), List.of());
            if (allowed.distanceToSqr(horizontalProbe) > 1.0E-8D) {
                beginEnding(player, state, false);
                return;
            }
        }

        // 冲刺位移结束，进入动能余速滑行
        if (state.ticksElapsed >= state.totalTicks) {
            updateCoast(player, state);
            return;
        }

        state.ticksElapsed++;

        Vec3 movement = state.direction.scale(DASH_SPEED);
        applyMotion(player, movement);
        damageCollidedEntities(player, state, movement);
        spawnDashParticles(player.serverLevel(), player, state);

        if (state.ticksElapsed % 4 == 0) {
            ServerLevel level = player.serverLevel();
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS,
                    0.6F, 1.0F + level.random.nextFloat() * 0.3F);
        }
    }

    /** 动能余速：冲刺结束后保留一部分速度并逐步衰减，便于衔接跳跃与墙跳。 */
    private static void updateCoast(ServerPlayer player, DashState state) {
        state.coastTicks++;
        if (state.coastTicks > COAST_TICKS) {
            beginEnding(player, state, true);
            return;
        }

        double ratio = COAST_SPEED_RATIO * (1.0D - (double) state.coastTicks / COAST_TICKS);
        Vec3 movement = state.direction.scale(DASH_SPEED * ratio);
        // 超过下坠速度上限时等比缩放整个速度向量，保持滑行方向。
        if (movement.y < MAX_COAST_FALL_SPEED) {
            movement = movement.scale(MAX_COAST_FALL_SPEED / movement.y);
        }
        applyMotion(player, movement);
        damageCollidedEntities(player, state, movement);
    }

    /**
     * 扫掠命中：沿本 tick 的位移路径采样检测，避免高速移动直接穿过生物导致漏判。
     */
    private static void damageCollidedEntities(ServerPlayer player, DashState state, Vec3 movement) {
        if (movement.lengthSqr() < 1.0E-6D) return;

        Vec3 start = player.position();
        Vec3 end = start.add(movement);
        AABB area = new AABB(start, end).inflate(1.5D);

        for (LivingEntity target : player.serverLevel().getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != player && entity.isAlive()
                        && !state.hitEntities.contains(entity.getUUID())
                        && !isDashDamageImmune(entity))) {
            if (!sweepsPast(start, end, target)) continue;

            float damage = impactDamage(state);
            double healthRatio = target.getHealth() / Math.max(1.0F, target.getMaxHealth());
            if (target.hurt(player.damageSources().source(
                    net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD, player), damage)) {
                // 沿冲刺方向击退并附加短暂减速
                Vec3 dir = state.direction;
                target.push(dir.x * IMPACT_KNOCKBACK, 0.28D, dir.z * IMPACT_KNOCKBACK);
                target.hurtMarked = true;
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        IMPACT_SLOWNESS_TICKS, 1), player);
                state.hitEntities.add(target.getUUID());

                if (!target.isAlive()) tryAwardLastStand(player, target, healthRatio);
            }
        }
    }

    /** 采样判断位移路径是否穿过目标包围盒。 */
    private static boolean sweepsPast(Vec3 start, Vec3 end, LivingEntity target) {
        AABB box = target.getBoundingBox().inflate(0.2D);
        Vec3 from = start.add(0.0D, 0.9D, 0.0D);
        Vec3 to = end.add(0.0D, 0.9D, 0.0D);
        int steps = Mth.clamp(Mth.ceil(from.distanceTo(to) / 0.4D), 2, 32);
        for (int i = 0; i <= steps; i++) {
            Vec3 point = from.lerp(to, (double) i / steps);
            if (box.distanceToSqr(point) < 0.36D) return true;
        }
        return false;
    }

    /**
     * 钢筋铁骨冲撞伤害专用保护判定。
     * 仅保护：玩家、模组三少女（丧尸娘/溺尸娘/幸存者少女）、车万女仆（含野生与驯服，不含敌对女仆妖精）、已认主的生物。
     * 注意：不复用通用范围伤害保护（FriendlyMobs），否则村民、铁傀儡等被动生物也会被冲撞豁免。
     */
    private static boolean isDashDamageImmune(LivingEntity target) {
        if (target instanceof Player) return true;
        // 模组三少女（丧尸娘/溺尸娘/幸存者少女）
        if (target instanceof ZombieGirl) return true;
        // 车万女仆（野生与驯服均保护；敌对女仆妖精 touhou_little_maid:fairy 不保护）
        if (ZombieGirl.isProtectedMaid(target.getType())) return true;
        // 已驯服的宠物与坐骑（狼、猫、马、驴、羊驼等）
        return target instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null;
    }

    /** 动能冲击伤害：冲刺越早命中越高，多目标依次衰减。 */
    private static float impactDamage(DashState state) {
        double progress = Mth.clamp((double) state.ticksElapsed / Math.max(1, state.totalTicks), 0.0D, 1.0D);
        double base = Mth.lerp(1.0D - progress, IMPACT_MIN_DAMAGE, IMPACT_MAX_DAMAGE);
        double decay = Math.max(IMPACT_DECAY_MIN, 1.0D - IMPACT_DECAY_PER_TARGET * state.hitEntities.size());
        return (float) (base * decay);
    }

    /** 进入收尾阶段：保留短暂无敌，并开启动能释放窗口。 */
    private static void beginEnding(ServerPlayer player, DashState state, boolean allowAirReleaseBuffer) {
        state.ending = true;
        state.endInvulnerableTicks = 0;
        state.airReleaseBufferTicks = allowAirReleaseBuffer && !player.onGround()
                ? AIR_RELEASE_BUFFER_TICKS
                : 0;
        RELEASE_WINDOWS.put(player.getUUID(), RELEASE_WINDOW_TICKS);
        player.displayClientMessage(
                Component.translatable("endbound_ember.flywheel_effect.release_ready")
                        .withStyle(ChatFormatting.AQUA),
                true);
    }

    /** 动能释放：冲刺结束后的首次近战命中获得增伤与额外击退。 */
    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (!(event.getSource().getDirectEntity() instanceof ServerPlayer player)) return;
        if (event.getSource().getEntity() != player) return;

        LivingEntity target = event.getEntity();
        if (target == player || target.level() != player.level()) return;

        Integer remaining = RELEASE_WINDOWS.get(player.getUUID());
        if (remaining == null || remaining <= 0) return;
        RELEASE_WINDOWS.remove(player.getUUID());

        event.setNewDamage(event.getNewDamage() * RELEASE_DAMAGE_MULTIPLIER);

        Vec3 look = player.getLookAngle();
        target.push(look.x * RELEASE_KNOCKBACK, 0.32D, look.z * RELEASE_KNOCKBACK);
        target.hurtMarked = true;

        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.CRIT,
                target.getX(), target.getY() + target.getBbHeight() * 0.6D, target.getZ(),
                12, 0.4D, 0.4D, 0.4D, 0.2D);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    private static void tickReleaseWindow(ServerPlayer player) {
        Integer remaining = RELEASE_WINDOWS.get(player.getUUID());
        if (remaining == null) return;
        if (remaining <= 1) {
            RELEASE_WINDOWS.remove(player.getUUID());
        } else {
            RELEASE_WINDOWS.put(player.getUUID(), remaining - 1);
        }
    }

    private static void stopDash(ServerPlayer player) {
        DASHING.remove(player.getUUID());
        restoreDashInvulnerability(player);

        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                player.getX(), player.getY() + 0.8D, player.getZ(),
                10, 0.3D, 0.3D, 0.3D, 0.05D);
    }

    private static void applyMotion(ServerPlayer player, Vec3 movement) {
        player.setDeltaMovement(movement);
        if (player.isSprinting()) {
            player.getFoodData().setExhaustion(Math.max(0.0F, player.getFoodData().getExhaustionLevel() - 0.1F));
        }
        player.setInvulnerable(true);
        // 告知客户端位置已被服务端修正，避免被判定为异常移动
        player.hurtMarked = true;
    }

    private static void spawnDashParticles(ServerLevel level, ServerPlayer player, DashState state) {
        double x = player.getX();
        double y = player.getY() + 0.8D;
        double z = player.getZ();

        double angle = state.ticksElapsed * 0.8D;
        double radius = 0.6D;

        level.sendParticles(ParticleTypes.END_ROD,
                x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius,
                1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                x + Math.cos(angle + Math.PI) * radius, y, z + Math.sin(angle + Math.PI) * radius,
                1, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    private static void spawnBurstParticles(ServerLevel level, ServerPlayer player) {
        level.sendParticles(ParticleTypes.END_ROD,
                player.getX(), player.getY() + 0.8D, player.getZ(),
                20, 0.5D, 0.5D, 0.5D, 0.1D);
    }

    /** 完成「绝处逢生」后充能上限提升到 3 层，否则保持单层。 */
    private static int maxCharges(ServerPlayer player) {
        return ModAdvancements.hasDone(player, ModAdvancements.LAST_STAND) ? MAX_CHARGES : BASE_CHARGES;
    }

    /** 充能层数与计时起点保存在玩家持久化数据中，跨维度与重生都能保留。 */
    private static int chargeCount(ServerPlayer player) {
        CompoundTag data = player.getPersistentData().getCompound(TAG_ROOT);
        int max = maxCharges(player);
        return data.contains(TAG_CHARGES) ? Mth.clamp(data.getInt(TAG_CHARGES), 0, max) : max;
    }

    private static void setChargeCount(ServerPlayer player, int charges) {
        CompoundTag data = player.getPersistentData().getCompound(TAG_ROOT);
        data.putInt(TAG_CHARGES, Mth.clamp(charges, 0, maxCharges(player)));
        player.getPersistentData().put(TAG_ROOT, data);
    }

    private static long rechargeStart(Player player) {
        CompoundTag data = player.getPersistentData().getCompound(TAG_ROOT);
        return data.contains(TAG_RECHARGE_START) ? data.getLong(TAG_RECHARGE_START)
                : player.level().getGameTime();
    }

    private static void setRechargeStart(Player player, long time) {
        CompoundTag data = player.getPersistentData().getCompound(TAG_ROOT);
        data.putLong(TAG_RECHARGE_START, time);
        player.getPersistentData().put(TAG_ROOT, data);
    }

    /** 每 12 秒恢复 1 层充能，恢复后提示当前层数。 */
    private static void tickRecharge(ServerPlayer player) {
        if (!Config.FLYWHEEL_DASH_ENABLED.get()) return;

        int max = maxCharges(player);
        int charges = chargeCount(player);
        if (charges >= max) return;

        long start = rechargeStart(player);
        long elapsed = player.level().getGameTime() - start;
        if (elapsed < CHARGE_RECHARGE_TICKS) return;

        int gained = (int) Math.min(max - charges, elapsed / CHARGE_RECHARGE_TICKS);
        int after = charges + gained;
        setChargeCount(player, after);
        setRechargeStart(player, start + (long) gained * CHARGE_RECHARGE_TICKS);

        if (after >= max) {
            player.displayClientMessage(
                    Component.translatable("endbound_ember.flywheel_effect.ready")
                            .withStyle(ChatFormatting.GREEN),
                    true);
        } else {
            player.displayClientMessage(
                    Component.translatable("endbound_ember.flywheel_effect.charge", after, max)
                            .withStyle(ChatFormatting.AQUA),
                    true);
        }
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 2.0F);
    }

    /** 「绝处逢生」：BOSS 残血时被钢筋铁骨的冲击终结。 */
    private static void tryAwardLastStand(ServerPlayer player, LivingEntity target, double healthRatio) {
        if (healthRatio > EXECUTE_HEALTH_RATIO || !isBoss(target)) return;
        ModAdvancements.award(player, ModAdvancements.LAST_STAND);
    }

    /** 原版 BOSS 或生命上限足够高的生物都算 BOSS，便于覆盖模组 BOSS。 */
    private static boolean isBoss(LivingEntity entity) {
        return entity instanceof EnderDragon
                || entity instanceof WitherBoss
                || entity instanceof Warden
                || entity.getMaxHealth() >= BOSS_MAX_HEALTH;
    }
}
