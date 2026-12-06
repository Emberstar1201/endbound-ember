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
import com.emberstar.endbounember.world.OffhandDamageSource;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;
import com.emberstar.endbounember.mixin.RangedAttributeAccessor;

import net.minecraft.ChatFormatting;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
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
    private static final float DAMAGE_REDUCTION = 0.60F;
    private static final float DAMAGE_CAP = 150.0F;
    private static final double FOLLOW_RANGE = 40.0D;
    private static final double RANGED_RANGE = 24.0D;
    /** 距离切换留出滞回，避免边界处反复切换武器。 */
    private static final double RANGED_ENTER_RANGE = 6.0D;
    private static final double MELEE_ENTER_RANGE = 4.0D;
    private static final int MELEE_COOLDOWN = 24;
    private static final int RANGED_COOLDOWN = 50;
    private static final int CHARGE_TICKS = 30;
    private static final double ARROW_DAMAGE = 10.0D;
    private static final int MARK_WARNING_TICKS = 30;
    private static final double MARK_RADIUS = 2.0D;
    private static final double MARK_VERTICAL_TOLERANCE = 2.0D;
    private static final int SWORD_QI_CHARGE_TICKS = 15;
    private static final int SWORD_QI_COOLDOWN = 140;

    private static final int RECOVERY_INTERVAL = 20;
    private static final float RECOVERY_AMOUNT = 100.0F;
    private static final String RECOVERY_TAG = "AnahitaRecoveryTicks";
    private static final String EMPOWERED_TAG = "AnahitaEmpowered";
    private static final int SHOCKWAVE_WARNING_TICKS = 30;
    private static final int SHOCKWAVE_EXPANSION_TICKS = 10;
    private static final int SHOCKWAVE_COOLDOWN = 160;
    private static final double SHOCKWAVE_TRIGGER_RANGE = 6.0D;
    private static final double SHOCKWAVE_RADIUS = 10.0D;
    private static final double SHOCKWAVE_HORIZONTAL_IMPULSE = 1.4D;
    private static final double SHOCKWAVE_VERTICAL_IMPULSE = 0.45D;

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
    private static final String PASSIVE_KEY = "entity.endbound_ember.anahita.passive.";

    private static final EntityDataAccessor<Boolean> DATA_RANGED_STANCE = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_CHARGING = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SWORD_QI_CHARGING = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_IN_BATTLE = SynchedEntityData
            .defineId(Anahita.class, EntityDataSerializers.BOOLEAN);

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
    private ServerPlayer controlledPlayer;

    private final List<Entity> launchedAttacks = new ArrayList<>();
    private final List<Entity> disciplineArrows = new ArrayList<>();
    private final Set<UUID> shockwaveHits = new HashSet<>();
    @Nullable
    private Vec3 shockwaveOrigin;
    private int shockwaveTicks;
    private int shockwaveCooldown;
    @Nullable
    private DamageSource playerShockwaveSource;
    private int recoveryTicks;
    private int recoveryDelayTicks;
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
        builder.define(DATA_IN_BATTLE, false);
        builder.define(DATA_EMPOWERED, false);
        builder.define(DATA_ACTIVE_DISCIPLINES, 0);
        builder.define(DATA_ATTACK_LOCK, false);
        builder.define(DATA_CROSS_IMMUNITY, false);
        builder.define(DATA_CHALLENGER, Optional.empty());
    }

    public boolean isInBattle() {
        return this.entityData.get(DATA_IN_BATTLE);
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
        if (this.challengerId != null) tag.putUUID(CHALLENGER_TAG, this.challengerId);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.upgradeSavedAttributes();
        this.entityData.set(DATA_EMPOWERED, tag.getBoolean(EMPOWERED_TAG));
        this.latchEmpowered();
        this.recoveryTicks = Math.max(0, Math.min(tag.getInt(RECOVERY_TAG), RECOVERY_INTERVAL - 1));
        int savedState = tag.getInt(STATE_TAG);
        if (savedState == LEGACY_STATE_REWARD && tag.hasUUID(CHALLENGER_TAG)
                && this.level() instanceof ServerLevel level) {
            ChallengeData.get(level).recordVictory(tag.getUUID(CHALLENGER_TAG));
        }
        // 旧已领奖状态没有玩家 UUID，不能恢复个人进度。
        if ((savedState == STATE_FIGHTING || savedState == STATE_PREPARING
                || savedState == LEGACY_STATE_REWARD || savedState == LEGACY_STATE_REWARDED)
                && this.getHealth() > 0.0F) {
            this.resetChallenge();
        } else {
            this.clearPassive();
            this.challengerId = null;
            this.entityData.set(DATA_CHALLENGER, Optional.empty());
            this.setState(STATE_IDLE);
            this.setTarget(null);
            this.stopCombat();
        }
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
        ChallengeData.Status status = data.players.get(playerId);
        if (status == ChallengeData.Status.PENDING) {
            this.claimReward(level, serverPlayer, data);
            return InteractionResult.CONSUME;
        }
        if (status == ChallengeData.Status.CLAIMED) {
            serverPlayer.sendSystemMessage(Component.translatable("dialogue.endbound_ember.anahita.thanks"));
            return InteractionResult.CONSUME;
        }
        if (this.state == STATE_PREPARING && playerId.equals(this.challengerId)) {
            serverPlayer.sendSystemMessage(getPreparingDialogue());
            return InteractionResult.CONSUME;
        }
        if (serverPlayer.isCreative() || serverPlayer.isSpectator()) return InteractionResult.PASS;
        if (this.state == STATE_IDLE) {
            if (data.players.containsKey(playerId)) return InteractionResult.CONSUME;
            this.setHealth(this.getMaxHealth());
            this.challengerId = playerId;
            this.entityData.set(DATA_CHALLENGER, Optional.of(this.challengerId));
            this.preparingTicks = PREPARATION_TICKS;
            this.swordQiCooldown = 0;
            this.clearPassive();
            this.abandonedTicks = 0;
            this.setState(STATE_PREPARING);
            this.bossEvent.addPlayer(serverPlayer);
            serverPlayer.sendSystemMessage(getPreparingDialogue());
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    private void claimReward(ServerLevel level, ServerPlayer player, ChallengeData data) {
        UUID playerId = player.getUUID();
        // 物品生成与经验发放会触发事件，防止回调在本次领奖完成前重入。
        if (!data.claiming.add(playerId)) return;
        try {
            ItemStack sword = new ItemStack(EndboundEmber.SWORD_OF_THE_FREE_WILL.get());
            boolean addedToInventory = player.getInventory().add(sword);
            if (!addedToInventory) {
                ItemEntity item = new ItemEntity(level, player.getX(), player.getY() + 0.5D,
                        player.getZ(), sword);
                item.setTarget(playerId);
                item.setPickUpDelay(10);
                item.setInvulnerable(true);
                item.setGlowingTag(true);
                item.setRemainingFireTicks(0);
                if (!level.addFreshEntity(item)) return;
            } else {
                com.emberstar.endbounember.item.SwordOfTheFreeWillItem.Events.awardFreeWillAdvancement(player);
            }
            player.giveExperiencePoints(300000);
            data.markClaimed(playerId);
            player.sendSystemMessage(Component.translatable("dialogue.endbound_ember.anahita.reward"));
        } finally {
            data.claiming.remove(playerId);
        }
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

    private boolean isEligibleChallenger(Player player) {
        return !this.isRemoved() && player.isAlive() && !player.isRemoved()
                && player.level() == this.level() && !player.isCreative() && !player.isSpectator()
                && this.entityData.get(DATA_CHALLENGER).filter(player.getUUID()::equals).isPresent()
                && this.distanceToSqr(player) <= FOLLOW_RANGE * FOLLOW_RANGE;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return this.isActiveChallenger(target) && super.canAttack(target);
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
        if (mask == ALL_DISCIPLINES_MASK) {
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

    private void resetChallenge() {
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
    }


    @Override
    public void tick() {
        if (!this.level().isClientSide && this.isAlive()) {
            this.latchEmpowered();
            // 不走 heal()，以免受治疗附魔或治疗事件影响；延后期间暂停回血周期进度。
            if (this.recoveryDelayTicks > 0) {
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
        }
        super.tick();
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
        ServerPlayer challenger = this.getChallenger();
        return challenger != null && this.isActiveChallenger(challenger) && !isDisciplineImmune(challenger);
    }

    private void tickChallenge() {
        ServerPlayer challenger = this.getChallenger();
        if (challenger != null && (!challenger.isAlive()
                || ChallengeData.get(challenger.serverLevel()).players.containsKey(challenger.getUUID()))) {
            this.resetChallenge();
            return;
        }
        if (challenger == null || !this.isEligibleChallenger(challenger)) {
            if (++this.abandonedTicks == 1) {
                this.suspendPassive();
                this.entityData.set(DATA_IN_BATTLE, false);
                this.clearQuartzCrosses();
                this.clearShockwave();
                this.discardLaunchedAttacks();
                this.setTarget(null);
                this.stopCombat();
            }
            if (this.abandonedTicks >= ABANDONED_TICKS) this.resetChallenge();
            return;
        }
        boolean resumed = this.abandonedTicks > 0;
        this.abandonedTicks = 0;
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
        } else {
            if (resumed) this.showPassive(challenger);
            this.tickPassive(challenger);
        }
        if (this.getTarget() != challenger && this.canAttack(challenger)) this.setTarget(challenger);
        this.tickShockwave(challenger);
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
    }

    private void tickShockwave(ServerPlayer challenger) {
        if (!this.isActiveChallenger(challenger)) {
            this.clearShockwave();
            return;
        }
        if (this.shockwaveCooldown > 0) this.shockwaveCooldown--;
        ServerLevel level = challenger.serverLevel();
        if (this.shockwaveOrigin == null) {
            if (this.shockwaveCooldown > 0 || this.distanceToSqr(challenger) > SHOCKWAVE_TRIGGER_RANGE * SHOCKWAVE_TRIGGER_RANGE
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
                        && (entity == challenger || isChallengerPet(entity, challenger.getUUID())))) {
            if (target.getBoundingBox().distanceToSqr(origin) > radius * radius
                    || !this.shockwaveHits.add(target.getUUID())) continue;
            Vec3 away = target.position().subtract(origin).multiply(1.0D, 0.0D, 1.0D).normalize();
            if (away.lengthSqr() == 0.0D) away = new Vec3(1.0D, 0.0D, 0.0D);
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
        this.suspendPassive();
        this.clearShockwave();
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

    private void clearPlayerControls(ServerPlayer player) {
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

    private void updatePlayerControls(ServerPlayer player) {
        if (!this.isActiveChallenger(player) || isDisciplineImmune(player)) {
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
            applyControl(player.getAttribute(Attributes.ATTACK_SPEED), this.controlModifierId(2),
                    -0.35D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
        if (this.hasDiscipline(7)) {
            applyControl(player.getAttribute(Attributes.MOVEMENT_SPEED), this.controlModifierId(7),
                    -0.25D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyControl(player.getAttribute(Attributes.JUMP_STRENGTH), this.controlModifierId(7),
                    -1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
    }

    private static void applyControl(AttributeInstance attribute,
            ResourceLocation id, double amount, AttributeModifier.Operation operation) {
        if (attribute != null && !attribute.hasModifier(id)) {
            attribute.addTransientModifier(new AttributeModifier(id, amount, operation));
        }
    }

    private void selectDisciplineMask() {
        if (this.random.nextFloat() < 0.25F) {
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

    private void advancePassive(ServerPlayer player) {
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

    private void showPassive(ServerPlayer player) {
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

    private void tickPassive(ServerPlayer player) {
        if (!this.isActiveChallenger(player) || this.disciplineMask == 0) return;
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
            this.advancePassive(player);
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

    private void tickDisciplineBow(ServerPlayer player) {
        int remaining = this.disciplineDuration - this.disciplineElapsed;
        if (this.isCharging()) return;
        double distanceSqr = this.distanceToSqr(player);
        if (!this.disciplinesAffectChallenger()
                || remaining <= CHARGE_TICKS + 2 * ARROW_RELEASE_INTERVAL + LOCK_WARNING_TICKS
                || this.disciplineElapsed < this.nextBowTick || this.rangedCooldown > 0
                || this.swordQiDirection != null
                || distanceSqr <= 100.0D || distanceSqr > RANGED_RANGE * RANGED_RANGE
                || !this.getSensing().hasLineOfSight(player) || !this.isRangedStance()) return;
        this.startBowCharge(player.serverLevel(), player);
        this.disciplineBowCharge = true;
        this.chargeTicks = -1;
        this.nextBowTick = this.disciplineElapsed + 60 + this.random.nextInt(21);
    }

    private void placePassiveMark(ServerPlayer player) {
        Vec3 feet = player.position().add(0.0D, 0.05D, 0.0D);
        var ground = player.serverLevel().clip(new ClipContext(feet,
                new Vec3(feet.x, player.level().getMinBuildHeight(), feet.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (ground.getType() != HitResult.Type.BLOCK) {
            this.nextMarkTick = this.disciplineElapsed + 10;
            return;
        }
        this.passiveMark = ground.getLocation();
        this.markTicks = 0;
        this.marksStarted++;
        showMarkWarning(player.serverLevel(), this.passiveMark);
    }

    private void warnAttackLock(ServerPlayer player) {
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2.0D * i / 16.0D;
            player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                    player.getX() + Math.cos(angle) * 0.8D, player.getY() + 0.1D,
                    player.getZ() + Math.sin(angle) * 0.8D, 1, 0, 0, 0, 0);
        }
    }

    private void tickPassiveMark(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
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
            player.hurt(this.damageSources().mobAttack(this), 12.0F);
        }
    }

    private void tickItemUse(ServerPlayer player) {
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
            player.stopUsingItem();
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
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

    private void trackLateralMovement(ServerPlayer player) {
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
            player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                    this.sidestepPosition.x + Math.cos(angle) * 1.0D, this.sidestepPosition.y + 0.1D,
                    this.sidestepPosition.z + Math.sin(angle) * 1.0D, 1, 0, 0, 0, 0);
        }
    }

    private void tickSidestep(ServerPlayer player) {
        if (this.sidestepTicks <= 0 || this.sidestepPosition == null) return;
        if (--this.sidestepTicks > 0) {
            if (this.sidestepTicks % 2 == 0) showMarkWarning(player.serverLevel(), this.sidestepPosition);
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
        return this.isActiveChallenger(target)
                && (empoweredMelee ? this.isEmpowered() : this.launchedSwordQiAllowed());
    }

    private void tickSwordQiCharge(ServerLevel level, LivingEntity target) {
        Vec3 direction = this.swordQiDirection;
        if (direction == null || !this.swordQiAllowed()
                || !target.getUUID().equals(this.swordQiChallenger)
                || !this.isActiveChallenger(target)) {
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
        if (this.rangedCooldown > 0) return;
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
        boolean challengerHit = attacker != null && attacker.getUUID().equals(this.challengerId);
        if (this.hasDiscipline(2) && challengerHit && source.is(DamageTypes.PLAYER_ATTACK) && !projectile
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
        if (this.hasDiscipline(10) && challengerHit && source.is(DamageTypes.PLAYER_ATTACK) && !projectile
                && this.counterCooldown == 0 && this.counterTicks == 0) {
            this.counterTicks = SPECIAL_WARNING_TICKS;
            this.counterCooldown = COUNTER_COOLDOWN_TICKS;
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

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && this.state != STATE_FIGHTING
                && !source.is(DamageTypes.GENERIC_KILL)) return false;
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
        if (damaged && attempt.effective && this.state == STATE_FIGHTING && this.isAlive()) {
            this.observeEffectiveHit(source);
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
        if (attempt.effective && boss.state == STATE_FIGHTING && boss.isAlive()) {
            int level = boss.dawnRecoveryLevel(event.getSource());
            if (level > 0) {
                int delay = Math.min(200, level * 2);
                boss.recoveryDelayTicks = Math.max(boss.recoveryDelayTicks, delay);
            }
        }
        boss.absorptionBudget = Math.max(0.0F, boss.absorptionBudget - attempt.disciplineAbsorption);
        attempt.disciplineAbsorption = 0.0F;
    }

    private int dawnRecoveryLevel(DamageSource source) {
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        ItemStack weapon = source instanceof OffhandDamageSource offhand
                ? offhand.weapon() : source.getWeaponItem();
        if (weapon == null || DawnEnchantment.levelOf(weapon) <= 0) return 0;
        if (attacker instanceof Player player) {
            if (!this.isEligibleChallenger(player)) return 0;
            if (direct == player && (source.is(DamageTypes.PLAYER_ATTACK)
                    || source instanceof OffhandDamageSource)) return DawnEnchantment.levelOf(weapon);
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
        if (attacker instanceof OwnableEntity ownable && ownable.getOwner() instanceof Player player) return player;
        if (attacker instanceof PrimedTnt tnt && tnt.getOwner() instanceof Player player) return player;
        if (attacker instanceof Projectile projectile && projectile.getOwner() instanceof Player player) return player;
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
            this.clearQuartzCrosses();
            this.clearPassive();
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

    /** 主世界内按玩家记录胜利；无条目即仍可挑战。 */
    private static final class ChallengeData extends SavedData {
        private enum Status { PENDING, CLAIMED }

        private static final SavedData.Factory<ChallengeData> FACTORY =
                new SavedData.Factory<>(ChallengeData::new, ChallengeData::load, null);
        private final Map<UUID, Status> players = new HashMap<>();
        private final Set<UUID> claiming = new HashSet<>();

        private static ChallengeData get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,
                    "endbound_ember_anahita_challenge");
        }

        private boolean recordVictory(UUID playerId) {
            if (this.players.putIfAbsent(playerId, Status.PENDING) != null) return false;
            this.setDirty();
            return true;
        }

        private void markClaimed(UUID playerId) {
            this.players.put(playerId, Status.CLAIMED);
            this.setDirty();
        }

        private static ChallengeData load(CompoundTag tag, HolderLookup.Provider provider) {
            ChallengeData data = new ChallengeData();
            ListTag list = tag.getList("Players", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                if (entry.hasUUID("Id")) {
                    data.players.put(entry.getUUID("Id"), entry.getBoolean("Claimed") ? Status.CLAIMED : Status.PENDING);
                }
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            this.players.forEach((id, status) -> {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("Id", id);
                entry.putBoolean("Claimed", status == Status.CLAIMED);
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
                    boss.meleeCooldown = MELEE_COOLDOWN;
                    boss.swing(InteractionHand.MAIN_HAND);
                    boss.doHurtTarget(target);
                    if (boss.isEmpowered() && boss.isActiveChallenger(target) && boss.level() instanceof ServerLevel level) {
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
                .add(Attributes.ATTACK_DAMAGE, 20.0D)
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
        if (!(event.getEntity() instanceof Anahita boss) || boss.level().isClientSide
                || !boss.hasDiscipline(5) || !boss.disciplinesAffectChallenger()) return;
        Player player = boss.findPlayerAttacker(event.getSource().getEntity());
        if (player != null && player.getUUID().equals(boss.challengerId)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Anahita boss) || boss.level().isClientSide) return;
        if (boss.abandonedTicks > 0 && !event.getSource().is(DamageTypes.GENERIC_KILL)) {
            event.getContainer().setNewDamage(0.0F);
            return;
        }
        if (event.getSource().is(DamageTypes.GENERIC_KILL)) return;
        boolean disciplinesApply = boss.disciplinesAffectChallenger();
        float damage = event.getNewDamage();
        if (disciplinesApply && boss.hasDiscipline(8) && boss.adaptedAttackType != null
                && Objects.equals(event.getSource().typeHolder(), boss.adaptedAttackType)) damage *= 0.65F;
        if (disciplinesApply && boss.hasDiscipline(11) && damage > 35.0F) {
            damage = 35.0F + (damage - 35.0F) * 0.5F;
        }
        damage *= 1.0F - DAMAGE_REDUCTION;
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
