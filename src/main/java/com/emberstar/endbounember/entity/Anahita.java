package com.emberstar.endbounember.entity;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.enchantment.DawnEnchantment;
import com.emberstar.endbounember.item.AnahitaFirstlightLiddellItem;
import com.emberstar.endbounember.item.DawnAmuletItem;
import com.emberstar.endbounember.item.DawnBreakBowItem;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;
import com.emberstar.endbounember.mixin.RangedAttributeAccessor;

import net.minecraft.ChatFormatting;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** 圣女·阿娜希塔：在决斗中每轮并行执行多条戒律。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public class Anahita extends PathfinderMob implements Enemy {
    private static final double MAX_HEALTH = 2750.0D;
    private static final double ARMOR = 50.0D;
    private static final float DAMAGE_REDUCTION = 0.30F;
    private static final float DAMAGE_CAP = 150.0F;
    private static final double FOLLOW_RANGE = 40.0D;
    private static final double RANGED_RANGE = 24.0D;
    /** 距离切换留出滞回，避免边界处反复切换武器。 */
    private static final double RANGED_ENTER_RANGE = 6.0D;
    private static final double MELEE_ENTER_RANGE = 4.0D;
    private static final int MELEE_COOLDOWN = 24;
    private static final int RANGED_COOLDOWN = 50;
    private static final int CHARGE_TICKS = 30;
    private static final double ARROW_DAMAGE = 12.0D;
    private static final int MARK_WARNING_TICKS = 30;
    private static final double MARK_RADIUS = 2.0D;
    private static final double MARK_VERTICAL_TOLERANCE = 2.0D;
    private static final int SWORD_QI_CHARGE_TICKS = 15;
    private static final int SWORD_QI_COOLDOWN = 140;

    private static final int RECOVERY_INTERVAL = 20;
    private static final float RECOVERY_AMOUNT = 15.0F;
    private static final int NPC_HEROBRINE_RECOVERY_DELAY = 80;
    private static final float NPC_HEROBRINE_DAMAGE_MULTIPLIER = 10.0F;
    private static final String RECOVERY_TAG = "AnahitaRecoveryTicks";
    private static final String EMPOWERED_TAG = "AnahitaEmpowered";
    private static final int SHOCKWAVE_WARNING_TICKS = 30;
    private static final int SHOCKWAVE_EXPANSION_TICKS = 10;
    private static final int SHOCKWAVE_COOLDOWN = 120;
    private static final float SHOCKWAVE_DAMAGE = 12.0F;
    private static final double SHOCKWAVE_TRIGGER_RANGE = 6.0D;
    private static final double SHOCKWAVE_RADIUS = 10.0D;
    private static final double SHOCKWAVE_HORIZONTAL_IMPULSE = 1.4D;
    private static final double SHOCKWAVE_VERTICAL_IMPULSE = 0.45D;
    private static final int SKILL_CROSS = 1, SKILL_ECHO = 2, SKILL_PRAYER = 3, SKILL_CAGE = 4,
            SKILL_DANMAKU = 5;
    private static final int SKILL_WARNING = 1, SKILL_EXECUTE = 2, SKILL_RECOVER = 3;
    private static final int[] SKILL_COOLDOWNS = {0, 240, 220, 260, 280, 360};
    private static final int DANMAKU_WARNING_TICKS = 30;
    private static final int DANMAKU_RECOVERY_TICKS = 80;
    // 星环：12 等分中空出连续 3 格，剩 9 发环绕一圈；缺口中心相对朝玩家方向偏 90°，缺口宽 120°。
    private static final int DANMAKU_RING_COUNT = 9;
    private static final double DANMAKU_RING_STEP_DEGREES = 30.0D;
    private static final double DANMAKU_RING_START_DEGREES = 60.0D;
    private static final double DANMAKU_RING_GAP_SIDE_DEGREES = 90.0D;
    // 扇符：以朝玩家方向为中心的 5 发扇形，间隔 16°，总共 64°，保持弹与弹之间可穿过。
    private static final int[] DANMAKU_FAN_ANGLES = {-32, -16, 0, 16, 32};
    private static final net.minecraft.core.particles.DustParticleOptions DANMAKU_WARNING_PARTICLE =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.35F, 0.9F, 1.0F), 0.7F);
    private static final net.minecraft.core.particles.DustParticleOptions DANMAKU_FAN_WARNING_PARTICLE =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1.0F, 0.82F, 0.45F), 0.7F);
    private static final double SKILL_HEIGHT = 2.0D;

    private static final String STATE_TAG = "AnahitaState";
    private static final String CHALLENGER_TAG = "AnahitaChallenger";
    private static final int STATE_IDLE = 0;
    private static final int STATE_FIGHTING = 1;
    private static final int LEGACY_STATE_REWARD = 2;
    private static final int LEGACY_STATE_REWARDED = 3;
    private static final int STATE_PREPARING = 4;
    private static final int PREPARATION_TICKS = 50;
    private static final int ABANDONED_TICKS = 20 * 60;
    private static final int LOCK_WARNING_TICKS = 20;
    // 按 I–XIV 索引；只有 II、III、VIII 和 XIII 可以提前切换。
    private static final int[] DISCIPLINE_MIN_TICKS = {0, 100, 80, 80, 120, 60, 100, 80, 80, 100, 100, 100, 120, 60, 100};
    private static final int[] DISCIPLINE_MAX_TICKS = {0, 100, 120, 120, 120, 60, 100, 80, 120, 100, 100, 100, 120, 120, 100};
    public static final int ALL_DISCIPLINES_MASK = (1 << (DISCIPLINE_MIN_TICKS.length - 1)) - 1;
    private static final int EARLY_SWITCH_TICKS = 80;
    private static final int ABSORPTION_EARLY_SWITCH_TICKS = 60;
    private static final float DISCIPLINE_ABSORPTION = 60.0F;
    private static final int SPECIAL_WARNING_TICKS = 30;
    private static final int ARROW_RELEASE_INTERVAL = 8;
    private static final int BURST_ARROW_COUNT = 3;
    private static final int COUNTER_COOLDOWN_TICKS = 60;
    private static final int CROSS_COUNT = 3;
    private static final int CROSS_REPLENISH_TICKS = 300;
    private static final int CROSS_WARNING_TICKS = 30;
    private static final int CROSS_DESTROY_COOLDOWN = 100;
    private static final int ITEM_USE_INTERRUPT_TICKS = 10;
    private static final double COUNTER_RADIUS = 4.0D;
    private static final ResourceLocation FINAL_SPEED_ID = EndboundEmber.id("anahita_final_speed");
    private static final ResourceLocation SONNET_MAX_HEALTH_ID = EndboundEmber.id("anahita_sonnet_max_health");
    private static final String PASSIVE_KEY = "entity.endbound_ember.anahita.passive.";

    private static final EntityDataAccessor<Boolean> DATA_RANGED_STANCE = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_CHARGING = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SWORD_QI_CHARGING = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_IN_BATTLE = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Boolean> DATA_DANMAKU_WARNING = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<org.joml.Vector3f> DATA_DANMAKU_DIRECTION = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3f> DATA_DANMAKU_ORIGIN = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_DANMAKU_PATTERN = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Boolean> DATA_EMPOWERED = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ACTIVE_DISCIPLINES = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_ATTACK_LOCK = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_CROSS_IMMUNITY = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> DATA_CHALLENGER = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final String CONTROL_MODIFIER_PREFIX = "anahita_control/";

    @Nullable
    private LivingEntity controlledPlayer;

    private static final int NPC_TRUCE_TICKS = 200;
    private static final String NPC_TRUCE_TAG = "AnahitaNpcTruceTicks";
    private static final EntityDataAccessor<Boolean> DATA_NPC_COMBAT = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    @Nullable private LivingEntity npcTarget;
    @Nullable private UUID npcRetaliationTarget;
    private int npcTruceTicks;

    public boolean isNpcCombat() {
        return this.entityData.get(DATA_NPC_COMBAT);
    }

    /** 仅本体 HIM 与空闲 NPC 阿娜希塔互为对手时启用互殴补偿。 */
    public boolean isFightingNpcHerobrine(Herobrine boss) {
        return this.isAlive() && boss.isAlive() && !boss.isPhantom()
                && this.state == STATE_IDLE && this.npcTruceTicks == 0
                && this.isNpcCombat() && this.npcTarget == boss && this.getTarget() == boss
                && this.level() == boss.level();
    }

    /** NPC 模式绝不借用挑战身份；有主实体一律保守保护，包括离线主人的宠物。 */
    private boolean isNpcTargetAllowed(LivingEntity target) {
        if (target == this || target instanceof Player || target instanceof Anahita
                || target instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null
                || target instanceof AbstractHorse horse && horse.isTamed()
                || target instanceof ZombieGirl girl && girl.getOwnerUUID() != null
                || target instanceof DrownedGirl girl && girl.getOwnerUUID() != null) return false;
        if (!target.isAlive() || target.isRemoved() || target.level() != this.level()
                || target.isSpectator() || this.distanceToSqr(target) > FOLLOW_RANGE * FOLLOW_RANGE) return false;
        boolean vanilla = "minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getKey(target.getType()).getNamespace());
        if (target instanceof Herobrine) return true;
        if (!vanilla) return false;
        if (target.getUUID().equals(this.npcRetaliationTarget)) return true;
        return !(target instanceof net.minecraft.world.entity.NeutralMob)
                && !(target instanceof net.minecraft.world.entity.monster.piglin.Piglin)
                && (target instanceof Enemy
                        || target instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon);
    }

    private boolean isCombatTarget(LivingEntity target) {
        return this.isActiveChallenger(target) || this.state == STATE_IDLE && this.npcTruceTicks == 0
                && this.isNpcCombat() && target == this.npcTarget && this.isNpcTargetAllowed(target)
                && super.canAttack(target);
    }

    private void clearNpcCombat() {
        this.clearPassive();
        this.stopCombat();
        this.npcTarget = null;
        this.npcRetaliationTarget = null;
        this.entityData.set(DATA_NPC_COMBAT, false);
        this.setTarget(null);
    }

    private void tickNpcCombat() {
        if (this.npcTruceTicks > 0) {
            if (--this.npcTruceTicks == 0) this.setHealth(this.getMaxHealth());
            return;
        }
        if (this.npcTarget != null && !this.isNpcTargetAllowed(this.npcTarget)) this.clearNpcCombat();
        if (this.npcTarget == null && this.tickCount % 10 == 0) {
            LivingEntity target = this.level().getEntitiesOfClass(LivingEntity.class,
                    this.getBoundingBox().inflate(FOLLOW_RANGE), this::isNpcTargetAllowed).stream()
                    .filter(candidate -> super.canAttack(candidate) && this.getSensing().hasLineOfSight(candidate))
                    .min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (target != null) {
                this.npcTarget = target;
                this.entityData.set(DATA_NPC_COMBAT, true);
                this.setTarget(target);
                this.advancePassive(target);
            }
        }
        if (this.npcTarget == null) {
            this.setTarget(null);
            return;
        }
        this.setTarget(this.npcTarget);
        this.tickPassive(this.npcTarget);
        this.tickSkills(this.npcTarget);
        this.tickShockwave(this.npcTarget);
    }

    private final List<Entity> launchedAttacks = new ArrayList<>();
    private final List<Entity> disciplineArrows = new ArrayList<>();
    private final Set<UUID> shockwaveHits = new HashSet<>();
    @Nullable
    private Vec3 shockwaveOrigin;
    private int shockwaveTicks;
    private int shockwaveCooldown;
    private int skill, skillPhase, skillTicks, skillStep, skillInterval = 60, nextSkill = SKILL_DANMAKU;
    private int danmakuWaves;
    private final int[] skillCooldowns = new int[SKILL_COOLDOWNS.length];
    private final List<Vec3> positionHistory = new ArrayList<>();
    private final List<Vec3> echoPositions = new ArrayList<>();
    @Nullable private Vec3 skillOrigin, skillDirection;
    private boolean skillHit;
    @Nullable
    private DamageSource playerShockwaveSource;
    private int recoveryTicks;
    private int recoveryDelayTicks;
    private int paralysisTicks;
    private int comboHits;
    private int lastComboHit;
    private int escapeCooldown;
    private int escapeTicks;
    @Nullable private Vec3 escapeDestination;
    private int crossReplenishTicks;
    private int crossDestroyCooldown;
    private int crossWarningTicks;
    private boolean crossImmuneLastTick;
    @Nullable
    private QuartzCrossEntity destroyingCross;

    private int preparingTicks;
    private int disciplineMask;
    private int nextDisciplineMask;
    private int disciplineElapsed;
    private int disciplineDuration;
    private int nextCycleDuration;
    private int meleeCounterplayHits;
    private int nonProjectileHits;
    private int alternateTypeHits;
    private int lastMeleeHit = -20;
    private int repeatedTypeHits;
    @Nullable
    private Holder<DamageType> lastAttackType;
    @Nullable
    private Holder<DamageType> adaptedAttackType;
    private float absorptionBudget;
    @Nullable
    private DamageAttempt damageAttempt;
    private static final class DamageAttempt {
        final DamageSource source;
        float disciplineAbsorption;
        boolean effective;

        DamageAttempt(DamageSource source) {
            this.source = source;
        }
    }
    @Nullable
    private ItemStack lastUseStack;
    private int lastUseTicks = -1;
    private int continuousUseTicks;
    @Nullable
    private InteractionHand lastUseHand;
    private int nextBowTick;
    private int nextSidestepTick;
    private int nextMarkTick;
    private boolean disciplineBowCharge;
    @Nullable
    private Vec3 previousPlayerPosition;
    private int lateralDirection;
    private int lateralTicks;
    private boolean sidestepUsed;
    @Nullable
    private Vec3 sidestepPosition;
    private int sidestepTicks;
    private int counterTicks;
    private int counterCooldown;
    @Nullable
    private Vec3 passiveMark;
    private int markTicks;
    private int marksStarted;
    private boolean lockWarningShown;

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            Component.translatable("entity.endbound_ember.anahita"),
            BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
    private int state = STATE_IDLE;
    @Nullable
    private Vec3 challengeHome;
    private float challengeHomeYaw;
    private float challengeHomePitch;
    private boolean checkChallengeHome = true;
    private boolean returnHomeAfterLoad;
    private final AnahitaSonnetState sonnet = new AnahitaSonnetState();
    private boolean sonnetSparkHit;
    @Nullable
    private UUID challengerId;
    private int meleeCooldown;
    private int rangedCooldown = 20;
    private int chargeTicks;
    private int arrowsRemaining;
    private int nextArrowTick;
    private int swordQiCooldown;
    private int swordQiChargeTicks;
    @Nullable
    private Vec3 swordQiDirection;
    @Nullable
    private UUID swordQiChallenger;
    private int abandonedTicks;
    @Nullable
    private Vec3 aimedPosition;
    @Nullable
    private Vec3 warningPosition;

    public Anahita(EntityType<? extends Anahita> type, Level level) {
        super(type, level);
        this.xpReward = 100;
        // 武器由客户端单独绘制，服务端装备槽保持为空，避免被夺取或额外掉落。
        this.setCanPickUpLoot(false);
        this.bossEvent.setDarkenScreen(false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new AnahitaAttackGoal());
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_RANGED_STANCE, false);
        builder.define(DATA_CHARGING, false);
        builder.define(DATA_SWORD_QI_CHARGING, false);
        builder.define(DATA_DANMAKU_WARNING, false);
        builder.define(DATA_DANMAKU_DIRECTION, new org.joml.Vector3f());
        builder.define(DATA_DANMAKU_ORIGIN, new org.joml.Vector3f());
        builder.define(DATA_DANMAKU_PATTERN, AnahitaSwordQiEntity.DANMAKU_RING);
        builder.define(DATA_IN_BATTLE, false);
        builder.define(DATA_NPC_COMBAT, false);
        builder.define(DATA_EMPOWERED, false);
        builder.define(DATA_ACTIVE_DISCIPLINES, 0);
        builder.define(DATA_ATTACK_LOCK, false);
        builder.define(DATA_CROSS_IMMUNITY, false);
        builder.define(DATA_CHALLENGER, Optional.empty());
    }

    public boolean isInBattle() {
        return this.entityData.get(DATA_IN_BATTLE);
    }

    public AnahitaSonnetState sonnet() {
        return this.sonnet;
    }

    public int getActiveDisciplineMask() {
        return this.entityData.get(DATA_ACTIVE_DISCIPLINES);
    }

    public int getHighlightedPassive() {
        int mask = this.getActiveDisciplineMask();
        return mask == 0 ? 0 : Integer.numberOfTrailingZeros(mask) + 1;
    }

    public boolean isEmpowered() {
        return this.entityData.get(DATA_EMPOWERED);
    }

    private static int disciplineBit(int discipline) {
        return 1 << (discipline - 1);
    }

    private boolean hasDiscipline(int discipline) {
        return (this.disciplineMask & disciplineBit(discipline)) != 0;
    }

    private boolean isDisciplineImmune(Player player) {
        return StardustWitchHaloEvents.wearingStardustHalo(player)
                || (this.level().isClientSide ? this.entityData.get(DATA_CROSS_IMMUNITY)
                        && this.isActiveChallenger(player) : this.isInsideCrossField(player));
    }

    private boolean isInsideCrossField(Player player) {
        return this.level() instanceof ServerLevel level && this.challengerId != null
                && player.getUUID().equals(this.challengerId)
                && !level.getEntitiesOfClass(QuartzCrossEntity.class, player.getBoundingBox().inflate(4.0D),
                        cross -> cross.belongsTo(this) && cross.protects(player)).isEmpty();
    }

    public boolean isPlayerAttackDisabled(Player player) {
        return this.entityData.get(DATA_ATTACK_LOCK) && this.isActiveChallenger(player)
                && !this.entityData.get(DATA_CROSS_IMMUNITY)
                && !StardustWitchHaloEvents.wearingStardustHalo(player);
    }

    public static Component getPreparingDialogue() {
        return Component.translatable("dialogue.endbound_ember.anahita.preparing");
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(STATE_TAG, this.state);
        tag.putBoolean(EMPOWERED_TAG, this.isEmpowered());
        tag.putInt(RECOVERY_TAG, this.recoveryTicks);
        tag.putInt(NPC_TRUCE_TAG, this.npcTruceTicks);
        if (this.challengerId != null) tag.putUUID(CHALLENGER_TAG, this.challengerId);
        if (this.challengeHome != null) {
            CompoundTag home = new CompoundTag();
            home.putDouble("X", this.challengeHome.x);
            home.putDouble("Y", this.challengeHome.y);
            home.putDouble("Z", this.challengeHome.z);
            home.putFloat("Yaw", this.challengeHomeYaw);
            home.putFloat("Pitch", this.challengeHomePitch);
            tag.put("AnahitaHome", home);
        }
        // 若读档后尚未 tick 就再次保存，仍需保留归位意图。
        tag.putBoolean("AnahitaReturnHome", this.returnHomeAfterLoad);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.challengeHome = null;
        if (tag.contains("AnahitaHome", Tag.TAG_COMPOUND)) {
            CompoundTag home = tag.getCompound("AnahitaHome");
            if (home.contains("X", Tag.TAG_DOUBLE) && home.contains("Y", Tag.TAG_DOUBLE)
                    && home.contains("Z", Tag.TAG_DOUBLE) && home.contains("Yaw", Tag.TAG_FLOAT)
                    && home.contains("Pitch", Tag.TAG_FLOAT)) {
                this.setChallengeHome(new Vec3(home.getDouble("X"), home.getDouble("Y"), home.getDouble("Z")),
                        home.getFloat("Yaw"), home.getFloat("Pitch"));
            }
        }
        this.checkChallengeHome = true;
        this.returnHomeAfterLoad = tag.getBoolean("AnahitaReturnHome");
        this.upgradeSavedAttributes();
        this.entityData.set(DATA_EMPOWERED, tag.getBoolean(EMPOWERED_TAG));
        this.latchEmpowered();
        this.recoveryTicks = Math.max(0, Math.min(tag.getInt(RECOVERY_TAG), RECOVERY_INTERVAL - 1));
        int savedState = tag.getInt(STATE_TAG);
        if (savedState == LEGACY_STATE_REWARD && tag.hasUUID(CHALLENGER_TAG)
                && this.level() instanceof ServerLevel level) {
            ChallengeData.get(level).importLegacyVictory(tag.getUUID(CHALLENGER_TAG));
        }
        // 旧已领奖状态没有玩家 UUID，不能恢复个人进度。
        if ((savedState == STATE_FIGHTING || savedState == STATE_PREPARING
                || savedState == LEGACY_STATE_REWARD || savedState == LEGACY_STATE_REWARDED)
                && this.getHealth() > 0.0F) {
            // 实体读档尚未完成，不在这里移动；首个服务端 tick 再恢复生成点。
            this.resetChallenge(false);
            this.returnHomeAfterLoad = true;
        } else {
            this.clearPassive();
            this.challengerId = null;
            this.entityData.set(DATA_CHALLENGER, Optional.empty());
            this.setState(STATE_IDLE);
            this.setTarget(null);
            this.stopCombat();
        }
        this.npcTruceTicks = Mth.clamp(tag.getInt(NPC_TRUCE_TAG), 0, NPC_TRUCE_TICKS);
        this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !this.isAlive()) return InteractionResult.PASS;
        if (this.level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer serverPlayer) || !(this.level() instanceof ServerLevel level)) {
            return InteractionResult.PASS;
        }
        ChallengeData data = ChallengeData.get(level);
        UUID playerId = serverPlayer.getUUID();
        if (data.hasPendingReward(playerId)) {
            this.claimReward(level, serverPlayer, data);
            return InteractionResult.CONSUME;
        }
        if (this.state == STATE_PREPARING && playerId.equals(this.challengerId)) {
            serverPlayer.sendSystemMessage(getPreparingDialogue());
            return InteractionResult.CONSUME;
        }
        if (serverPlayer.isCreative() || serverPlayer.isSpectator()) return InteractionResult.PASS;
        if (this.state == STATE_IDLE && this.npcTruceTicks == 0) {
            // 开战前先让挑战者从十四行诗中选择最多 4 条正面效果。
            com.emberstar.endbounember.network.AnahitaSonnetPayload.open(serverPlayer, this);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    /** 由十四行诗选择界面确认后进入准备阶段。 */
    public void startChallengeFromSonnet(ServerPlayer player, int mask) {
        if (this.level().isClientSide || !this.isAlive() || this.state != STATE_IDLE || this.npcTruceTicks > 0) return;
        if (!(this.level() instanceof ServerLevel level)) return;
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        if (player.level() != this.level() || this.distanceToSqr(player) > 64.0D) return;
        ChallengeData data = ChallengeData.get(level);
        if (data.hasPendingReward(player.getUUID()) || data.claiming.contains(player.getUUID())) return;
        // 旧档先尝试匹配教堂；无法确定归属时，最迟在开战前以当前位置兜底。
        this.ensureChallengeHome();
        this.clearNpcCombat();
        this.npcRetaliationTarget = null;
        this.npcTruceTicks = 0;
        this.setLastHurtByMob(null);
        this.clearSonnetMaxHealth();
        this.setHealth(this.getMaxHealth());
        this.challengerId = player.getUUID();
        this.entityData.set(DATA_CHALLENGER, Optional.of(this.challengerId));
        this.preparingTicks = PREPARATION_TICKS;
        this.swordQiCooldown = 0;
        this.clearPassive();
        this.abandonedTicks = 0;
        this.sonnet.setMask(mask);
        this.setState(STATE_PREPARING);
        this.bossEvent.addPlayer(player);
        player.sendSystemMessage(getPreparingDialogue());
    }

    private void claimReward(ServerLevel level, ServerPlayer player, ChallengeData data) {
        UUID playerId = player.getUUID();
        // 物品生成与经验发放会触发事件，防止回调在本次领奖完成前重入。
        if (!data.claiming.add(playerId)) return;
        try {
            if (!data.hasPendingReward(playerId)) return;
            int victories = data.players.get(playerId).victories();
            ItemStack reward;
            if (victories == 1) {
                reward = new ItemStack(EndboundEmber.SWORD_OF_THE_FREE_WILL.get());
            } else if (victories == 2) {
                reward = new ItemStack(EndboundEmber.DAWN_STAR.get());
            } else if (victories == 3) {
                reward = new ItemStack(EndboundEmber.ILLUMINATION_SONNET.get());
            } else {
                reward = switch (player.getRandom().nextInt(4)) {
                    case 0 -> EndboundEmber.createEnchantedBook(player.registryAccess(),
                            com.emberstar.endbounember.enchantment.FreeWillEnchantments.HOPE_BLOOM, 1);
                    case 1 -> EndboundEmber.createEnchantedBook(player.registryAccess(),
                            com.emberstar.endbounember.enchantment.FreeWillEnchantments.DAWN_BLOOM, 1);
                    case 2 -> EndboundEmber.createEnchantedBook(player.registryAccess(),
                            com.emberstar.endbounember.enchantment.FreeWillEnchantments.ETERNAL_SPARK,
                            player.getRandom().nextInt(3) + 1);
                    default -> DawnEnchantment.createEnchantedBook(player, 1);
                };
            }
            boolean addedToInventory = player.getInventory().add(reward);
            if (!addedToInventory) {
                ItemEntity item = new ItemEntity(level, player.getX(), player.getY() + 0.5D,
                        player.getZ(), reward);
                item.setTarget(playerId);
                item.setPickUpDelay(10);
                item.setInvulnerable(true);
                item.setGlowingTag(true);
                item.setRemainingFireTicks(0);
                if (!level.addFreshEntity(item)) return;
            } else if (victories == 1) {
                com.emberstar.endbounember.item.SwordOfTheFreeWillItem.Events.awardFreeWillAdvancement(player);
            }
            if (victories == 2) this.upgradeDawnAmulets(player);
            player.giveExperiencePoints(victories == 2 ? 600000 : 300000);
            data.markClaimed(playerId);
            String messageKey = victories == 1 ? "dialogue.endbound_ember.anahita.reward"
                    : victories == 2 ? "entity.endbound_ember.anahita.reward_second"
                    : victories == 3 ? "entity.endbound_ember.anahita.reward_third"
                            : "entity.endbound_ember.anahita.reward_repeat";
            player.sendSystemMessage(Component.translatable(messageKey));
        } finally {
            data.claiming.remove(playerId);
        }
    }

    /** 只替换玩家直接持有的护符，不进入潜影盒等物品容器。 */
    private void upgradeDawnAmulets(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(EndboundEmber.DAWN_AMULET.get())) {
                inventory.setItem(slot, new ItemStack(EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get(), stack.getCount()));
            }
        }
        inventory.setChanged();
        if (net.neoforged.fml.ModList.get().isLoaded("curios")) {
            com.emberstar.endbounember.compat.CuriosCompat.replaceMatching(player,
                    EndboundEmber.DAWN_AMULET.get(), EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get());
        }
        player.containerMenu.broadcastChanges();
    }


    public boolean isRangedStance() {
        return this.entityData.get(DATA_RANGED_STANCE);
    }

    public boolean isCharging() {
        return this.entityData.get(DATA_CHARGING);
    }

    public boolean isChargingSwordQi() {
        return this.entityData.get(DATA_SWORD_QI_CHARGING);
    }

    /** 以同步的挑战身份为准，不依赖可能被其他事件修改的 AI 目标。 */
    public boolean isActiveChallenger(LivingEntity target) {
        return this.isAlive() && this.isInBattle() && (this.level().isClientSide || this.abandonedTicks == 0)
                && target instanceof Player player && this.isEligibleChallenger(player);
    }

    public boolean isChallengerCompanion(ZombieGirl girl) {
        return this.isInBattle() && this.abandonedTicks == 0 && this.challengerId != null
                && this.challengerId.equals(girl.getOwnerUUID()) && girl.isAlive()
                && girl.level() == this.level();
    }

    private boolean isEligibleChallenger(Player player) {
        return !this.isRemoved() && player.isAlive() && !player.isRemoved()
                && player.level() == this.level() && !player.isCreative() && !player.isSpectator()
                && this.entityData.get(DATA_CHALLENGER).filter(player.getUUID()::equals).isPresent()
                && this.distanceToSqr(player) <= FOLLOW_RANGE * FOLLOW_RANGE;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return this.isCombatTarget(target) && super.canAttack(target);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return target instanceof LivingEntity living && this.canAttack(living) && super.doHurtTarget(target);
    }

    private boolean hasCombatTarget() {
        LivingEntity target = this.getTarget();
        return target != null && this.canAttack(target);
    }

    private void setState(int state) {
        this.state = state;
        this.entityData.set(DATA_IN_BATTLE, state == STATE_FIGHTING);
        this.bossEvent.setProgress(state == STATE_PREPARING ? 1.0F
                : state == STATE_FIGHTING ? this.getHealth() / this.getMaxHealth() : 0.0F);
        this.updateBossName();
        if (state != STATE_PREPARING && state != STATE_FIGHTING) {
            this.bossEvent.removeAllPlayers();
            this.clearQuartzCrosses();
        }
    }

    private void updateBossName() {
        int mask = this.getActiveDisciplineMask();
        var name = Component.empty().append(this.getDisplayName());
        if (this.paralysisTicks > 0) {
            name.append(" ").append(Component.translatable(PASSIVE_KEY + "paralyzed")
                    .withStyle(ChatFormatting.GRAY));
        } else if (mask == ALL_DISCIPLINES_MASK) {
            name.append(" ").append(Component.translatable(PASSIVE_KEY + "sonnet").withStyle(ChatFormatting.BLUE));
        } else {
            boolean first = true;
            for (int i = 1; i < DISCIPLINE_MIN_TICKS.length; i++) {
                if ((mask & disciplineBit(i)) == 0) continue;
                String key = PASSIVE_KEY + (i == 5 ? "peace_be_with_you" : Integer.toString(i));
                name.append(first ? " " : " / ").append(Component.translatable(key));
                first = false;
            }
        }
        this.bossEvent.setName(name);
    }

    /** 保存精确脚点与朝向；由教堂在实际定位完成后调用。 */
    public void setChallengeHome(Vec3 position, float yaw, float pitch) {
        if (!Double.isFinite(position.x) || !Double.isFinite(position.y) || !Double.isFinite(position.z)
                || !Float.isFinite(yaw) || !Float.isFinite(pitch)) return;
        this.challengeHome = position;
        this.challengeHomeYaw = yaw;
        this.challengeHomePitch = pitch;
    }

    private void ensureChallengeHome() {
        if (this.challengeHome == null
                && !com.emberstar.endbounember.world.ChurchGeneration.restoreSaintHome(this)) {
            // 无法证明属于存档中的教堂，不猜测其他教堂，保留此实体的开战前位置。
            this.setChallengeHome(this.position(), this.getYRot(), this.getXRot());
        }
    }

    private void returnToChallengeHome() {
        this.ensureChallengeHome();
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.fallDistance = 0.0F;
        this.teleportTo(this.challengeHome.x, this.challengeHome.y, this.challengeHome.z);
        this.setYRot(this.challengeHomeYaw);
        this.setXRot(this.challengeHomePitch);
        this.setYHeadRot(this.challengeHomeYaw);
        this.setYBodyRot(this.challengeHomeYaw);
    }

    private void resetChallenge() {
        this.resetChallenge(true);
    }

    private void resetChallenge(boolean returnHome) {
        ServerPlayer challenger = this.getChallenger();
        this.sonnet.reset(challenger);
        this.clearSonnetMaxHealth();
        AnahitaSonnet.unbind(this);
        com.emberstar.endbounember.enchantment.FreeWillEnchantments.clearSonnetMark(this);
        this.abandonedTicks = 0;
        this.clearPassive();
        this.challengerId = null;
        this.entityData.set(DATA_CHALLENGER, Optional.empty());
        this.preparingTicks = 0;
        this.setState(STATE_IDLE);
        this.setTarget(null);
        this.setLastHurtByMob(null);
        this.setLastHurtByPlayer(null);
        this.stopCombat();
        this.recoveryDelayTicks = 0;
        this.setHealth(this.getMaxHealth());
        if (returnHome && !this.level().isClientSide) this.returnToChallengeHome();
    }


    @Override
    public void tick() {
        if (!this.level().isClientSide && this.isAlive()) {
            if (this.checkChallengeHome) {
                // 到首 tick 时 UUID 与位置均已加载完成，才查询旧档归属或记录兜底点。
                this.ensureChallengeHome();
                this.checkChallengeHome = false;
            }
            if (this.returnHomeAfterLoad) {
                this.returnToChallengeHome();
                this.returnHomeAfterLoad = false;
            }
            this.latchEmpowered();
            // 不走 heal()，以免受治疗附魔或治疗事件影响；延后期间暂停回血周期进度。
            if (this.escapeCooldown > 0) this.escapeCooldown--;
            if (this.paralysisTicks > 0) {
                this.recoveryTicks = 0;
            } else if (this.recoveryDelayTicks > 0) {
                this.recoveryDelayTicks--;
            } else if (++this.recoveryTicks >= RECOVERY_INTERVAL) {
                this.recoveryTicks = 0;
                ServerPlayer challenger = this.getChallenger();
                float recovery = challenger != null && this.isActiveChallenger(challenger)
                        && (DawnAmuletItem.isEquipped(challenger)
                                || AnahitaFirstlightLiddellItem.isEquipped(challenger))
                        ? RECOVERY_AMOUNT / 2.0F : RECOVERY_AMOUNT;
                this.setHealth(Math.min(this.getMaxHealth(), this.getHealth() + recovery));
            }
            // 在目标 AI 前同步戒律，避免失效或切换的同一 tick 放出旧招式。
            if (this.state == STATE_PREPARING || this.state == STATE_FIGHTING) this.tickChallenge();
            else if (this.state == STATE_IDLE) this.tickNpcCombat();
        }
        super.tick();
        if (this.level().isClientSide && this.entityData.get(DATA_DANMAKU_WARNING)) {
            this.showDanmakuWarning();
        }
    }

    private void latchEmpowered() {
        if (!this.level().isClientSide && !this.isEmpowered() && this.getHealth() <= this.getMaxHealth() * 0.5F) {
            this.entityData.set(DATA_EMPOWERED, true);
        }
    }

    @Nullable
    private ServerPlayer getChallenger() {
        return this.challengerId == null || !(this.level() instanceof ServerLevel level)
                ? null : level.getServer().getPlayerList().getPlayer(this.challengerId);
    }

    private boolean disciplinesAffectChallenger() {
        if (this.paralysisTicks > 0 || this.skill == SKILL_DANMAKU) return false;
        if (this.npcTarget != null && this.isCombatTarget(this.npcTarget)) return true;
        ServerPlayer challenger = this.getChallenger();
        return challenger != null && this.isActiveChallenger(challenger) && !isDisciplineImmune(challenger);
    }

    private void tickChallenge() {
        ServerPlayer challenger = this.getChallenger();
        if (challenger != null && (!challenger.isAlive()
                || ChallengeData.get(challenger.serverLevel()).hasPendingReward(challenger.getUUID()))) {
            this.resetChallenge();
            return;
        }
        if (challenger == null || !this.isEligibleChallenger(challenger)) {
            if (++this.abandonedTicks == 1) {
                this.suspendPassive();
                this.entityData.set(DATA_IN_BATTLE, false);
                this.clearQuartzCrosses();
                this.clearShockwave();
                this.clearSkills();
                this.discardLaunchedAttacks();
                this.setTarget(null);
                this.stopCombat();
            }
            if (this.abandonedTicks >= ABANDONED_TICKS) this.resetChallenge();
            return;
        }
        boolean resumed = this.abandonedTicks > 0;
        this.abandonedTicks = 0;
        AnahitaSonnet.bind(this, challenger);
        if (resumed && this.state == STATE_FIGHTING) this.entityData.set(DATA_IN_BATTLE, true);
        this.tickQuartzCrosses(challenger);
        this.bossEvent.addPlayer(challenger);
        if (this.state == STATE_PREPARING) {
            if (--this.preparingTicks > 0) return;
            this.setState(STATE_FIGHTING);
            this.crossReplenishTicks = 0;
            this.advancePassive(challenger);
            this.setLastHurtByPlayer(challenger);
            challenger.sendSystemMessage(Component.translatable("dialogue.endbound_ember.anahita.challenge"));
            if (StardustWitchHaloEvents.wearingStardustHalo(challenger)) {
                challenger.sendSystemMessage(Component.translatable("dialogue.endbound_ember.anahita.stardust_halo"));
            }
            for (int slot = 0; slot < challenger.getInventory().getContainerSize(); slot++) {
                if (challenger.getInventory().getItem(slot).is(EndboundEmber.DAWN_BREAK.get())) {
                    challenger.sendSystemMessage(Component.translatable("dialogue.endbound_ember.anahita.dawn_break"));
                    break;
                }
            }
        } else {
            if (resumed) this.showPassive(challenger);
            this.tickPassive(challenger);
        }
        if (this.state == STATE_FIGHTING) this.sonnet.tick(challenger, this.passiveMark != null);
        if (this.getTarget() != challenger && this.canAttack(challenger)) this.setTarget(challenger);
        this.tickSkills(challenger);
        this.tickShockwave(challenger);
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
    }

    /** 主动招式仅对有效战斗目标推进，预警与执行使用同一组锁定方向。 */
    private void tickSkills(LivingEntity player) {
        if (this.paralysisTicks > 0 || this.escapeTicks > 0) return;
        if (!this.isCombatTarget(player)) {
            this.clearSkills();
            return;
        }
        if (this.tickCount % 4 == 0) {
            this.positionHistory.add(player.position());
            if (this.positionHistory.size() > 30) this.positionHistory.remove(0);
        }
        for (int i = 1; i < this.skillCooldowns.length; i++) {
            if (this.skillCooldowns[i] > 0) this.skillCooldowns[i]--;
        }
        if (this.skillInterval > 0) this.skillInterval--;
        if (this.skill == 0) {
            if (this.skillInterval > 0 || this.shockwaveOrigin != null || this.isCharging()
                    || this.swordQiDirection != null || !this.getSensing().hasLineOfSight(player)
                    || this.distanceToSqr(player) > 20.0D * 20.0D) return;
            for (int attempt = 1; attempt < this.skillCooldowns.length; attempt++) {
                int candidate = this.nextSkill;
                this.nextSkill = candidate % (this.skillCooldowns.length - 1) + 1;
                if (this.skillCooldowns[candidate] == 0 && this.startSkill(candidate, player)) break;
            }
            return;
        }
        this.getNavigation().stop();
        this.skillTicks++;
        switch (this.skill) {
            case SKILL_CROSS -> this.tickCross(player);
            case SKILL_ECHO -> this.tickEcho(player);
            case SKILL_PRAYER -> this.tickPrayer(player);
            case SKILL_CAGE -> this.tickCage(player);
            case SKILL_DANMAKU -> this.tickDanmaku(player);
            default -> this.finishSkill();
        }
    }

    private boolean startSkill(int candidate, LivingEntity player) {
        ServerLevel level = ((ServerLevel) player.level());
        Vec3 origin = player.position();
        if (candidate == SKILL_CROSS) {
            if (!this.prepareCross(player)) return false;
        } else if (candidate == SKILL_ECHO) {
            if (this.positionHistory.size() < 24) return false;
            this.echoPositions.clear();
            for (int index : new int[]{0, 10, 20}) {
                Vec3 point = this.positionHistory.get(index);
                if (!this.safeFloor(level, point)) return false;
                this.echoPositions.add(point);
            }
            this.skillOrigin = this.echoPositions.get(0);
        } else if (candidate == SKILL_PRAYER) {
            // 空心安全阵在玩家起点旁；必须能沿平坦地面走到，才允许开招。
            Vec3 safe = origin.add(2.5D, 0.0D, 0.0D);
            if (!this.safePath(level, origin, safe) || !this.safeFloor(level, safe)) return false;
            this.skillOrigin = origin;
            this.skillDirection = safe;
        } else if (candidate == SKILL_CAGE) {
            Vec3 gap = origin.add(5.8D, 0.0D, 0.0D);
            if (!this.safePath(level, origin, gap)) return false;
            this.skillOrigin = origin;
        } else if (candidate == SKILL_DANMAKU) {
            Vec3 toward = player.getBoundingBox().getCenter().subtract(this.danmakuOrigin());
            double horizontal = toward.horizontalDistanceSqr();
            if (!this.isActiveChallenger(player) || !this.onGround() || horizontal < 64.0D
                    || horizontal > 324.0D || Math.abs(toward.y) > 3.0D
                    || this.passiveMark != null || this.counterTicks > 0 || this.sidestepPosition != null
                    || this.destroyingCross != null) return false;
            Vec3 side = new Vec3(-toward.z, 0.0D, toward.x).normalize().scale(2.5D);
            if (!this.safePath(level, origin, origin.add(side))
                    || !this.safePath(level, origin, origin.subtract(side))) return false;
            this.skillOrigin = this.danmakuOrigin();
            this.skillDirection = toward.normalize();
            this.danmakuWaves = this.isEmpowered() ? 3 : 2;
        }
        this.skill = candidate;
        this.skillPhase = SKILL_WARNING;
        this.skillTicks = 0;
        this.skillStep = 0;
        this.skillHit = false;
        this.skillCooldowns[candidate] = SKILL_COOLDOWNS[candidate];
        this.skillInterval = 80;
        this.cancelCharge();
        if (candidate == SKILL_DANMAKU) {
            this.suspendPassive();
            this.discardLaunchedAttacks();
            this.updateDanmakuWarning(player);
        }
        level.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                this.getSoundSource(), 1.0F, 1.2F);
        return true;
    }

    private boolean safeFloor(ServerLevel level, Vec3 point) {
        BlockPos feet = BlockPos.containing(point);
        return level.hasChunkAt(feet) && level.hasChunkAt(feet.below())
                && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }

    private boolean safePath(ServerLevel level, Vec3 from, Vec3 to) {
        if (Math.abs(from.y - to.y) > 0.5D) return false;
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 2.0D));
        for (int i = 0; i <= steps; i++) {
            Vec3 point = from.lerp(to, (double) i / steps);
            if (!this.safeFloor(level, point)) return false;
        }
        return true;
    }

    private boolean prepareCross(LivingEntity player) {
        Vec3 from = this.position();
        Vec3 toward = player.position().subtract(from).multiply(1.0D, 0.0D, 1.0D);
        if (toward.lengthSqr() < 1.0D) return false;
        Vec3 direction = toward.normalize();
        Vec3 end = from.add(direction.scale(Math.min(7.0D, toward.length())));
        if (!this.safePath(((ServerLevel) player.level()), from, end)) return false;
        // 只沿已经预警的直线移动，不穿过碰撞箱或未加载区块。
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(end) * 2));
        for (int i = 0; i <= steps; i++) {
            Vec3 at = from.lerp(end, (double) i / steps);
            if (((ServerLevel) player.level()).getBlockCollisions(this, this.getBoundingBox().move(at.subtract(from)))
                    .iterator().hasNext()) return false;
        }
        this.skillOrigin = from;
        this.skillDirection = end.subtract(from);
        return true;
    }

    private void tickCross(LivingEntity player) {
        ServerLevel level = ((ServerLevel) player.level());
        Vec3 from = this.skillOrigin;
        Vec3 end = from.add(this.skillDirection);
        if (this.skillPhase == SKILL_WARNING) {
            if (this.skillTicks % 4 == 0) {
                showSkillLine(level, from, end, ParticleTypes.END_ROD);
                Vec3 middle = from.add(this.skillDirection.scale(0.5D));
                Vec3 side = new Vec3(-this.skillDirection.z, 0, this.skillDirection.x).normalize().scale(0.9D);
                showSkillLine(level, middle.subtract(side), middle.add(side), ParticleTypes.END_ROD);
            }
            if (this.skillTicks >= 24) {
                this.skillPhase = SKILL_EXECUTE;
                this.skillTicks = 0;
            }
        } else if (this.skillPhase == SKILL_EXECUTE) {
            Vec3 at = from.lerp(end, this.skillTicks / 8.0D);
            if (!this.safeFloor(level, at) || level.getBlockCollisions(this, this.getBoundingBox().move(at.subtract(this.position())))
                    .iterator().hasNext()) {
                this.finishSkill();
                return;
            }
            this.setPos(at.x, at.y, at.z);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.5D, at.z, 6, 0.2D, 0.3D, 0.2D, 0);
            if (!this.skillHit && this.skillHitAt(player, at, 0.9D, 15.0F)) this.skillHit = true;
            if (this.skillTicks >= 8) {
                this.skillStep++;
                this.skillHit = false;
                if (this.skillStep >= 3 || !this.prepareCross(player)) this.recoverSkill();
                else {
                    this.skillPhase = SKILL_WARNING;
                    this.skillTicks = 0;
                }
            }
        } else if (this.skillTicks >= 16) this.finishSkill();
    }

    private void tickEcho(LivingEntity player) {
        ServerLevel level = ((ServerLevel) player.level());
        if (this.skillPhase == SKILL_WARNING) {
            Vec3 point = this.echoPositions.get(this.skillStep);
            if (this.skillTicks % 4 == 0) showShockwaveRing(level, point, 2.0D, ParticleTypes.END_ROD);
            if (this.skillTicks >= 20) {
                this.skillPhase = SKILL_EXECUTE;
                this.skillTicks = 0;
            }
        } else if (this.skillPhase == SKILL_EXECUTE) {
            Vec3 point = this.echoPositions.get(this.skillStep);
            showShockwaveRing(level, point, 2.0D, ParticleTypes.ELECTRIC_SPARK);
            if (this.skillTicks == 1) this.skillHitAt(player, point, 2.0D, 13.0F);
            if (this.skillTicks >= 4) {
                this.skillStep++;
                if (this.skillStep >= this.echoPositions.size()) this.recoverSkill();
                else {
                    this.skillPhase = SKILL_WARNING;
                    this.skillTicks = 0;
                }
            }
        } else if (this.skillTicks >= 14) this.finishSkill();
    }

    private void tickPrayer(LivingEntity player) {
        ServerLevel level = ((ServerLevel) player.level());
        Vec3 origin = this.skillOrigin;
        if (this.skillPhase == SKILL_WARNING) {
            if (this.skillTicks % 5 == 0) {
                showShockwaveRing(level, origin, 5.0D, ParticleTypes.ELECTRIC_SPARK);
                showShockwaveRing(level, origin.add(-2.5D, 0.0D, 0.0D), 1.2D, ParticleTypes.ELECTRIC_SPARK);
                showShockwaveRing(level, origin.add(0.0D, 0.0D, 2.5D), 1.2D, ParticleTypes.ELECTRIC_SPARK);
                showShockwaveRing(level, this.skillDirection, 1.2D, ParticleTypes.END_ROD);
            }
            if (this.skillTicks >= 45) {
                this.skillPhase = SKILL_EXECUTE;
                this.skillTicks = 0;
            }
        } else if (this.skillPhase == SKILL_EXECUTE) {
            showShockwaveRing(level, origin, 5.0D, ParticleTypes.ELECTRIC_SPARK);
            showShockwaveRing(level, this.skillDirection, 1.2D, ParticleTypes.END_ROD);
            if (this.skillTicks == 1 && this.withinSkillCircle(player, origin, 5.0D)
                    && !this.withinSkillCircle(player, this.skillDirection, 1.2D)) {
                player.hurt(this.damageSources().mobAttack(this), 20.0F);
            }
            this.recoverSkill();
        } else if (this.skillTicks >= 16) this.finishSkill();
    }

    private void tickCage(LivingEntity player) {
        ServerLevel level = ((ServerLevel) player.level());
        if (this.skillPhase == SKILL_WARNING) {
            if (this.skillTicks % 4 == 0) showCage(level, this.skillOrigin, 5.0D);
            if (this.skillTicks >= 28) {
                this.skillPhase = SKILL_EXECUTE;
                this.skillTicks = 0;
            }
        } else if (this.skillPhase == SKILL_EXECUTE) {
            double radius = 5.0D - 3.5D * this.skillTicks / 24.0D;
            showCage(level, this.skillOrigin, radius);
            if (!this.skillHit && this.withinSkillHeight(player, this.skillOrigin)) {
                double dx = player.getX() - this.skillOrigin.x, dz = player.getZ() - this.skillOrigin.z;
                double distance = Math.sqrt(dx * dx + dz * dz);
                // 东侧固定开口；判定使用与粒子柱一致的角度及墙面厚度。
                if (!(dx > 0 && Math.abs(Math.atan2(dz, dx)) < 0.32D)
                        && Math.abs(distance - radius) <= 0.55D
                        && player.hurt(this.damageSources().mobAttack(this), 15.0F)) this.skillHit = true;
            }
            if (this.skillTicks >= 24) this.recoverSkill();
        } else if (this.skillTicks >= 16) this.finishSkill();
    }

    private Vec3 danmakuOrigin() {
        return this.position().add(0.0D, 1.0D, 0.0D);
    }

    /** 每一波开始时按玩家当前位置锁定预警方向：星环给缺口朝向，扇符给瞄准中心。 */
    private void updateDanmakuWarning(LivingEntity player) {
        int pattern = this.skillStep % 2 == 0 ? AnahitaSwordQiEntity.DANMAKU_RING : AnahitaSwordQiEntity.DANMAKU_FAN;
        Vec3 toward = player.position().subtract(this.skillOrigin).multiply(1.0D, 0.0D, 1.0D);
        if (toward.lengthSqr() < 1.0E-4D) toward = this.skillDirection;
        toward = toward.normalize();
        // 星环缺口不直接朝着玩家，而是偏到玩家一侧；强化后的第三波换到另一侧，逼迫重新走位。
        Vec3 center = pattern == AnahitaSwordQiEntity.DANMAKU_RING
                ? toward.yRot((float) Math.toRadians(this.skillStep == 0
                        ? DANMAKU_RING_GAP_SIDE_DEGREES : -DANMAKU_RING_GAP_SIDE_DEGREES)).normalize()
                : toward;
        this.entityData.set(DATA_DANMAKU_PATTERN, pattern);
        this.entityData.set(DATA_DANMAKU_DIRECTION, center.toVector3f());
        this.entityData.set(DATA_DANMAKU_ORIGIN, this.skillOrigin.toVector3f());
        this.entityData.set(DATA_DANMAKU_WARNING, true);
    }

    /** 预警与实发共用同一套方向表，客户端只负责可视化。 */
    private static Vec3[] danmakuDirections(int pattern, Vec3 center) {
        if (pattern == AnahitaSwordQiEntity.DANMAKU_RING) {
            Vec3[] directions = new Vec3[DANMAKU_RING_COUNT];
            for (int i = 0; i < directions.length; i++) {
                directions[i] = center.yRot((float) Math.toRadians(
                        DANMAKU_RING_START_DEGREES + i * DANMAKU_RING_STEP_DEGREES)).normalize();
            }
            return directions;
        }
        Vec3[] directions = new Vec3[DANMAKU_FAN_ANGLES.length];
        for (int i = 0; i < directions.length; i++) {
            directions[i] = center.yRot((float) Math.toRadians(DANMAKU_FAN_ANGLES[i])).normalize();
        }
        return directions;
    }

    private void showDanmakuWarning() {
        if (this.tickCount % 4 != 0) return;
        Vec3 origin = new Vec3(this.entityData.get(DATA_DANMAKU_ORIGIN));
        Vec3 center = new Vec3(this.entityData.get(DATA_DANMAKU_DIRECTION));
        if (center.lengthSqr() < 1.0E-4D) return;
        center = center.normalize();
        int pattern = this.entityData.get(DATA_DANMAKU_PATTERN);
        boolean ring = pattern == AnahitaSwordQiEntity.DANMAKU_RING;
        net.minecraft.core.particles.DustParticleOptions particle =
                ring ? DANMAKU_WARNING_PARTICLE : DANMAKU_FAN_WARNING_PARTICLE;
        // 星环只标出靠近圣女的一段弹道，缺口留白；扇符标出瞄准线，方便找出弹道间隙。
        double reach = ring ? 9.0D : 16.0D;
        for (Vec3 lane : danmakuDirections(pattern, center)) {
            Vec3 last = origin;
            for (double distance = 1.2D; distance <= reach; distance += 1.6D) {
                Vec3 at = origin.add(lane.scale(distance));
                if (!this.level().hasChunkAt(BlockPos.containing(at))
                        || this.level().clip(new ClipContext(last, at, ClipContext.Block.COLLIDER,
                                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.BLOCK) break;
                this.level().addParticle(particle, at.x, at.y, at.z, 0.0D, 0.0D, 0.0D);
                last = at;
            }
        }
    }

    private void tickDanmaku(LivingEntity player) {
        if (this.skillPhase == SKILL_WARNING) {
            if (this.skillTicks < DANMAKU_WARNING_TICKS) return;
            this.entityData.set(DATA_DANMAKU_WARNING, false);
            Vec3 origin = this.skillOrigin;
            Vec3 center = new Vec3(this.entityData.get(DATA_DANMAKU_DIRECTION));
            int pattern = this.entityData.get(DATA_DANMAKU_PATTERN);
            ServerLevel level = (ServerLevel) this.level();
            for (Vec3 direction : danmakuDirections(pattern, center)) {
                this.trackAttack(AnahitaSwordQiEntity.launchDanmaku(level, this, player.getUUID(), origin,
                        direction, pattern));
            }
            // 弹幕成型的短促音效与星光迸散，作为玩家辨认波次的节奏点。
            level.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    this.getSoundSource(), 0.8F, 1.5F);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z,
                    pattern == AnahitaSwordQiEntity.DANMAKU_RING ? 18 : 10, 0.25D, 0.15D, 0.25D, 0.04D);
            this.skillStep++;
            this.skillTicks = 0;
            if (this.skillStep < this.danmakuWaves) this.updateDanmakuWarning(player);
            else this.recoverSkill();
        } else if (this.skillTicks >= DANMAKU_RECOVERY_TICKS) {
            this.discardLaunchedAttacks();
            this.finishSkill();
        }
    }

    boolean canDanmakuHit(LivingEntity target) {
        return this.skill == SKILL_DANMAKU && this.isActiveChallenger(target);
    }

    private static void showCage(ServerLevel level, Vec3 origin, double radius) {
        for (int i = 0; i < 48; i++) {
            double angle = 2.0D * Math.PI * i / 48;
            if (Math.abs(Math.atan2(Math.sin(angle), Math.cos(angle))) < 0.32D) continue;
            for (int h = 0; h < 3; h++) level.sendParticles(ParticleTypes.END_ROD,
                    origin.x + Math.cos(angle) * radius, origin.y + h * 0.85D,
                    origin.z + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x + radius, origin.y + 0.2D,
                origin.z, 5, 0.1D, 0.2D, 0.1D, 0);
    }

    private static void showSkillLine(ServerLevel level, Vec3 from, Vec3 to,
            net.minecraft.core.particles.ParticleOptions particle) {
        int count = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 3));
        for (int i = 0; i <= count; i++) {
            Vec3 pos = from.lerp(to, (double) i / count);
            level.sendParticles(particle, pos.x, pos.y + 0.2D, pos.z, 1, 0, 0, 0, 0);
        }
    }

    private boolean withinSkillHeight(LivingEntity player, Vec3 origin) {
        return Math.abs(player.getY() - origin.y) <= SKILL_HEIGHT;
    }

    private boolean withinSkillCircle(LivingEntity player, Vec3 origin, double radius) {
        return this.withinSkillHeight(player, origin)
                && Math.pow(player.getX() - origin.x, 2) + Math.pow(player.getZ() - origin.z, 2) <= radius * radius;
    }

    private boolean skillHitAt(LivingEntity player, Vec3 at, double radius, float damage) {
        return this.isCombatTarget(player) && this.withinSkillCircle(player, at, radius)
                && player.hurt(this.damageSources().mobAttack(this), damage);
    }

    private void recoverSkill() {
        this.skillPhase = SKILL_RECOVER;
        this.skillTicks = 0;
    }

    private void finishSkill() {
        if (this.skill != 0) this.skillInterval = this.isEmpowered() ? 60 : 80;
        this.skill = 0;
        this.entityData.set(DATA_DANMAKU_WARNING, false);
        this.skillPhase = 0;
        this.skillTicks = 0;
        this.skillStep = 0;
        this.skillOrigin = null;
        this.skillDirection = null;
        this.skillHit = false;
        this.echoPositions.clear();
    }

    private void clearSkills() {
        this.finishSkill();
        this.positionHistory.clear();
        java.util.Arrays.fill(this.skillCooldowns, 0);
        this.skillInterval = 60;
        this.nextSkill = SKILL_DANMAKU;
    }

    private void tickShockwave(LivingEntity challenger) {
        if (this.paralysisTicks > 0 || this.escapeTicks > 0) return;
        if (!this.isCombatTarget(challenger)) {
            this.clearShockwave();
            return;
        }
        if (this.shockwaveCooldown > 0) this.shockwaveCooldown--;
        ServerLevel level = (ServerLevel) challenger.level();
        if (this.shockwaveOrigin == null) {
            if (this.skill != 0 || this.skillInterval > 0 || this.isCharging() || this.swordQiDirection != null
                    || this.shockwaveCooldown > 0 || this.distanceToSqr(challenger) > SHOCKWAVE_TRIGGER_RANGE * SHOCKWAVE_TRIGGER_RANGE
                    || !this.getSensing().hasLineOfSight(challenger)) return;
            this.shockwaveOrigin = this.position();
            this.shockwaveCooldown = SHOCKWAVE_COOLDOWN;
            this.shockwaveTicks = 0;
            this.shockwaveHits.clear();
            level.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    this.getSoundSource(), 1.0F, 0.6F);
        }
        Vec3 origin = this.shockwaveOrigin;
        int age = this.shockwaveTicks++;
        if (age < SHOCKWAVE_WARNING_TICKS) {
            if (age % 5 == 0) showShockwaveRing(level, origin, SHOCKWAVE_RADIUS, ParticleTypes.END_ROD);
            return;
        }
        int expansionAge = age - SHOCKWAVE_WARNING_TICKS + 1;
        double radius = SHOCKWAVE_RADIUS * expansionAge / SHOCKWAVE_EXPANSION_TICKS;
        showShockwaveRing(level, origin, radius, ParticleTypes.ELECTRIC_SPARK);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(origin, origin).inflate(radius), entity -> entity.isAlive() && !entity.isSpectator()
                        && (this.isNpcCombat() ? this.canAttack(entity)
                                : entity == challenger || isChallengerPet(entity, challenger.getUUID())))) {
            if (target.getBoundingBox().distanceToSqr(origin) > radius * radius
                    || !this.shockwaveHits.add(target.getUUID())) continue;
            Vec3 away = target.position().subtract(origin).multiply(1.0D, 0.0D, 1.0D).normalize();
            if (away.lengthSqr() == 0.0D) away = new Vec3(1.0D, 0.0D, 0.0D);
            target.hurt(this.damageSources().mobAttack(this), SHOCKWAVE_DAMAGE);
            target.setDeltaMovement(away.x * SHOCKWAVE_HORIZONTAL_IMPULSE, SHOCKWAVE_VERTICAL_IMPULSE,
                    away.z * SHOCKWAVE_HORIZONTAL_IMPULSE);
            target.hurtMarked = true;
        }
        if (expansionAge >= SHOCKWAVE_EXPANSION_TICKS) {
            this.shockwaveOrigin = null;
            this.shockwaveTicks = 0;
            this.shockwaveHits.clear();
        }
    }

    private static boolean isChallengerPet(LivingEntity entity, UUID challengerId) {
        if (entity instanceof TamableAnimal animal && !animal.isTame()) return false;
        if (entity instanceof AbstractHorse horse && !horse.isTamed()) return false;
        return entity instanceof OwnableEntity ownable && challengerId.equals(ownable.getOwnerUUID());
    }

    private static void showShockwaveRing(ServerLevel level, Vec3 origin, double radius,
            net.minecraft.core.particles.ParticleOptions particle) {
        for (int i = 0; i < 32; i++) {
            double angle = Math.PI * 2.0D * i / 32.0D;
            level.sendParticles(particle, origin.x + Math.cos(angle) * radius, origin.y + 0.2D,
                    origin.z + Math.sin(angle) * radius, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private void clearShockwave() {
        this.shockwaveOrigin = null;
        this.shockwaveTicks = 0;
        this.shockwaveCooldown = 0;
        this.shockwaveHits.clear();
    }

    private void tickQuartzCrosses(ServerPlayer challenger) {
        if (!(this.level() instanceof ServerLevel level)) return;
        boolean protectedNow = this.isInsideCrossField(challenger);
        this.entityData.set(DATA_CROSS_IMMUNITY, protectedNow);
        if (this.paralysisTicks > 0 || this.skill == SKILL_DANMAKU) return;
        if (protectedNow != this.crossImmuneLastTick) {
            if (protectedNow) this.clearDisciplineEffects();
            else this.showPassive(challenger);
            this.crossImmuneLastTick = protectedNow;
        }
        List<QuartzCrossEntity> crosses = level.getEntitiesOfClass(QuartzCrossEntity.class,
                challenger.getBoundingBox().inflate(48.0D), cross -> cross.belongsTo(this));
        if (crossReplenishTicks > 0) crossReplenishTicks--;
        if (crossReplenishTicks <= 0) {
            int missing = CROSS_COUNT - crosses.size();
            for (int i = 0; i < missing; i++) this.spawnQuartzCross(level, challenger, crosses);
            crossReplenishTicks = CROSS_REPLENISH_TICKS;
        }
        if (crossDestroyCooldown > 0) crossDestroyCooldown--;
        if (destroyingCross != null && (!destroyingCross.isAlive() || !destroyingCross.belongsTo(this)
                || !destroyingCross.canBeDestroyed() || this.distanceToSqr(destroyingCross) > 16.0D
                || !this.getSensing().hasLineOfSight(destroyingCross))) {
            destroyingCross.setDestructionWarning(false);
            destroyingCross = null;
            crossWarningTicks = 0;
        }
        if (destroyingCross == null) {
            if (crossDestroyCooldown > 0) return;
            destroyingCross = crosses.stream().filter(QuartzCrossEntity::canBeDestroyed)
                    .filter(cross -> this.distanceToSqr(cross) <= 16.0D && this.getSensing().hasLineOfSight(cross))
                    .min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (destroyingCross != null) {
                destroyingCross.setDestructionWarning(true);
                crossWarningTicks = CROSS_WARNING_TICKS;
            }
            return;
        }
        if (--crossWarningTicks <= 0) {
            destroyingCross.destroyByOwner(this);
            destroyingCross = null;
            crossDestroyCooldown = CROSS_DESTROY_COOLDOWN;
        }
    }

    private void spawnQuartzCross(ServerLevel level, ServerPlayer challenger, List<QuartzCrossEntity> existing) {
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            double distance = 4.0D + this.random.nextDouble() * 6.0D;
            int x = Mth.floor(challenger.getX() + Math.cos(angle) * distance);
            int z = Mth.floor(challenger.getZ() + Math.sin(angle) * distance);
            BlockPos column = new BlockPos(x, Mth.floor(challenger.getY()), z);
            if (!level.hasChunkAt(column)) continue;
            if (!level.getWorldBorder().isWithinBounds(column)) continue;
            BlockPos ground = column.above();
            int minY = Math.max(column.getY() - 3, level.getMinBuildHeight() + 1);
            while (ground.getY() >= minY
                    && !level.getBlockState(ground.below()).isSolidRender(level, ground.below())) {
                ground = ground.below();
            }
            if (ground.getY() < minY) continue;
            Vec3 location = Vec3.atBottomCenterOf(ground);
            if (existing.stream().anyMatch(cross -> cross.distanceToSqr(location) < 25.0D)) continue;
            QuartzCrossEntity cross = ModEntities.QUARTZ_CROSS.get().create(level);
            if (cross == null) return;
            cross.setPos(location.x, location.y, location.z);
            AABB landingBox = cross.getBoundingBox();
            // 检查从起点到落点的整段空间；低天花板下缩短下落距离。
            double drop = 0.25D;
            if (level.getBlockCollisions(cross, landingBox.expandTowards(0.0D, drop, 0.0D)).iterator().hasNext()) continue;
            for (int height = 1; height <= 8; height++) {
                if (level.getBlockCollisions(cross, landingBox.expandTowards(0.0D, height, 0.0D)).iterator().hasNext()) break;
                drop = height;
            }
            cross.setOwner(this);
            cross.setPos(location.x, location.y + drop, location.z);
            if (level.addFreshEntity(cross)) existing.add(cross);
            return;
        }
    }

    private void clearQuartzCrosses() {
        if (this.level() instanceof ServerLevel level) {
            for (QuartzCrossEntity cross : level.getEntitiesOfClass(QuartzCrossEntity.class,
                    new AABB(level.getWorldBorder().getMinX(), level.getMinBuildHeight(), level.getWorldBorder().getMinZ(),
                            level.getWorldBorder().getMaxX(), level.getMaxBuildHeight(), level.getWorldBorder().getMaxZ()),
                    entity -> entity.belongsTo(this))) cross.discard();
        }
        if (this.destroyingCross != null) this.destroyingCross.setDestructionWarning(false);
        this.destroyingCross = null;
        this.crossWarningTicks = 0;
        this.crossReplenishTicks = 0;
        this.crossDestroyCooldown = 0;
        this.entityData.set(DATA_CROSS_IMMUNITY, false);
    }

    private void suspendPassive() {
        // 暂停撤下效果和待执行招式，但保留本轮时间及反制进度。
        this.clearDisciplineEffects();
        this.entityData.set(DATA_ACTIVE_DISCIPLINES, 0);
        this.entityData.set(DATA_ATTACK_LOCK, false);
        this.updateBossName();
    }

    private void clearDisciplineEffects() {
        this.passiveMark = null;
        this.markTicks = 0;
        this.counterTicks = 0;
        this.sidestepPosition = null;
        this.sidestepTicks = 0;
        this.resetLateralMovement();
        this.resetItemUse();
        this.clearPlayerControls();
        if (this.disciplineBowCharge) this.cancelBowCharge();
        for (Entity arrow : this.disciplineArrows) arrow.discard();
        this.disciplineArrows.clear();
        var movement = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) movement.removeModifier(FINAL_SPEED_ID);
    }

    private void clearPassive() {
        this.paralysisTicks = 0;
        this.comboHits = 0;
        this.escapeCooldown = 0;
        this.escapeTicks = 0;
        this.escapeDestination = null;
        this.suspendPassive();
        this.clearShockwave();
        this.clearSkills();
        this.discardLaunchedAttacks();
        this.nextDisciplineMask = 0;
        this.disciplineMask = 0;
        this.disciplineElapsed = 0;
        this.nextCycleDuration = 0;
        this.disciplineDuration = 0;
        this.resetPassiveProgress();
    }

    private void resetPassiveProgress() {
        this.meleeCounterplayHits = 0;
        this.nonProjectileHits = 0;
        this.alternateTypeHits = 0;
        this.lastMeleeHit = -20;
        this.repeatedTypeHits = 0;
        this.lastAttackType = null;
        this.adaptedAttackType = null;
        this.absorptionBudget = 0.0F;
        this.counterCooldown = 0;
        this.sidestepUsed = false;
        this.marksStarted = 0;
        this.lockWarningShown = false;
    }

    private void discardLaunchedAttacks() {
        for (Entity attack : this.launchedAttacks) {
            if (!attack.isRemoved()) attack.discard();
        }
        this.launchedAttacks.clear();
    }

    /** 通用负移速清理必须保留挑战控制；它只由施加控制的 Boss 管理。 */
    public static boolean isChallengeControlModifier(ResourceLocation id) {
        return EndboundEmber.MODID.equals(id.getNamespace()) && id.getPath().startsWith(CONTROL_MODIFIER_PREFIX);
    }

    private ResourceLocation controlModifierId(int discipline) {
        return EndboundEmber.id(CONTROL_MODIFIER_PREFIX + this.getStringUUID() + "/" + discipline);
    }

    private void clearPlayerControls() {
        if (this.controlledPlayer == null) return;
        this.clearPlayerControls(this.controlledPlayer);
        this.controlledPlayer = null;
    }

    private void clearPlayerControls(LivingEntity player) {
        var movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) {
            movement.removeModifier(this.controlModifierId(1));
            movement.removeModifier(this.controlModifierId(7));
        }
        var attackSpeed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (attackSpeed != null) attackSpeed.removeModifier(this.controlModifierId(2));
        var jump = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null) jump.removeModifier(this.controlModifierId(7));
    }

    private void updatePlayerControls(LivingEntity player) {
        if (!this.isCombatTarget(player) || player instanceof Player human && isDisciplineImmune(human)) {
            this.clearPlayerControls();
            return;
        }
        if (this.controlledPlayer != player) this.clearPlayerControls();
        if (!this.hasDiscipline(1) && !this.hasDiscipline(2) && !this.hasDiscipline(7)) return;
        this.controlledPlayer = player;
        if (this.hasDiscipline(1)) {
            applyControl(player.getAttribute(Attributes.MOVEMENT_SPEED), this.controlModifierId(1),
                    -0.20D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
        if (this.hasDiscipline(2)) {
            // II 合拍的韵脚：把戒律 II 的攻速降低从 35% 压到最多 15%。
            applyControl(player.getAttribute(Attributes.ATTACK_SPEED), this.controlModifierId(2),
                    this.sonnet.has(2) ? -0.15D : -0.25D,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
        if (this.hasDiscipline(7)) {
            applyControl(player.getAttribute(Attributes.MOVEMENT_SPEED), this.controlModifierId(7),
                    -0.25D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyControl(player.getAttribute(Attributes.JUMP_STRENGTH), this.controlModifierId(7),
                    -0.50D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
    }

    private static void applyControl(AttributeInstance attribute,
            ResourceLocation id, double amount, AttributeModifier.Operation operation) {
        if (attribute != null && !attribute.hasModifier(id)) {
            attribute.addTransientModifier(new AttributeModifier(id, amount, operation));
        }
    }

    private void selectDisciplineMask() {
        if (this.random.nextFloat() < 0.01F) {
            this.nextDisciplineMask = ALL_DISCIPLINES_MASK;
            this.nextCycleDuration = 120;
            return;
        }
        int count = 2 + this.random.nextInt(2);
        int[] deck = new int[DISCIPLINE_MIN_TICKS.length - 1];
        for (int i = 0; i < deck.length; i++) deck[i] = i + 1;
        for (int i = deck.length - 1; i > 0; i--) {
            int j = this.random.nextInt(i + 1);
            int card = deck[i];
            deck[i] = deck[j];
            deck[j] = card;
        }
        this.nextDisciplineMask = 0;
        int duration = 0;
        for (int i = 0; i < count; i++) {
            int discipline = deck[i];
            this.nextDisciplineMask |= disciplineBit(discipline);
            int minimum = DISCIPLINE_MIN_TICKS[discipline];
            int range = DISCIPLINE_MAX_TICKS[discipline] - minimum;
            duration = Math.max(duration, minimum + (range == 0 ? 0 : this.random.nextInt(range + 1)));
        }
        this.nextCycleDuration = duration;
    }

    private void advancePassive(LivingEntity player) {
        if (this.nextDisciplineMask == 0) this.selectDisciplineMask();
        this.clearDisciplineEffects();
        this.disciplineMask = this.nextDisciplineMask;
        this.disciplineDuration = this.nextCycleDuration;
        this.disciplineElapsed = 0;
        this.resetPassiveProgress();
        this.counterCooldown = COUNTER_COOLDOWN_TICKS;
        this.nextBowTick = 8 + this.random.nextInt(9);
        this.nextSidestepTick = 15 + this.random.nextInt(21);
        this.nextMarkTick = 6 + this.random.nextInt(13);
        if (this.hasDiscipline(13)) this.absorptionBudget = DISCIPLINE_ABSORPTION;
        this.selectDisciplineMask();
        if (!this.swordQiAllowed()) this.cancelSwordQiCharge();
        this.showPassive(player);
    }

    private void showPassive(LivingEntity player) {
        if (this.skill == SKILL_DANMAKU) return;
        this.entityData.set(DATA_ACTIVE_DISCIPLINES, this.disciplineMask);
        this.entityData.set(DATA_ATTACK_LOCK, this.hasDiscipline(5));
        this.updateBossName();
        this.updatePlayerControls(player);
        this.updateFinalSpeed();
    }

    private void updateFinalSpeed() {
        var movement = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (!this.hasDiscipline(14) || !this.disciplinesAffectChallenger()) {
            if (movement != null) movement.removeModifier(FINAL_SPEED_ID);
            return;
        }
        if (movement == null) return;
        double bonus = this.getHealth() <= this.getMaxHealth() * 0.25F ? 0.35D : 0.20D;
        var current = movement.getModifier(FINAL_SPEED_ID);
        if (current != null && current.amount() == bonus) return;
        movement.removeModifier(FINAL_SPEED_ID);
        movement.addTransientModifier(new AttributeModifier(FINAL_SPEED_ID, bonus,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private void tickPassive(LivingEntity player) {
        if (!this.isCombatTarget(player)) return;
        if (this.paralysisTicks > 0) {
            this.getNavigation().stop();
            this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);
            if (--this.paralysisTicks == 0) this.advancePassive(player);
            return;
        }
        if (this.disciplineMask == 0 || this.skill == SKILL_DANMAKU) return;
        // 戒律 V 的代价直接扣生命，不进入伤害事件，避免被自身免疫、护甲或伤害上限抵消。
        // 与当前戒律轮同步计时，即便挑战者借助光环/十字免疫戒律，代价也仍然支付。
        if (this.hasDiscipline(5) && this.disciplineElapsed % 2 == 1) {
            float cost = this.disciplineMask == ALL_DISCIPLINES_MASK ? 5.0F : 2.0F;
            this.setHealth(Math.max(0.0F, this.getHealth() - cost));
            if (this.getHealth() <= 0.0F) {
                this.die(player instanceof Player human ? this.damageSources().playerAttack(human)
                        : this.damageSources().mobAttack(player));
                return;
            }
        }
        if (this.disciplinesAffectChallenger() && this.entityData.get(DATA_ACTIVE_DISCIPLINES) != this.disciplineMask) {
            this.showPassive(player);
        }
        this.disciplineElapsed++;
        if (this.disciplinesAffectChallenger()) {
            this.updatePlayerControls(player);
            this.updateFinalSpeed();
            if (!this.swordQiAllowed()) this.cancelSwordQiCharge();
            if (this.hasDiscipline(10) && this.counterCooldown > 0) this.counterCooldown--;
            if (this.hasDiscipline(10) && this.counterTicks > 0 && --this.counterTicks == 0
                    && this.distanceToSqr(player) <= COUNTER_RADIUS * COUNTER_RADIUS
                    && this.getSensing().hasLineOfSight(player)) player.hurt(this.damageSources().mobAttack(this), 12.0F);
            if (this.disciplineDuration - this.disciplineElapsed <= LOCK_WARNING_TICKS && !this.lockWarningShown
                    && (this.nextDisciplineMask & disciplineBit(5)) != 0) {
                this.warnAttackLock(player);
                this.lockWarningShown = true;
            }
            if (this.passiveMark != null) this.tickPassiveMark(player);
            this.tickSidestep(player);
            if (this.hasDiscipline(4)) this.tickDisciplineBow(player);
            if (this.hasDiscipline(6)) this.tickItemUse(player);
            if (this.hasDiscipline(9)) this.trackLateralMovement(player);
            if (this.hasDiscipline(12) && this.passiveMark == null && this.marksStarted < 2
                    && this.disciplineElapsed <= this.disciplineDuration - MARK_WARNING_TICKS
                    && this.disciplineElapsed >= this.nextMarkTick && this.distanceToSqr(player) <= 144.0D) {
                this.placePassiveMark(player);
            }
        } else {
            this.clearDisciplineEffects();
        }

        if (this.disciplineElapsed >= this.disciplineDuration || this.canEndRoundEarly()) {
            if (this.hasDiscipline(5)) {
                this.paralysisTicks = this.disciplineMask == ALL_DISCIPLINES_MASK ? 120 : 60;
                this.disciplineMask = 0;
                this.suspendPassive();
                this.clearShockwave();
                this.clearSkills();
                this.discardLaunchedAttacks();
                this.stopCombat();
                this.escapeTicks = 0;
                this.escapeDestination = null;
                this.comboHits = 0;
                this.recoveryTicks = 0;
            } else {
                this.advancePassive(player);
            }
        }
    }

    private boolean canEndRoundEarly() {
        // 只有整轮所有戒律均完成反制，才提前换轮，避免截断其他戒律。
        for (int i = 1; i < DISCIPLINE_MIN_TICKS.length; i++) {
            if (!this.hasDiscipline(i)) continue;
            boolean countered = switch (i) {
                case 2 -> this.disciplineElapsed >= EARLY_SWITCH_TICKS && this.meleeCounterplayHits >= 2;
                case 3 -> this.disciplineElapsed >= EARLY_SWITCH_TICKS && this.nonProjectileHits >= 2;
                case 8 -> this.disciplineElapsed >= EARLY_SWITCH_TICKS && this.alternateTypeHits >= 2;
                case 13 -> this.disciplineElapsed >= ABSORPTION_EARLY_SWITCH_TICKS && this.absorptionBudget <= 0.0F;
                default -> false;
            };
            if (!countered) return false;
        }
        return true;
    }

    private void tickDisciplineBow(LivingEntity player) {
        int remaining = this.disciplineDuration - this.disciplineElapsed;
        if (this.isCharging() || this.skill != 0) return;
        double distanceSqr = this.distanceToSqr(player);
        if (!this.disciplinesAffectChallenger()
                || remaining <= CHARGE_TICKS + 2 * ARROW_RELEASE_INTERVAL + LOCK_WARNING_TICKS
                || this.disciplineElapsed < this.nextBowTick || this.rangedCooldown > 0
                || this.swordQiDirection != null
                || distanceSqr <= 100.0D || distanceSqr > RANGED_RANGE * RANGED_RANGE
                || !this.getSensing().hasLineOfSight(player) || !this.isRangedStance()) return;
        this.startBowCharge(((ServerLevel) player.level()), player);
        this.disciplineBowCharge = true;
        this.chargeTicks = -1;
        this.nextBowTick = this.disciplineElapsed + 60 + this.random.nextInt(21);
    }

    private void placePassiveMark(LivingEntity player) {
        Vec3 feet = player.position().add(0.0D, 0.05D, 0.0D);
        var ground = ((ServerLevel) player.level()).clip(new ClipContext(feet,
                new Vec3(feet.x, player.level().getMinBuildHeight(), feet.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (ground.getType() != HitResult.Type.BLOCK) {
            this.nextMarkTick = this.disciplineElapsed + 10;
            return;
        }
        this.passiveMark = ground.getLocation();
        this.markTicks = 0;
        this.marksStarted++;
        showMarkWarning(((ServerLevel) player.level()), this.passiveMark);
    }

    private void warnAttackLock(LivingEntity player) {
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2.0D * i / 16.0D;
            ((ServerLevel) player.level()).sendParticles(ParticleTypes.END_ROD,
                    player.getX() + Math.cos(angle) * 0.8D, player.getY() + 0.1D,
                    player.getZ() + Math.sin(angle) * 0.8D, 1, 0, 0, 0, 0);
        }
    }

    private void tickPassiveMark(LivingEntity player) {
        ServerLevel level = ((ServerLevel) player.level());
        if (++this.markTicks < MARK_WARNING_TICKS) {
            if (this.markTicks % 5 == 0) showMarkWarning(level, this.passiveMark);
            return;
        }
        Vec3 mark = this.passiveMark;
        this.passiveMark = null;
        this.markTicks = 0;
        this.nextMarkTick = this.disciplineElapsed + 8 + this.random.nextInt(9);
        DawnJudgementThunder thunder = ModEntities.DAWN_JUDGEMENT_THUNDER.get().create(level);
        if (thunder != null) {
            thunder.setPos(mark);
            level.addFreshEntity(thunder);
        }
        var box = player.getBoundingBox();
        double dx = Math.max(0.0D, Math.max(box.minX - mark.x, mark.x - box.maxX));
        double dz = Math.max(0.0D, Math.max(box.minZ - mark.z, mark.z - box.maxZ));
        double dy = Math.max(0.0D, Math.max(box.minY - mark.y, mark.y - box.maxY));
        if (dx * dx + dz * dz <= MARK_RADIUS * MARK_RADIUS && dy <= MARK_VERTICAL_TOLERANCE) {
            // XII 有声的句点：落雷标记伤害降低 30%。
            float damage = this.sonnet.has(12) ? 12.0F * 0.7F : 12.0F;
            player.hurt(this.damageSources().mobAttack(this), damage);
        }
    }

    private void tickItemUse(LivingEntity player) {
        ItemStack stack = player.getUseItem();
        if (!player.isUsingItem() || player.isBlocking() || stack.getItem() instanceof ShieldItem
                || stack.getUseAnimation() == UseAnim.BLOCK) {
            this.resetItemUse();
            return;
        }
        int used = player.getTicksUsingItem();
        if (this.lastUseTicks >= 0 && used == this.lastUseTicks + 1
                && player.getUsedItemHand() == this.lastUseHand && stack == this.lastUseStack) {
            this.continuousUseTicks++;
        } else {
            this.continuousUseTicks = 0;
        }
        this.lastUseStack = stack;
        this.lastUseTicks = used;
        this.lastUseHand = player.getUsedItemHand();
        if (this.continuousUseTicks >= ITEM_USE_INTERRUPT_TICKS) {
            // VI 不中断的句子：每 20 秒豁免一次戒律 VI 的强制打断。
            if (this.sonnet.tryPreventInterrupt()) {
                this.resetItemUse();
                return;
            }
            player.stopUsingItem();
            ((ServerLevel) player.level()).playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    this.getSoundSource(), 1.0F, 0.8F);

            this.resetItemUse();
        }
    }

    private void resetItemUse() {
        this.lastUseTicks = -1;
        this.continuousUseTicks = 0;
        this.lastUseHand = null;
        this.lastUseStack = null;
    }

    private void trackLateralMovement(LivingEntity player) {
        if (this.disciplineElapsed < this.nextSidestepTick
                || this.disciplineElapsed > this.disciplineDuration - SPECIAL_WARNING_TICKS || this.sidestepUsed
                || !this.getSensing().hasLineOfSight(player)) {
            this.resetLateralMovement();
            return;
        }
        Vec3 previous = this.previousPlayerPosition;
        this.previousPlayerPosition = player.position();
        if (previous == null) return;
        Vec3 delta = player.position().subtract(previous);
        Vec3 forward = player.position().subtract(this.position()).multiply(1, 0, 1).normalize();
        Vec3 horizontal = delta.multiply(1, 0, 1);
        double side = forward.x * horizontal.z - forward.z * horizontal.x;
        int direction = horizontal.lengthSqr() < 0.0004D || Math.abs(side) < horizontal.length() * 0.55D
                ? 0 : side > 0 ? 1 : -1;
        if (direction != 0 && direction == this.lateralDirection) this.lateralTicks++;
        else { this.lateralDirection = direction; this.lateralTicks = direction == 0 ? 0 : 1; }
        if (this.lateralTicks < 20) return;
        this.sidestepPosition = player.position();
        this.sidestepTicks = SPECIAL_WARNING_TICKS;
        this.sidestepUsed = true;
        this.resetLateralMovement();
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * 2.0D * i / 12.0D;
            ((ServerLevel) player.level()).sendParticles(ParticleTypes.END_ROD,
                    this.sidestepPosition.x + Math.cos(angle) * 1.0D, this.sidestepPosition.y + 0.1D,
                    this.sidestepPosition.z + Math.sin(angle) * 1.0D, 1, 0, 0, 0, 0);
        }
    }

    private void tickSidestep(LivingEntity player) {
        if (this.sidestepTicks <= 0 || this.sidestepPosition == null) return;
        if (--this.sidestepTicks > 0) {
            if (this.sidestepTicks % 2 == 0) showMarkWarning(((ServerLevel) player.level()), this.sidestepPosition);
            return;
        }
        Vec3 marked = this.sidestepPosition;
        this.sidestepPosition = null;
        if (!this.getSensing().hasLineOfSight(player)) return;
        Vec3 side = marked.subtract(this.position()).multiply(1, 0, 1).normalize();
        if (side.lengthSqr() == 0.0D) return;
        Vec3 perpendicular = new Vec3(-side.z, 0, side.x);
        for (int sign : new int[] {1, -1}) {
            for (int distance = 2; distance <= 5; distance++) {
                double x = marked.x + perpendicular.x * distance * sign;
                double z = marked.z + perpendicular.z * distance * sign;
                BlockPos pos = BlockPos.containing(x, marked.y, z);
                if (!this.level().hasChunkAt(pos) || !this.level().getWorldBorder().isWithinBounds(pos)
                        || WalkNodeEvaluator.getPathTypeStatic(this, pos) != PathType.WALKABLE) continue;
                var box = this.getBoundingBox().move(x - this.getX(), marked.y - this.getY(), z - this.getZ());
                if (!this.level().noCollision(this, box)) continue;
                this.getNavigation().stop();
                this.teleportTo(x, marked.y, z);
                // IX 写满的行间：圣女借戒律 IX 突袭后，挑战者获得 4 秒反应时间。
                this.sonnet.triggerAmbush();
                return;
            }
        }
    }

    private void resetLateralMovement() {
        this.previousPlayerPosition = null;
        this.lateralDirection = 0;
        this.lateralTicks = 0;
    }

    private static void showMarkWarning(ServerLevel level, Vec3 mark) {
        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2.0D * i / 24.0D;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    mark.x + Math.cos(angle) * MARK_RADIUS, mark.y + 0.08D,
                    mark.z + Math.sin(angle) * MARK_RADIUS, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private void cancelCharge() {
        this.cancelSwordQiCharge();
        this.cancelBowCharge();
    }

    private void cancelSwordQiCharge() {
        if (this.swordQiDirection != null) this.swordQiCooldown = 0;
        this.swordQiChargeTicks = 0;
        this.swordQiDirection = null;
        this.swordQiChallenger = null;
        this.entityData.set(DATA_SWORD_QI_CHARGING, false);
    }

    private void cancelBowCharge() {
        this.disciplineBowCharge = false;
        this.chargeTicks = 0;
        this.arrowsRemaining = 0;
        this.nextArrowTick = 0;
        this.aimedPosition = null;
        this.warningPosition = null;
        this.entityData.set(DATA_CHARGING, false);
    }

    private void stopCombat() {
        this.cancelCharge();
        this.entityData.set(DATA_RANGED_STANCE, false);
        this.setAggressive(false);
        this.getNavigation().stop();
        this.meleeCooldown = 0;
        this.rangedCooldown = 20;
    }

    private boolean swordQiAllowed() {
        return !this.disciplinesAffectChallenger() || (!this.hasDiscipline(6) && this.launchedSwordQiAllowed());
    }

    private boolean launchedSwordQiAllowed() {
        return !this.disciplinesAffectChallenger() || (!this.hasDiscipline(5) && !this.hasDiscipline(7)
                && !this.hasDiscipline(10) && !this.hasDiscipline(12));
    }

    boolean canSwordQiHit(LivingEntity target, boolean empoweredMelee) {
        return this.isCombatTarget(target)
                && (empoweredMelee ? this.isEmpowered() : this.launchedSwordQiAllowed());
    }

    private void tickSwordQiCharge(ServerLevel level, LivingEntity target) {
        Vec3 direction = this.swordQiDirection;
        if (direction == null || !this.swordQiAllowed()
                || !target.getUUID().equals(this.swordQiChallenger)
                || !this.isCombatTarget(target)) {
            this.cancelCharge();
            return;
        }
        Vec3 origin = this.getEyePosition();
        Vec3 aim = origin.add(direction.scale(12.0D));
        this.getLookControl().setLookAt(aim.x, aim.y, aim.z, 30.0F, 30.0F);
        if (this.swordQiChargeTicks % 3 == 0) {
            var obstruction = level.clip(new ClipContext(origin, aim,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            double visibleLength = origin.distanceTo(obstruction.getLocation());
            for (double d = 0.5D; d <= visibleLength; d += 0.5D) {
                AnahitaSwordQiEntity.sendQiParticle(level, origin.add(direction.scale(d)));
            }
        }
        if (this.swordQiChargeTicks++ >= SWORD_QI_CHARGE_TICKS) {
            this.swing(InteractionHand.MAIN_HAND);
            this.trackAttack(AnahitaSwordQiEntity.launch(level, this, target.getUUID(), origin, direction));
            this.cancelSwordQiCharge();
            this.swordQiCooldown = SWORD_QI_COOLDOWN;
            this.rangedCooldown = RANGED_COOLDOWN;
        }
    }

    /** 每发箭矢发射前更新瞄点，连续射击跟随挑战者移动。 */
    private void tickRangedAttack(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel level)) return;
        if (this.isCharging()) {
            if (!this.validBowTarget(target)) {
                this.cancelBowCharge();
                return;
            }
            this.tickBowCharge(level);
            return;
        }
        if (this.skill != 0 || this.shockwaveOrigin != null || this.rangedCooldown > 0) return;
        if (this.hasDiscipline(4) && this.disciplinesAffectChallenger()) return; // IV 由戒律调度起手。
        double distanceSqr = this.distanceToSqr(target);
        if (this.swordQiCooldown == 0 && distanceSqr >= 25.0D && distanceSqr <= 144.0D
                && this.swordQiAllowed()) {
            this.swordQiDirection = target.getBoundingBox().getCenter().subtract(this.getEyePosition()).normalize();
            this.swordQiChallenger = target.getUUID();
            this.swordQiCooldown = SWORD_QI_COOLDOWN;
            this.entityData.set(DATA_SWORD_QI_CHARGING, true);
            level.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    this.getSoundSource(), 1.0F, 1.5F);
            this.tickSwordQiCharge(level, target);
            return;
        }
        this.startBowCharge(level, target);
    }

    private boolean validBowTarget(LivingEntity target) {
        double distanceSqr = this.distanceToSqr(target);
        return this.isRangedStance() && this.hasCombatTarget() && target.isAlive()
                && distanceSqr > MELEE_ENTER_RANGE * MELEE_ENTER_RANGE
                && distanceSqr <= RANGED_RANGE * RANGED_RANGE
                && this.getSensing().hasLineOfSight(target)
                && (!this.disciplineBowCharge || (this.hasDiscipline(4) && this.disciplinesAffectChallenger()));
    }

    private void startBowCharge(ServerLevel level, LivingEntity target) {
        this.aimedPosition = target.getBoundingBox().getCenter();
        this.warningPosition = target.position();
        this.chargeTicks = 0;
        this.arrowsRemaining = BURST_ARROW_COUNT;
        this.nextArrowTick = CHARGE_TICKS;
        this.entityData.set(DATA_CHARGING, true);
        level.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                this.getSoundSource(), 1.0F, 0.8F);
    }

    private void tickBowCharge(ServerLevel level) {
        LivingEntity target = this.getTarget();
        if (target == null || !this.validBowTarget(target)
                || (this.disciplineBowCharge && !this.disciplinesAffectChallenger())) {
            this.cancelBowCharge();
            return;
        }
        this.aimedPosition = target.getBoundingBox().getCenter();
        this.warningPosition = target.position();
        Vec3 aim = this.aimedPosition;
        this.getLookControl().setLookAt(aim.x, aim.y, aim.z, 30.0F, 30.0F);
        if (this.warningPosition != null) {
            for (int i = 0; i < 12; i++) {
                double angle = Math.PI * 2.0D * i / 12.0D;
                level.sendParticles(ParticleTypes.END_ROD,
                        this.warningPosition.x + Math.cos(angle) * 0.8D,
                        this.warningPosition.y + 0.1D,
                        this.warningPosition.z + Math.sin(angle) * 0.8D,
                        1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
        }
        Vec3 bow = this.getEyePosition().add(this.getLookAngle().scale(0.6D));
        level.sendParticles(ParticleTypes.END_ROD, bow.x, bow.y, bow.z,
                3, 0.12D, 0.12D, 0.12D, 0.01D);
        this.chargeTicks++;
        if (this.chargeTicks < this.nextArrowTick || this.aimedPosition == null) return;
        this.swing(InteractionHand.MAIN_HAND);
        DawnArrowEntity arrow = DawnBreakBowItem.shootFromBoss(level, this, this.aimedPosition, ARROW_DAMAGE);
        if (arrow != null) arrow.bindAnahitaTarget(this, target);
        this.trackAttack(arrow);
        if (this.disciplineBowCharge && arrow != null) {
            this.disciplineArrows.removeIf(Entity::isRemoved);
            this.disciplineArrows.add(arrow);
        }
        this.arrowsRemaining--;
        if (this.arrowsRemaining <= 0) {
            this.cancelBowCharge();
            this.rangedCooldown = RANGED_COOLDOWN;
            return;
        }
        this.nextArrowTick += ARROW_RELEASE_INTERVAL;
    }

    private void trackAttack(Entity attack) {
        this.launchedAttacks.removeIf(Entity::isRemoved);
        if (attack != null) this.launchedAttacks.add(attack);
    }

    private void observeEffectiveHit(DamageSource source) {
        if (this.disciplineMask == 0 || !this.disciplinesAffectChallenger()) return;
        boolean projectile = source.is(DamageTypeTags.IS_PROJECTILE);
        Player attacker = this.findPlayerAttacker(source.getEntity());
        boolean challengerHit = this.isNpcCombat() ? source.getEntity() == this.npcTarget
                : attacker != null && attacker.getUUID().equals(this.challengerId);
        boolean meleeHit = source.is(DamageTypes.PLAYER_ATTACK)
                || this.isNpcCombat() && (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
        if (this.hasDiscipline(2) && challengerHit && meleeHit && !projectile
                && this.disciplineElapsed - this.lastMeleeHit >= 20) {
            this.meleeCounterplayHits++;
            this.lastMeleeHit = this.disciplineElapsed;
        }
        if (this.hasDiscipline(3) && challengerHit && !projectile) this.nonProjectileHits++;
        if (this.hasDiscipline(8) && challengerHit) {
            if (Objects.equals(source.typeHolder(), this.lastAttackType)) this.repeatedTypeHits++;
            else { this.lastAttackType = source.typeHolder(); this.repeatedTypeHits = 1; }
            if (this.adaptedAttackType == null && this.repeatedTypeHits >= 3) this.adaptedAttackType = source.typeHolder();
            else if (this.adaptedAttackType != null && !Objects.equals(source.typeHolder(), this.adaptedAttackType)) {
                this.alternateTypeHits++;
            }
        }
        if (this.hasDiscipline(12) && this.passiveMark == null && this.marksStarted < 2
                && this.disciplineElapsed <= this.disciplineDuration - MARK_WARNING_TICKS
                && this.disciplineElapsed >= this.nextMarkTick) this.nextMarkTick = this.disciplineElapsed;
        if (this.hasDiscipline(9)) this.resetLateralMovement();
        if (this.hasDiscipline(10) && challengerHit && meleeHit && !projectile
                && this.counterCooldown == 0 && this.counterTicks == 0) {
            this.counterTicks = SPECIAL_WARNING_TICKS;
            this.counterCooldown = COUNTER_COOLDOWN_TICKS;
        }
    }

    /** 近距离连续三次有效近战命中后侧撤；不提供无敌帧，也不打断主动技能的预警/后摇。 */
    private void tryComboEscape(DamageSource source) {
        if (this.paralysisTicks > 0 || !(source.getEntity() instanceof ServerPlayer player)
                || !this.isActiveChallenger(player) || source.getDirectEntity() != player
                || !source.is(DamageTypes.PLAYER_ATTACK) || this.distanceToSqr(player) > 36.0D) return;
        this.comboHits = this.tickCount - this.lastComboHit <= 40 ? this.comboHits + 1 : 1;
        this.lastComboHit = this.tickCount;
        if (this.comboHits < 3 || this.escapeCooldown > 0 || this.skill != 0
                || this.shockwaveOrigin != null || !this.onGround()) return;
        ServerLevel level = (ServerLevel) this.level();
        Vec3 away = this.position().subtract(player.position()).multiply(1.0D, 0.0D, 1.0D).normalize();
        if (away.lengthSqr() < 0.01D) away = new Vec3(1.0D, 0.0D, 0.0D);
        double side = this.random.nextBoolean() ? 1.0D : -1.0D;
        for (int attempt = 0; attempt < 2; attempt++) {
            Vec3 direction = away.scale(0.6D).add(-away.z * side, 0.0D, away.x * side).normalize();
            Vec3 destination = this.position().add(direction.scale(3.0D));
            side = -side;
            if (!this.safePath(level, this.position(), destination)) continue;
            boolean clear = true;
            // 按自身完整碰撞箱逐段检查，避免横撤穿墙或挤进狭窄地形。
            for (int step = 1; step <= 6; step++) {
                Vec3 offset = destination.subtract(this.position()).scale(step / 6.0D);
                if (!level.getWorldBorder().isWithinBounds(this.getBoundingBox().move(offset))
                        || !level.noCollision(this, this.getBoundingBox().move(offset))) {
                    clear = false;
                    break;
                }
            }
            if (!clear) continue;
            this.cancelCharge();
            this.escapeDestination = destination;
            this.escapeTicks = 8;
            this.escapeCooldown = 100;
            this.comboHits = 0;
            this.getNavigation().stop();
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.5D,
                    this.getZ(), 12, 0.3D, 0.3D, 0.3D, 0.02D);
            return;
        }
    }

    public void hurtByPlayerShockwave(DamageSource source, float amount) {
        this.playerShockwaveSource = source;
        try {
            this.hurt(source, amount);
        } finally {
            this.playerShockwaveSource = null;
        }
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (this.damageAttempt != null && this.damageAttempt.source == this.playerShockwaveSource) return;
        super.knockback(strength, x, z);
    }

    /** 挑战者本人及其有归属协战可以伤害；无归属环境伤害不参与决斗。 */
    public boolean canReceiveChallengeDamage(DamageSource source) {
        if (this.level().isClientSide || this.state != STATE_FIGHTING || this.abandonedTicks > 0) return false;
        ServerPlayer challenger = this.getChallenger();
        if (challenger == null || !this.isActiveChallenger(challenger)) return false;
        Player attacker = this.findPlayerAttacker(source.getEntity());
        return attacker != null && attacker.getUUID().equals(this.challengerId);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // 必须先验来源，避免旁人触发戒律、受击记录及伤害事件的附带效果。
        if (!this.level().isClientSide && this.state == STATE_FIGHTING
                && !source.is(DamageTypes.GENERIC_KILL) && !this.canReceiveChallengeDamage(source)) return false;
        if (!this.level().isClientSide && (this.state == STATE_PREPARING || this.npcTruceTicks > 0)
                && !source.is(DamageTypes.GENERIC_KILL)) return false;
        if (!this.level().isClientSide && this.state == STATE_IDLE && this.npcTruceTicks == 0
                && source.getEntity() instanceof LivingEntity attacker) {
            UUID previous = this.npcRetaliationTarget;
            this.npcRetaliationTarget = attacker.getUUID();
            if (!this.isNpcTargetAllowed(attacker)) this.npcRetaliationTarget = previous;
        }
        if (!this.level().isClientSide && this.state == STATE_IDLE
                && !source.is(DamageTypes.GENERIC_KILL)
                && (!(source.getEntity() instanceof LivingEntity attacker) || !this.isNpcTargetAllowed(attacker))) {
            return false;
        }
        if (!this.level().isClientSide && this.abandonedTicks > 0
                && !source.is(DamageTypes.GENERIC_KILL)) return false;
        if (this.disciplinesAffectChallenger() && this.hasDiscipline(3)
                && source.is(DamageTypeTags.IS_PROJECTILE)) amount *= 0.7F;
        if (this.damageAttempt != null) return super.hurt(source, amount);
        DamageAttempt attempt = new DamageAttempt(source);
        this.damageAttempt = attempt;
        boolean damaged;
        try {
            damaged = super.hurt(source, amount);
        } finally {
            this.damageAttempt = null;
        }
        if (damaged && attempt.effective && (this.state == STATE_FIGHTING || this.isNpcCombat()) && this.isAlive()) {
            this.observeEffectiveHit(source);
            this.tryComboEscape(source);
            if (!this.isRangedStance() || !this.isCharging()) {
                this.cancelCharge();
                this.rangedCooldown = Math.max(this.rangedCooldown, 20);
            }
            this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        }
        return damaged;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffectiveHit(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Anahita boss) || boss.level().isClientSide) return;
        if (event.getNewDamage() > 0.0F) boss.latchEmpowered();
        DamageAttempt attempt = boss.damageAttempt;
        if (attempt == null || attempt.source != event.getSource()) return;
        attempt.effective = event.getNewDamage() > 0.0F;
        if (attempt.effective && (event.getSource().getEntity() instanceof Herobrine attacker
                && boss.isFightingNpcHerobrine(attacker)
                || event.getSource().getEntity() instanceof ZombieGirl girl
                        && boss.isChallengerCompanion(girl))) {
            boss.recoveryDelayTicks = Math.max(boss.recoveryDelayTicks, NPC_HEROBRINE_RECOVERY_DELAY);
        }
        if (attempt.effective && boss.state == STATE_FIGHTING && boss.isAlive()) {
            int level = boss.dawnRecoveryLevel(event.getSource());
            if (level > 0) {
                int delay = Math.min(200, level * 2);
                boss.recoveryDelayTicks = Math.max(boss.recoveryDelayTicks, delay);
            }
            if (event.getSource().is(DamageTypes.PLAYER_ATTACK)
                    && event.getSource().getEntity() instanceof ServerPlayer player
                    && player.getUUID().equals(boss.challengerId)) {
                if (boss.sonnet.has(10)) applySonnetAbsorption(player);
                if (boss.sonnet.has(13)) {
                    // XIII 已竟的心愿：近战伤害的 8% 转化为治疗，每秒最多 4 点。
                    float heal = boss.sonnet.spendLifesteal(event.getNewDamage() * 0.08F);
                    if (heal > 0.0F) player.heal(heal);
                }
            }
        }
        boss.absorptionBudget = Math.max(0.0F, boss.absorptionBudget - attempt.disciplineAbsorption);
        attempt.disciplineAbsorption = 0.0F;
    }

    /** X 温柔的回礼：近战命中叠一层吸收，最多 12 点，10 秒后消失。 */
    private static void applySonnetAbsorption(ServerPlayer player) {
        var current = player.getEffect(MobEffects.ABSORPTION);
        int amplifier = current == null ? 0 : Math.min(2, current.getAmplifier() + 1);
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, amplifier, false, false, true));
    }

    /** 第十四行「人类的赞歌」：星火伤害跳过减伤与单次伤害上限。 */
    public boolean hurtBySonnetSpark(DamageSource source, float amount) {
        this.sonnetSparkHit = true;
        try {
            return this.hurt(source, amount);
        } finally {
            this.sonnetSparkHit = false;
        }
    }

    /** 第十四行首次触发：按星火伤害直接扣减生命上限，仅一次。 */
    public void reduceMaxHealthForSonnet(DamageSource source, float amount) {
        // 此入口直接改属性、不经过 hurt，必须独立检查挑战伤害权限。
        if (!this.canReceiveChallengeDamage(source)) return;
        AttributeInstance maxHealth = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null || amount <= 0.0F) return;
        maxHealth.removeModifier(SONNET_MAX_HEALTH_ID);
        maxHealth.addTransientModifier(new AttributeModifier(SONNET_MAX_HEALTH_ID, -amount,
                AttributeModifier.Operation.ADD_VALUE));
        if (this.getHealth() > this.getMaxHealth()) this.setHealth(this.getMaxHealth());
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
    }

    /** 清理生命上限修正，避免影响下一次挑战。 */
    public void clearSonnetMaxHealth() {
        AttributeInstance maxHealth = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) maxHealth.removeModifier(SONNET_MAX_HEALTH_ID);
    }

    private int dawnRecoveryLevel(DamageSource source) {
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        ItemStack weapon = source.getWeaponItem();
        if (weapon == null || DawnEnchantment.levelOf(weapon) <= 0) return 0;
        if (attacker instanceof Player player) {
            if (!this.isEligibleChallenger(player)) return 0;
            if (direct == player && source.is(DamageTypes.PLAYER_ATTACK)) return DawnEnchantment.levelOf(weapon);
            if (direct instanceof DawnArrowEntity arrow && arrow.getOwner() == player
                    && source.is(DamageTypes.ARROW)) return DawnEnchantment.levelOf(weapon);
            return 0;
        }
        boolean melee = attacker == direct && (source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
        boolean projectileHit = direct instanceof DawnArrowEntity arrow && arrow.getOwner() == attacker
                && source.is(DamageTypes.ARROW);
        if (!melee && !projectileHit) return 0;
        UUID ownerId = null;
        if (attacker instanceof TamableAnimal tamable && tamable.isTame()) {
            ownerId = tamable.getOwnerUUID();
        } else if (attacker instanceof OwnableEntity ownable) {
            ownerId = ownable.getOwnerUUID();
        } else if (attacker instanceof ZombieGirl girl) {
            ownerId = girl.getOwnerUUID();
        } else if (attacker instanceof DrownedGirl girl) {
            ownerId = girl.getOwnerUUID();
        }
        if (ownerId == null || !ownerId.equals(this.challengerId)) return 0;
        return DawnEnchantment.levelOf(weapon);
    }

    @Nullable
    private Player findPlayerAttacker(@Nullable Entity attacker) {
        if (attacker instanceof Player player) return player;
        // 少女不实现 OwnableEntity；溺尸娘继承少女，同样按主人归属结算。
        if (attacker instanceof ZombieGirl girl) return girl.getOwnerPlayer();
        if (attacker instanceof OwnableEntity ownable && ownable.getOwner() instanceof Player player) return player;
        if (attacker instanceof PrimedTnt tnt && tnt.getOwner() instanceof Player player) return player;
        if (attacker instanceof Projectile projectile && projectile.getOwner() != attacker
                && projectile.getOwner() instanceof LivingEntity owner) return this.findPlayerAttacker(owner);
        return null;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if ((this.state == STATE_PREPARING || this.state == STATE_FIGHTING) && this.isAlive()) this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.updateBossName();
    }

    @Override
    public void die(DamageSource source) {
        if (this.dead) return;
        if (!this.level().isClientSide && this.state == STATE_IDLE && !source.is(DamageTypes.GENERIC_KILL)) {
            this.clearNpcCombat();
            this.npcRetaliationTarget = null;
            this.npcTruceTicks = NPC_TRUCE_TICKS;
            this.setLastHurtByMob(null);
            this.setLastHurtByPlayer(null);
            this.setHealth(1.0F);
            return;
        }
        this.clearSkills();
        if (source.is(DamageTypes.GENERIC_KILL)
                || !(this.level() instanceof ServerLevel level) || this.state != STATE_FIGHTING) {
            if (!this.level().isClientSide) this.clearPassive();
            super.die(source);
            return;
        }
        Player attacker = this.findPlayerAttacker(source.getEntity());
        boolean won = this.abandonedTicks == 0 && attacker instanceof ServerPlayer challenger
                && this.isEligibleChallenger(challenger)
                && ChallengeData.get(level).recordVictory(challenger.getUUID());
        this.resetChallenge();
        if (won) {
            attacker.sendSystemMessage(Component.translatable("dialogue.endbound_ember.anahita.victory"));
        }
    }

    @Override
    public void onRemovedFromLevel() {
        // 区块卸载直接调用 setRemoved，不经过 remove。
        if (this.level() instanceof ServerLevel level) {
            ServerPlayer challenger = this.getChallenger();
            this.sonnet.reset(challenger);
            this.clearSonnetMaxHealth();
            AnahitaSonnet.unbind(this);
            com.emberstar.endbounember.enchantment.FreeWillEnchantments.clearSonnetMark(this);
            this.clearQuartzCrosses();
            this.clearPassive();
            this.clearSkills();
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                this.clearPlayerControls(player);
            }
            this.stopCombat();
            this.setTarget(null);
            this.bossEvent.removeAllPlayers();
        }
        super.onRemovedFromLevel();
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /** 主世界内按玩家记录成功胜次；只有待领取奖励时禁止再次挑战。 */
    private static final class ChallengeData extends SavedData {
        private record Progress(int victories, boolean pending) {}

        private static final SavedData.Factory<ChallengeData> FACTORY =
                new SavedData.Factory<>(ChallengeData::new, ChallengeData::load, null);
        private final Map<UUID, Progress> players = new HashMap<>();
        private final Set<UUID> claiming = new HashSet<>();

        private static ChallengeData get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,
                    "endbound_ember_anahita_challenge");
        }

        private boolean hasPendingReward(UUID playerId) {
            Progress progress = this.players.get(playerId);
            return progress != null && progress.pending();
        }

        private boolean recordVictory(UUID playerId) {
            if (this.hasPendingReward(playerId) || this.claiming.contains(playerId)) return false;
            Progress progress = this.players.get(playerId);
            int victories = progress == null ? 1
                    : (int) Math.min((long) progress.victories() + 1L, Integer.MAX_VALUE);
            this.players.put(playerId, new Progress(victories, true));
            this.setDirty();
            return true;
        }

        /** 旧实体可能重复加载，不能按一次新胜利累加，也不能覆盖已有领奖进度。 */
        private void importLegacyVictory(UUID playerId) {
            if (this.players.putIfAbsent(playerId, new Progress(1, true)) == null) this.setDirty();
        }

        private void markClaimed(UUID playerId) {
            Progress progress = this.players.get(playerId);
            if (progress == null || !progress.pending()) return;
            this.players.put(playerId, new Progress(progress.victories(), false));
            this.setDirty();
        }

        private static ChallengeData load(CompoundTag tag, HolderLookup.Provider provider) {
            ChallengeData data = new ChallengeData();
            ListTag list = tag.getList("Players", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                if (entry.hasUUID("Id")) {
                    boolean legacy = !entry.contains("Victories", Tag.TAG_INT);
                    int victories = legacy ? 1 : Math.max(1, entry.getInt("Victories"));
                    boolean pending = legacy ? !entry.getBoolean("Claimed") : entry.getBoolean("Pending");
                    data.players.put(entry.getUUID("Id"), new Progress(victories, pending));
                    if (legacy) data.setDirty();
                }
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            this.players.forEach((id, progress) -> {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("Id", id);
                entry.putInt("Victories", progress.victories());
                entry.putBoolean("Pending", progress.pending());
                list.add(entry);
            });
            tag.put("Players", list);
            return tag;
        }
    }

    /** 统一控制追击与两种攻击，确保同一时刻只执行一种战斗行为。 */
    private final class AnahitaAttackGoal extends Goal {
        private int repathTicks;

        private AnahitaAttackGoal() {
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return Anahita.this.hasCombatTarget();
        }

        @Override
        public boolean canContinueToUse() {
            return this.canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            this.repathTicks = 0;
            Anahita.this.setAggressive(true);
        }

        @Override
        public void stop() {
            Anahita.this.stopCombat();
        }

        @Override
        public void tick() {
            Anahita boss = Anahita.this;
            LivingEntity target = boss.getTarget();
            if (target == null || !boss.hasCombatTarget()) return;
            if (boss.paralysisTicks > 0) {
                boss.getNavigation().stop();
                boss.setDeltaMovement(0.0D, Math.min(0.0D, boss.getDeltaMovement().y), 0.0D);
                return;
            }
            if (boss.escapeTicks > 0 && boss.escapeDestination != null) {
                boss.getNavigation().stop();
                boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
                Vec3 offset = boss.escapeDestination.subtract(boss.position()).multiply(1.0D, 0.0D, 1.0D);
                if (--boss.escapeTicks == 0 || offset.lengthSqr() < 0.16D || boss.horizontalCollision) {
                    boss.escapeTicks = 0;
                    boss.escapeDestination = null;
                    boss.setDeltaMovement(0.0D, boss.getDeltaMovement().y, 0.0D);
                } else {
                    Vec3 step = offset.normalize().scale(Math.min(0.48D, offset.length()));
                    boss.setDeltaMovement(step.x, boss.getDeltaMovement().y, step.z);
                    boss.hasImpulse = true;
                }
                return;
            }
            if (boss.skill != 0 || boss.shockwaveOrigin != null) {
                boss.getNavigation().stop();
                boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
                return;
            }
            if (boss.meleeCooldown > 0) boss.meleeCooldown--;
            if (boss.rangedCooldown > 0) boss.rangedCooldown--;
            if (boss.swordQiCooldown > 0) boss.swordQiCooldown--;
            if (boss.isCharging() && boss.level() instanceof ServerLevel level) {
                boss.getNavigation().stop();
                if (!boss.validBowTarget(target)) boss.cancelBowCharge();
                else boss.tickBowCharge(level);
                return;
            }
            if (boss.swordQiDirection != null && boss.level() instanceof ServerLevel level) {
                boss.getNavigation().stop();
                boss.tickSwordQiCharge(level, target);
                return;
            }
            boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
            double distanceSqr = boss.distanceToSqr(target);
            boolean visible = boss.getSensing().hasLineOfSight(target);
            boolean ranged = boss.isRangedStance()
                    ? distanceSqr > MELEE_ENTER_RANGE * MELEE_ENTER_RANGE
                    : distanceSqr > RANGED_ENTER_RANGE * RANGED_ENTER_RANGE;
            boss.entityData.set(DATA_RANGED_STANCE, ranged);

            if (!ranged || !visible || distanceSqr > RANGED_RANGE * RANGED_RANGE) {
                boss.cancelCharge();
                // 每十个 tick 才重算路径，遮挡或射程不足时继续追击。
                if (--this.repathTicks <= 0) {
                    boss.getNavigation().moveTo(target, 1.1D);
                    this.repathTicks = 10;
                }
                if (!ranged && visible && boss.meleeCooldown == 0
                        && boss.isWithinMeleeAttackRange(target)) {
                    boss.meleeCooldown = boss.isEmpowered() ? 18 : MELEE_COOLDOWN;
                    boss.swing(InteractionHand.MAIN_HAND);
                    boss.doHurtTarget(target);
                    if (boss.isEmpowered() && boss.isCombatTarget(target) && boss.level() instanceof ServerLevel level) {
                        Vec3 origin = boss.getEyePosition();
                        boss.trackAttack(AnahitaSwordQiEntity.launchMelee(level, boss, target.getUUID(), origin,
                                target.getBoundingBox().getCenter().subtract(origin).normalize()));
                    }
                }
                return;
            }
            boss.getNavigation().stop();
            this.repathTicks = 0;
            boss.tickRangedAttack(target);
        }
    }

    @SubscribeEvent
    public static void onAttributeCreation(EntityAttributeCreationEvent event) {
        raiseMaxHealthCap();
        event.put(ModEntities.ANAHITA.get(), createMobAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.FOLLOW_RANGE, FOLLOW_RANGE)
                .add(Attributes.ATTACK_DAMAGE, 24.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 0.6D)
                .add(Attributes.ARMOR, ARMOR)
                .add(Attributes.ARMOR_TOUGHNESS, 4.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6D)
                .build());
    }

    private static void raiseMaxHealthCap() {
        RangedAttributeAccessor accessor = (RangedAttributeAccessor) (Object) Attributes.MAX_HEALTH.value();
        if (accessor.endboundEmber$getMaxValue() < MAX_HEALTH) {
            accessor.endboundEmber$setMaxValue(MAX_HEALTH);
        }
    }

    private void upgradeSavedAttributes() {
        var maxHealth = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null || maxHealth.getBaseValue() >= MAX_HEALTH) return;
        double previousMax = this.getMaxHealth();
        float previousHealth = this.getHealth();
        maxHealth.setBaseValue(MAX_HEALTH);
        if (previousMax > 0.0D) {
            this.setHealth((float) (previousHealth * this.getMaxHealth() / previousMax));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        // 最后一层服务端保护也覆盖外部调用 doHurtTarget 以及弹体附加伤害。
        if (event.getSource().getEntity() instanceof Anahita attacker && attacker.state == STATE_IDLE
                && !attacker.canAttack(event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        // 只在双方锁定的 NPC 对决中放大一次来袭伤害；仍由原有护甲、减伤、戒律与柱子结算。
        if (!event.getEntity().level().isClientSide() && (
                event.getEntity() instanceof Herobrine him
                        && event.getSource().getEntity() instanceof Anahita anahita
                        && anahita.isFightingNpcHerobrine(him)
                || event.getEntity() instanceof Anahita defender
                        && event.getSource().getEntity() instanceof Herobrine attackerHim
                        && defender.isFightingNpcHerobrine(attackerHim))) {
            event.setAmount(event.getAmount() * NPC_HEROBRINE_DAMAGE_MULTIPLIER);
        }
        if (event.getEntity() instanceof Anahita defender && !defender.level().isClientSide
                && event.getSource().getEntity() instanceof ZombieGirl girl
                && defender.isChallengerCompanion(girl)) {
            event.setAmount(event.getAmount() * 10.0F);
        }
        if (!(event.getEntity() instanceof Anahita boss) || boss.level().isClientSide
                || !boss.hasDiscipline(5)) return;
        if (boss.isNpcCombat()) {
            if (event.getSource().getEntity() == boss.npcTarget) event.setCanceled(true);
            return;
        }
        if (!boss.disciplinesAffectChallenger()) return;
        Player player = boss.findPlayerAttacker(event.getSource().getEntity());
        if (player == null || !player.getUUID().equals(boss.challengerId)) return;
        // V 不屈的答辩：仍被戒律 V 免疫时，每 6 秒允许打出 15% 伤害。
        if (boss.sonnet.tryRetort()) {
            event.setAmount(event.getAmount() * 0.15F);
        } else {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Anahita boss) || boss.level().isClientSide) return;
        if ((boss.abandonedTicks > 0 || boss.npcTruceTicks > 0) && !event.getSource().is(DamageTypes.GENERIC_KILL)) {
            event.getContainer().setNewDamage(0.0F);
            return;
        }
        if (event.getSource().is(DamageTypes.GENERIC_KILL)) return;
        // 第十四行「人类的赞歌」的星火伤害单独结算，无视减伤与单次上限。
        if (boss.sonnetSparkHit) return;
        boolean disciplinesApply = boss.disciplinesAffectChallenger();
        float damage = event.getNewDamage();
        boolean sonnetAttacker = event.getSource().getEntity() instanceof Player player
                && player.getUUID().equals(boss.challengerId);
        if (sonnetAttacker && boss.sonnet.has(8) && boss.sonnet.acceptType(event.getSource().typeHolder())) {
            // VIII 变奏的叠句：6 秒内切换伤害类型后，本次伤害 +10%。
            damage *= 1.10F;
        }
        if (disciplinesApply && boss.hasDiscipline(8) && boss.adaptedAttackType != null
                && Objects.equals(event.getSource().typeHolder(), boss.adaptedAttackType)) damage *= 0.75F;
        if (disciplinesApply && boss.hasDiscipline(11) && damage > 50.0F) {
            damage = 50.0F + (damage - 50.0F) * 0.5F;
        }
        float reduction = DAMAGE_REDUCTION;
        if (sonnetAttacker && boss.sonnet.has(11)) reduction -= 0.06F;
        damage *= 1.0F - reduction;
        DamageAttempt attempt = boss.damageAttempt;
        if (disciplinesApply && boss.hasDiscipline(13) && attempt != null && attempt.source == event.getSource()) {
            attempt.disciplineAbsorption = Math.min(Math.max(0.0F, damage) * 0.25F, boss.absorptionBudget);
            damage -= attempt.disciplineAbsorption;
        }
        if (!(event.getSource().getEntity() instanceof Player player)
                || (!DawnAmuletItem.isEquipped(player)
                        && !AnahitaFirstlightLiddellItem.isEquipped(player))) {
            damage = Math.min(damage, DAMAGE_CAP);
        }
        event.setNewDamage(damage);
    }
}
