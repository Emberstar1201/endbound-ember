package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.item.LifeStarItem;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;
import com.emberstar.endbounember.item.UnownedStardustItem;
import com.emberstar.endbounember.world.ModAdvancements;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;

import javax.annotation.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import com.emberstar.endbounember.compat.TaczCompat;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.Container;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.server.network.Filterable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 丧尸娘。装备栏直接绑定实体的实际 EquipmentSlot，因此原版护甲属性、附魔和同步机制均由原版实体处理。
 * 客户端不添加盔甲渲染层，所以装备只生效，不会覆盖 Alex 细手模型。
 */
public class ZombieGirl extends Zombie implements RangedAttackMob, CrossbowAttackMob {
    private static final EntityDataAccessor<Integer> SKIN_VARIANT =
            SynchedEntityData.defineId(ZombieGirl.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ORDERED_SIT =
            SynchedEntityData.defineId(ZombieGirl.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> OWNER_UUID =
            SynchedEntityData.defineId(ZombieGirl.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> AFFECTION =
            SynchedEntityData.defineId(ZombieGirl.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HAND_CRANK_JOB =
            SynchedEntityData.defineId(ZombieGirl.class, EntityDataSerializers.BOOLEAN);
    private static final String OWNER_TAG = "EndboundOwner";
    private static final String SKIN_VARIANT_TAG = "SkinVariant";
    private static final String COMPANION_INVENTORY_TAG = "CompanionInventory";
    private static final String ORDERED_SIT_TAG = "OrderedSit";
    private static final String AFFECTION_TAG = "Affection";
    private static final String AFFECTION_DAY_TAG = "AffectionDay";
    private static final String COMPANIONSHIP_DAY_TAG = "CompanionshipDay";
    private static final String DAILY_AFFECTION_TAG = "DailyAffection";
    private static final String CAMP_GUARD_X_TAG = "EndboundCampGuardX";
    private static final String CAMP_GUARD_Z_TAG = "EndboundCampGuardZ";
    private static final double CAMP_GUARD_RADIUS = 24.0D;
    /** 每日好感度上限：陪伴、助战、喂食共用同一份额度。 */
    private static final int DAILY_AFFECTION_LIMIT = 5;
    private static final double COMPANIONSHIP_DISTANCE_SQR = 16.0D * 16.0D;
    /**
     * 丧尸娘的日记分支，按皮肤编号取模选择。
     * 每个分支对应一段不同的「感染经过」，AI 人设会据此只描述该分支的经历。
     */
    private static final String[] DIARY_VARIANTS = {
            "zombie", "zombie_forest", "zombie_plague", "zombie_mine", "zombie_cave", "zombie_siege"};
    private UUID owner;
    private long affectionDay = -1L;
    private long companionshipDay = -1L;
    private int dailyAffection;
    @Nullable private BlockPos campGuardCenter;
    /** 仅保存 27 格少女物品栏（3×9）；前 6 格菜单槽位是实体实际装备槽的代理。 */
    private long companionInventoryRevision;
    protected final ItemStackHandler companionInventory = new ItemStackHandler(27) {
        @Override protected void onContentsChanged(int slot) { companionInventoryRevision++; }
        @Override protected void onLoad() { companionInventoryRevision++; }
    };
    protected final HandCrankWorkGoal handCrankWork = new HandCrankWorkGoal(this);
    private int tridentCooldown;
    private ItemStack drawnGun = ItemStack.EMPTY;
    private boolean handlingSleepingDamage;
    /** 生命值已在加入世界时随机化（25~50）的标记，避免重复随机。 */
    public static final String HEALTH_ROLLED_TAG = "EndboundHealthRolled";
    /** 玩家半血增援生成的临时少女到期时间（游戏刻）；驯服后失效。 */
    public static final String REINFORCEMENT_UNTIL_TAG = "EndboundReinforcementUntil";
    private static final String DIARY_BOOK_TAG = "EndboundDiaryBook";
    private static final String DIARY_VARIANT_TAG = "EndboundDiaryVariant";
    private static final String DIARY_BOOK_VERSION_TAG = "EndboundDiaryVersion";
    /** 日记书的排版版本。旧书只有一整页，版本号不同时会被替换为分页版本。 */
    private static final int DIARY_BOOK_VERSION = 2;
    private static final int DIARY_PAGE_COUNT = 4;
    /** 日记书只检查一次，避免每个 tick 扫描全部背包槽位；皮肤变化时重置。 */
    private boolean diaryBookChecked;
    /** 远程武器耗弹后已把背包里的剑换到主手的标记；捡到弹药后据此换回远程武器。 */
    private static final String SWORD_FALLBACK_TAG = "EndboundSwordFallback";
    private boolean swordFallbackActive;
    /** 弓/弩手的初始箭矢数量（箭、药水箭、光灵箭通用）。 */
    private static final int SPAWN_ARROW_COUNT = 256;
    /** 1.21.1 物品堆叠的 NBT 序列化上限为 99，超过会导致实体保存失败，写入背包时按此上限分摊到多格。 */
    private static final int MAX_SERIALIZED_STACK = 99;

    public ZombieGirl(EntityType<? extends Zombie> entityType, Level level) {
        super(entityType, level);
        this.moveControl = new net.minecraft.world.entity.ai.control.MoveControl(this) {
            @Override
            public void tick() {
                if (isFollowingClimbPath() || isOrderedToSit() || isSleeping()) {
                    this.operation = Operation.WAIT;
                    ZombieGirl.this.setSpeed(0.0F);
                    ZombieGirl.this.setZza(0.0F);
                    ZombieGirl.this.setXxa(0.0F);
                    ZombieGirl.this.setJumping(false);
                } else {
                    super.tick();
                }
            }
        };
        this.goalSelector.removeAllGoals(goal -> true);
        this.targetSelector.removeAllGoals(goal -> true);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(0, new LowHealthEscapeGoal(this));
        this.goalSelector.addGoal(1, new RangedThreatEscapeGoal(this));
        this.goalSelector.addGoal(2, new TamedFollowOwnerGoal(this, 1.15D));
        this.goalSelector.addGoal(2, new ArrowRecoveryGoal(this));
        this.goalSelector.addGoal(2, new AmmoPickupGoal(this));
        this.goalSelector.addGoal(3, new ConditionalMeleeAttackGoal(this));
        this.goalSelector.addGoal(3, new GunAttackGoal(this));
        this.goalSelector.addGoal(3, new StationaryBowAttackGoal(this));
        this.goalSelector.addGoal(3, new StationaryCrossbowAttackGoal(this));
        this.goalSelector.addGoal(3, new TridentAttackGoal(this));
        this.goalSelector.addGoal(4, this.handCrankWork);
        // 无敌时可移动目标，野生与驯服状态都会四处走动
        this.goalSelector.addGoal(6, new SafeRandomStrollGoal(this, 1.0D));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(7, new WildWanderGoal(this));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new ZombieGirlTargetingGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SKIN_VARIANT, 0);
        builder.define(ORDERED_SIT, false);
        builder.define(OWNER_UUID, "");
        builder.define(AFFECTION, 0);
        builder.define(HAND_CRANK_JOB, false);
    }

    public boolean hasHandCrankJob() {
        return this.entityData.get(HAND_CRANK_JOB);
    }

    void setHandCrankJob(boolean assigned) {
        this.entityData.set(HAND_CRANK_JOB, assigned);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.owner != null) tag.putUUID(OWNER_TAG, this.owner);
        tag.putInt(SKIN_VARIANT_TAG, this.getSkinVariant());
        tag.putBoolean(ORDERED_SIT_TAG, this.isOrderedToSit());
        tag.putInt(AFFECTION_TAG, this.getAffection());
        tag.putLong(AFFECTION_DAY_TAG, this.affectionDay);
        tag.putLong(COMPANIONSHIP_DAY_TAG, this.companionshipDay);
        tag.putInt(DAILY_AFFECTION_TAG, this.dailyAffection);
        if (this.campGuardCenter != null) {
            tag.putInt(CAMP_GUARD_X_TAG, this.campGuardCenter.getX());
            tag.putInt(CAMP_GUARD_Z_TAG, this.campGuardCenter.getZ());
        }
        tag.put(COMPANION_INVENTORY_TAG, this.companionInventory.serializeNBT(this.registryAccess()));
        tag.putBoolean(SWORD_FALLBACK_TAG, this.swordFallbackActive);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID(OWNER_TAG)) this.setOwnerUUID(tag.getUUID(OWNER_TAG));
        if (tag.contains(SKIN_VARIANT_TAG)) this.setSkinVariant(tag.getInt(SKIN_VARIANT_TAG));
        if (tag.contains(ORDERED_SIT_TAG)) this.setOrderedToSit(tag.getBoolean(ORDERED_SIT_TAG));
        if (tag.contains(AFFECTION_TAG)) this.setAffection(tag.getInt(AFFECTION_TAG));
        this.affectionDay = tag.contains(AFFECTION_DAY_TAG) ? tag.getLong(AFFECTION_DAY_TAG) : -1L;
        this.companionshipDay = tag.contains(COMPANIONSHIP_DAY_TAG) ? tag.getLong(COMPANIONSHIP_DAY_TAG) : -1L;
        this.dailyAffection = tag.contains(DAILY_AFFECTION_TAG) ? tag.getInt(DAILY_AFFECTION_TAG) : 0;
        this.campGuardCenter = tag.contains(CAMP_GUARD_X_TAG) && tag.contains(CAMP_GUARD_Z_TAG)
                ? new BlockPos(tag.getInt(CAMP_GUARD_X_TAG), 0, tag.getInt(CAMP_GUARD_Z_TAG)) : null;
        this.swordFallbackActive = tag.contains(SWORD_FALLBACK_TAG) && tag.getBoolean(SWORD_FALLBACK_TAG);
        if (tag.contains(COMPANION_INVENTORY_TAG)) {
            this.companionInventory.deserializeNBT(this.registryAccess(), tag.getCompound(COMPANION_INVENTORY_TAG));
            // 存档迁移：旧版少女背包是 64 格，现已压缩为 27 格（3×9）。
            // 反序列化可能让 handler 保留旧尺寸，这里把超出 27 格的物品掉落到少女脚下并截断，避免物品隐形丢失。
            int size = this.companionInventory.getSlots();
            if (size > 27) {
                if (!this.level().isClientSide()) {
                    for (int i = 27; i < size; i++) {
                        ItemStack overflow = this.companionInventory.getStackInSlot(i);
                        if (!overflow.isEmpty()) {
                            this.companionInventory.setStackInSlot(i, ItemStack.EMPTY);
                            this.spawnAtLocation(overflow, 0.0F);
                        }
                    }
                }
                this.companionInventory.setSize(27);
            }
        }
        L2SonnetHooks.restoreCompanionHealth(this, tag);
    }

    /** 日记每页对应一段日期记录，使用独立翻译键，客户端按各自语言显示。 */
    private static java.util.List<Filterable<Component>> diaryPages(String variant) {
        java.util.List<Filterable<Component>> pages = new java.util.ArrayList<>(DIARY_PAGE_COUNT);
        boolean healed = variant.startsWith("healed_");
        String sourceVariant = healed ? variant.substring("healed_".length()) : variant;
        for (int page = 1; page <= DIARY_PAGE_COUNT; page++) {
            String key = healed && page == DIARY_PAGE_COUNT
                    ? "diary.endbound_ember.healed." + sourceVariant + ".page4"
                    : "diary.endbound_ember." + sourceVariant + ".page" + page;
            pages.add(Filterable.passThrough(Component.translatable(key)));
        }
        return pages;
    }

    private void ensureDiaryBook() {
        if (this.level().isClientSide || this.diaryBookChecked || this.diaryVariant().isBlank()) return;
        String variant = this.diaryVariant();
        int targetSlot = -1;
        for (int i = 0; i < companionInventory.getSlots(); i++) {
            ItemStack stack = companionInventory.getStackInSlot(i);
            if (!stack.has(DataComponents.CUSTOM_DATA)) continue;
            CompoundTag data = stack.get(DataComponents.CUSTOM_DATA).copyTag();
            if (!data.getBoolean(DIARY_BOOK_TAG)) continue;
            if (variant.equals(data.getString(DIARY_VARIANT_TAG))
                    && data.getInt(DIARY_BOOK_VERSION_TAG) == DIARY_BOOK_VERSION) {
                this.diaryBookChecked = true;
                return;
            }
            companionInventory.setStackInSlot(i, ItemStack.EMPTY);
            if (targetSlot < 0) targetSlot = i;
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag bookData = new CompoundTag();
        bookData.putBoolean(DIARY_BOOK_TAG, true);
        bookData.putString(DIARY_VARIANT_TAG, variant);
        bookData.putInt(DIARY_BOOK_VERSION_TAG, DIARY_BOOK_VERSION);
        book.set(DataComponents.CUSTOM_DATA, CustomData.of(bookData));
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("少女日记 / Girl's Diary"),
                "一位少女 / A Girl",
                0,
                diaryPages(variant),
                false));
        if (targetSlot < 0) {
            for (int i = 0; i < companionInventory.getSlots(); i++) {
                if (companionInventory.getStackInSlot(i).isEmpty()) {
                    targetSlot = i;
                    break;
                }
            }
        }
        if (targetSlot < 0) return;
        companionInventory.setStackInSlot(targetSlot, book);
        this.diaryBookChecked = true;
    }

    public int getSkinVariant() {
        return this.entityData.get(SKIN_VARIANT);
    }

    public boolean isOrderedToSit() {
        return this.entityData.get(ORDERED_SIT);
    }

    public void setOrderedToSit(boolean orderedSit) {
        this.entityData.set(ORDERED_SIT, orderedSit);
        if (orderedSit) this.getNavigation().stop();
    }

    public int getAffection() {
        return this.entityData.get(AFFECTION);
    }

    public void setAffection(int affection) {
        this.entityData.set(AFFECTION, Math.max(0, Math.min(100, affection)));
    }

    public void changeAffection(int amount) {
        this.setAffection(this.getAffection() + amount);
    }

    private void addDailyAffection(int amount) {
        long day = this.level().getDayTime() / 24000L;
        if (this.affectionDay != day) {
            this.affectionDay = day;
            this.dailyAffection = 0;
        }
        int gain = Math.min(Math.max(amount, 0), DAILY_AFFECTION_LIMIT - this.dailyAffection);
        if (gain <= 0) return;
        this.dailyAffection += gain;
        changeAffection(gain);
    }

    public void recordCombatAffection() {
        if (!this.level().isClientSide) addDailyAffection(1);
    }

    public void setSkinVariant(int variant) {
        this.entityData.set(SKIN_VARIANT, Math.max(0, Math.min(19, variant)));
        this.diaryBookChecked = false;
    }

    /** 该少女使用的日记文本变体，子类可覆盖以提供各自的日记集合。 */
    public String diaryVariant() {
        String[] variants = diaryVariants();
        int index = Math.max(0, this.getSkinVariant() - 1);
        return variants[index % variants.length];
    }

    /** 日记变体列表，子类覆盖本方法即可更换整套日记内容。 */
    protected String[] diaryVariants() {
        return DIARY_VARIANTS;
    }

    @Override
    protected void onOffspringSpawnedFromEgg(Player player, Mob child) {
        super.onOffspringSpawnedFromEgg(player, child);
        // 刷怪蛋生成幼体不会经过 finalizeSpawn，需要单独分配皮肤。
        if (child instanceof ZombieGirl girl) {
            girl.setSkinVariant(this.random.nextInt(19) + 1);
        }
    }

    @Override
    public SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,
            net.minecraft.world.entity.MobSpawnType reason,
            @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        this.setSkinVariant(this.random.nextInt(19) + 1);
        // 野生少女初始武器：铁剑、钻石剑、弓或弩；弓手、弩手与枪手在伙伴背包放入 256 支箭 / 512 发子弹，
        // 并额外带一把备用剑：远程弹药耗尽时自动换剑近战，捡到弹药后再换回远程武器。
        // 主手已有武器时（如实体转换、存档读取）不覆盖。溺尸娘子类会因此把三叉戟收进背包。
        boolean spawnReasonAllowsGun = reason == net.minecraft.world.entity.MobSpawnType.NATURAL
                || reason == net.minecraft.world.entity.MobSpawnType.EVENT
                || reason == net.minecraft.world.entity.MobSpawnType.STRUCTURE
                || reason == net.minecraft.world.entity.MobSpawnType.SPAWN_EGG;
        if (this.getMainHandItem().isEmpty()) {
            if (this instanceof DrownedGirl) {
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
            } else {
                boolean gunPoolAvailable = spawnReasonAllowsGun && TaczCompat.hasSpawnGunPool();
            int category = this.random.nextInt(gunPoolAvailable ? 5 : 4);
            if (category == 0) {
                Item item = this.random.nextInt(4) == 0 ? Items.DIAMOND_SWORD : Items.IRON_SWORD;
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
            } else if (category == 1) {
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                storeCompanionStack(new ItemStack(Items.ARROW, SPAWN_ARROW_COUNT));
                storeCompanionStack(createBackupSword());
            } else if (category == 2) {
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
                storeCompanionStack(new ItemStack(Items.ARROW, SPAWN_ARROW_COUNT));
                storeCompanionStack(createBackupSword());
            } else if (category == 3) {
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
            } else if (TaczCompat.equipRandomSpawnGun(this)) {
                storeCompanionStack(createBackupSword());
            } else {
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            }
            }
        }
        // 盔甲：九成个体穿齐四件，最低铁质；每件约一成概率升级为钻石件。
        if (this.random.nextFloat() < 0.9F) {
            equipArmorPiece(EquipmentSlot.HEAD, Items.IRON_HELMET, Items.DIAMOND_HELMET);
            equipArmorPiece(EquipmentSlot.CHEST, Items.IRON_CHESTPLATE, Items.DIAMOND_CHESTPLATE);
            equipArmorPiece(EquipmentSlot.LEGS, Items.IRON_LEGGINGS, Items.DIAMOND_LEGGINGS);
            equipArmorPiece(EquipmentSlot.FEET, Items.IRON_BOOTS, Items.DIAMOND_BOOTS);
        }
        return data;
    }

    /** 远程少女的备用近战剑：约四分之一概率为钻石剑，否则为铁剑。 */
    private ItemStack createBackupSword() {
        return new ItemStack(this.random.nextInt(4) == 0 ? Items.DIAMOND_SWORD : Items.IRON_SWORD);
    }

    /** 空槽位时装上盔甲；约一成概率使用钻石件，否则为铁件。 */
    private void equipArmorPiece(EquipmentSlot slot, net.minecraft.world.item.Item iron, net.minecraft.world.item.Item diamond) {
        if (!this.getItemBySlot(slot).isEmpty()) return;
        this.setItemSlot(slot, new ItemStack(this.random.nextFloat() < 0.12F ? diamond : iron));
    }

    /** 把物品放入伙伴背包的空位；超过单格堆叠上限（且不超过存档 99 上限）时依次分摊到多个槽位。 */
    protected void storeCompanionStack(ItemStack stack) {
        ItemStack pending = stack.copy();
        int limit = Math.min(pending.getMaxStackSize(), MAX_SERIALIZED_STACK);
        for (int i = 0; i < this.companionInventory.getSlots() && !pending.isEmpty(); i++) {
            if (this.companionInventory.getStackInSlot(i).isEmpty()) {
                int amount = Math.min(pending.getCount(), limit);
                this.companionInventory.setStackInSlot(i, pending.copyWithCount(amount));
                pending.shrink(amount);
            }
        }
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        if (this instanceof HumanGirl) {
            return switch (this.random.nextInt(3)) {
                case 0 -> EndboundEmber.HUMAN_GIRL_IDLE_1.get();
                case 1 -> EndboundEmber.HUMAN_GIRL_IDLE_2.get();
                default -> EndboundEmber.HUMAN_GIRL_IDLE_3.get();
            };
        }
        return switch (this.random.nextInt(3)) {
            case 0 -> EndboundEmber.HUSK_GIRL_IDLE_1.get();
            case 1 -> EndboundEmber.HUSK_GIRL_IDLE_2.get();
            default -> EndboundEmber.HUSK_GIRL_IDLE_3.get();
        };
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return this.random.nextBoolean() ? EndboundEmber.HUSK_GIRL_HUST_1.get() : EndboundEmber.HUSK_GIRL_HUST_2.get();
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getDeathSound() { return EndboundEmber.HUSK_GIRL_FAREWELL_1.get(); }
    @Override public boolean isSunSensitive() { return false; }

    /**
     * 少女即使继承自僵尸也不应阻止玩家睡眠；子类继承此覆写后同样生效。
     */
    @Override
    public boolean isPreventingPlayerRest(Player player) {
        return false;
    }

    @Override protected boolean convertsInWater() { return false; }
    @Override public boolean isInvertedHealAndHarm() { return false; }
    @Override public void checkDespawn() { }

    @Override
    public MobCategory getClassification(boolean forSpawnCount) {
        MobCategory category = this.getType().getCategory();
        // 只豁免亡灵少女的刷怪计数，保留实体分类及人类少女的生物上限统计。
        if (forSpawnCount && category == MobCategory.MONSTER
                && !Config.UNDEAD_GIRL_COUNT_TOWARD_MOB_CAP.get()) {
            return MobCategory.MISC;
        }
        return category;
    }

    @Override
    protected boolean isImmobile() {
        // 原版通过此判断跳过本 tick 的目标选择和行为 AI，包括已运行的跟随与攻击目标。
        return super.isImmobile() || isProtectedNightSleep();
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        // 统一在目标入口拒绝友方目标，不取消全局目标事件。
        // 枪声激怒尝试写入玩家时保留现有敌人，避免打断正在进行的瞄准与射击。
        // null 仍正常交给原版处理，保证驯服、目标死亡和 AI 停止时可以清理旧目标。
        if (target instanceof Player || target instanceof ZombieGirl
                || target instanceof Anahita boss && !boss.isChallengerCompanion(this)) return;
        if (target == null || !isProtectedNightSleep()) super.setTarget(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!isProtectedNightSleep()) return super.hurt(source, amount);
        boolean wasHandlingSleepingDamage = this.handlingSleepingDamage;
        this.handlingSleepingDamage = true;
        try {
            return super.hurt(source, amount);
        } finally {
            this.handlingSleepingDamage = wasHandlingSleepingDamage;
        }
    }

    @Override
    public void stopSleeping() {
        // 只跳过 LivingEntity.hurt 的唤醒，不免伤，也不拦截死亡、坏床或主动召回的清床。
        if (this.handlingSleepingDamage && isAlive() && isProtectedNightSleep()) return;
        super.stopSleeping();
    }

    @Override
    public void tick() {
        if (!level().isClientSide) {
            // 先完成换剑或换回枪械，再让 TaCZ 同步本轮 AI 实际使用的主手。
            if (this.tickCount % 4 == 0) updateWeaponFallback();
            ItemStack gun = TaczCompat.isGun(getMainHandItem()) ? getMainHandItem() : ItemStack.EMPTY;
            if (gun != drawnGun) {
                drawnGun = gun;
                TaczCompat.draw(this);
            }
        }

        if (!level().isClientSide && isSleeping() && isTamed() && !level().isNight()) stopSleeping();
        // 睡眠时每 tick 清除寻路和速度，并回到原版记录的床头坐标，避免 AI 或残余惯性带走实体。
        if (isSleeping()) lockSleepingPosition();
        super.tick();
        if (isSleeping()) lockSleepingPosition();
        if (this.level().isClientSide) return;
        this.handCrankWork.checkAssignment();
        ensureDiaryBook();
        ItemStack heldWeapon = getMainHandItem();
        if (heldWeapon.getItem() instanceof com.emberstar.endbounember.item.DawnBreakBowItem) {
            com.emberstar.endbounember.item.DawnBreakBowItem.applyDefaultEnchantments(heldWeapon, level().registryAccess());
            if (tickCount % com.emberstar.endbounember.enchantment.MadeInChinaEnchantment.AUTO_REPAIR_INTERVAL_TICKS == 0) {
                com.emberstar.endbounember.enchantment.MadeInChinaEnchantment.repair(heldWeapon);
            }
        }
        if (isTamed() && this.tickCount % 10 == 0) {
            eatFromCompanionInventory();
            handleBedRest();
        }
        if (this.tickCount % 20 == 0) {
            updateCompanionship();
            tickReinforcementLifetime();
        }
    }

    /** 临时增援到期后自行离开，避免多轮召唤累积；被玩家驯服则转为常驻个体。 */
    private void tickReinforcementLifetime() {
        CompoundTag data = getPersistentData();
        if (!data.contains(REINFORCEMENT_UNTIL_TAG)) return;
        if (isTamed() || isCampGuard()) {
            data.remove(REINFORCEMENT_UNTIL_TAG);
            return;
        }
        if (level().getGameTime() >= data.getLong(REINFORCEMENT_UNTIL_TAG)) {
            discard();
        }
    }

    /**
     * 陪伴判定：每个游戏日只需陪伴一次即可获得 1 点好感度。
     * 已驯服的少女优先判定主人，未驯服（野生）的少女则以最近的玩家作为陪伴对象，
     * 因此「陪在他身边」对驯服与野生状态同样成立。
     */
    private void updateCompanionship() {
        long day = this.level().getDayTime() / 24000L;
        if (this.companionshipDay == day) return;
        if (findCompanionPlayer() == null) return;
        this.companionshipDay = day;
        addDailyAffection(1);
    }

    @Nullable
    private Player findCompanionPlayer() {
        Player ownerPlayer = getOwnerPlayer();
        if (ownerPlayer != null && ownerPlayer.isAlive()
                && distanceToSqr(ownerPlayer) <= COMPANIONSHIP_DISTANCE_SQR) {
            return ownerPlayer;
        }
        Player nearest = this.level().getNearestPlayer(this, Math.sqrt(COMPANIONSHIP_DISTANCE_SQR));
        return nearest != null && nearest.isAlive() ? nearest : null;
    }

    /** 使用支持危险格与深坑约束的地面寻路，并保留原版开门能力。 */
    @Override
    protected PathNavigation createNavigation(Level level) {
        GroundPathNavigation navigation = new GroundPathNavigation(this, level) {
            @Override
            protected boolean canUpdatePath() {
                return super.canUpdatePath() || ZombieGirl.this.onClimbable()
                        || isClimbBlock(ZombieGirl.this.blockPosition().below());
            }

            @Override
            protected Vec3 getTempMobPos() {
                return isFollowingClimbPath() ? ZombieGirl.this.position() : super.getTempMobPos();
            }

            @Override
            protected double getGroundY(Vec3 position) {
                return isFollowingClimbPath() ? position.y : super.getGroundY(position);
            }

            @Override
            protected void followThePath() {
                if (!isFollowingClimbPath()) {
                    super.followThePath();
                    return;
                }
                // 原版一格高度容差与拐角抄近路会提前跳过下行节点。
                Vec3 target = this.path.getNextEntityPos(this.mob);
                if (Math.abs(this.mob.getX() - target.x) < 0.2D
                        && Math.abs(this.mob.getZ() - target.z) < 0.2D
                        && Math.abs(this.mob.getY() - target.y) < 0.12D) {
                    this.path.advance();
                }
                this.doStuckDetection(this.mob.position());
            }

            @Override
            public void tick() {
                if (isOrderedToSit() || isSleeping()) {
                    this.stop();
                    return;
                }
                super.tick();
            }

            @Override
            protected PathFinder createPathFinder(int maxVisitedNodes) {
                this.nodeEvaluator = new SafeWalkNodeEvaluator();
                this.nodeEvaluator.setCanPassDoors(true);
                ZombieGirl.this.setPathfindingMalus(PathType.LAVA, -1.0F);
                ZombieGirl.this.setPathfindingMalus(PathType.DAMAGE_FIRE, -1.0F);
                ZombieGirl.this.setPathfindingMalus(PathType.DAMAGE_OTHER, -1.0F);
                ZombieGirl.this.setPathfindingMalus(PathType.DANGER_FIRE, -1.0F);
                ZombieGirl.this.setPathfindingMalus(PathType.DANGER_OTHER, -1.0F);
                return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
            }
        };
        navigation.setCanOpenDoors(true);
        navigation.setCanPassDoors(true);
        return navigation;
    }

    private boolean isClimbBlock(BlockPos pos) {
        return this.level().getBlockState(pos).isLadder(this.level(), pos, this);
    }

    private boolean isFollowingClimbPath() {
        if (this.isOrderedToSit() || this.isSleeping() || this.isInWater() || this.isInLava()
                || this.isPassenger() || this.isNoAi()) return false;
        Path path = this.getNavigation().getPath();
        if (path == null || path.isDone()) return false;
        BlockPos feet = this.blockPosition();
        Node next = path.getNextNode();
        if (Math.abs(next.x + 0.5D - this.getX()) > 1.4D
                || Math.abs(next.z + 0.5D - this.getZ()) > 1.4D) return false;
        return isClimbBlock(feet) || isClimbBlock(feet.below())
                || (isClimbBlock(next.asBlockPos()) && Math.abs(next.y - this.getY()) < 1.2D);
    }

    @Override
    public boolean isDescending() {
        Path path = this.getNavigation() == null ? null : this.getNavigation().getPath();
        return super.isDescending() || (isFollowingClimbPath() && path != null
                && path.getNextNode().y < this.getY() - 0.05D);
    }

    @Override
    public Vec3 handleRelativeFrictionAndCalculateMovement(Vec3 input, float friction) {
        if (this.level().isClientSide || this.isInWater() || this.isInLava()) {
            return super.handleRelativeFrictionAndCalculateMovement(input, friction);
        }
        boolean following = isFollowingClimbPath();
        if (!following && !this.onClimbable()) {
            return super.handleRelativeFrictionAndCalculateMovement(input, friction);
        }
        if (this.isOrderedToSit() || this.isSleeping()) {
            this.setDeltaMovement(Vec3.ZERO);
            return Vec3.ZERO;
        }
        if (following) {
            Vec3 target = this.getNavigation().getPath().getNextEntityPos(this);
            double dx = target.x - this.getX();
            double dz = target.z - this.getZ();
            double dy = target.y - this.getY();
            // 先对齐攀爬列；到达出口高度后才允许横向离开。
            boolean vertical = Math.abs(dy) > 0.08D;
            BlockPos feet = this.blockPosition();
            if (dy > 0.12D && (isClimbBlock(feet) || isClimbBlock(feet.below()))
                    && (Mth.floor(target.x) != feet.getX() || Mth.floor(target.z) != feet.getZ())) {
                dx = feet.getX() + 0.5D - this.getX();
                dz = feet.getZ() + 0.5D - this.getZ();
            }
            double horizontalLimit = vertical ? 0.08D : 0.16D;
            double vy = Mth.clamp(dy, -0.15D, 0.20D);
            if (vertical && dx * dx + dz * dz > 0.16D) vy = Math.min(vy, 0.0D);
            this.setDeltaMovement(Mth.clamp(dx, -horizontalLimit, horizontalLimit), vy,
                    Mth.clamp(dz, -horizontalLimit, horizontalLimit));
            if (dx * dx + dz * dz > 0.001D) {
                this.setYRot((float)(Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F);
            }
        } else {
            // 保留无路径时的普通水平移动和下滑，但不再由撞墙/跳跃自动向上爬。
            float speed = this.onGround() ? this.getSpeed() * (0.21600002F / (friction * friction * friction))
                    : this.getFlyingSpeed();
            this.moveRelative(speed, input);
            Vec3 motion = this.getDeltaMovement();
            this.setDeltaMovement(Mth.clamp(motion.x, -0.15D, 0.15D),
                    Mth.clamp(motion.y, -0.15D, 0.0D), Mth.clamp(motion.z, -0.15D, 0.15D));
        }
        if (this.onClimbable()) this.resetFallDistance();
        this.move(MoverType.SELF, this.getDeltaMovement());
        return this.getDeltaMovement();
    }

    /** 地面 evaluator：危险路径类型不可进入，OPEN 下探仅允许一格落差。 */
    private static final class SafeWalkNodeEvaluator extends WalkNodeEvaluator {
        private boolean dangerousStart;

        private boolean isClimbBlock(BlockPos pos) {
            return this.currentContext.getBlockState(pos).isLadder(this.mob.level(), pos, this.mob);
        }

        private boolean isClimbPosition(BlockPos pos) {
            if (isClimbBlock(pos)) return true;
            if (!isClimbBlock(pos.below())) return false;
            PathType type = super.getPathType(this.currentContext, pos.getX(), pos.getY(), pos.getZ());
            return type == PathType.OPEN || type == PathType.WALKABLE;
        }

        private AABB climbingBox(BlockPos pos) {
            double half = this.mob.getBbWidth() * 0.5D;
            return new AABB(pos.getX() + 0.5D - half, pos.getY() + 0.001D, pos.getZ() + 0.5D - half,
                    pos.getX() + 0.5D + half, pos.getY() + this.mob.getBbHeight() - 0.001D,
                    pos.getZ() + 0.5D + half);
        }

        private boolean hasClimbingSpace(AABB box) {
            // 使用候选节点的脚部高度，而非实体当前位置；脚手架允许向下穿过顶面。
            var collisionContext = new EntityCollisionContext(true, box.minY, this.mob.getMainHandItem(),
                    this.mob::canStandOnFluid, this.mob) { };
            for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                    Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
                VoxelShape shape = this.currentContext.getBlockState(pos)
                        .getCollisionShape(this.currentContext.level(), pos, collisionContext);
                if (!shape.isEmpty() && net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                        net.minecraft.world.phys.shapes.Shapes.create(box),
                        shape.move(pos.getX(), pos.getY(), pos.getZ()), net.minecraft.world.phys.shapes.BooleanOp.AND)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public Node getStart() {
            if (isClimbPosition(this.mob.blockPosition())) return this.getStartNode(this.mob.blockPosition());
            return super.getStart();
        }

        @Override
        protected double getFloorLevel(BlockPos pos) {
            return isClimbPosition(pos) ? pos.getY() : super.getFloorLevel(pos);
        }

        @Override
        protected Node getStartNode(BlockPos pos) {
            Node start = super.getStartNode(pos);
            this.dangerousStart = start.costMalus < 0.0F;
            return start;
        }

        @Override
        public PathType getPathType(net.minecraft.world.level.pathfinder.PathfindingContext context, int x, int y, int z) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = context.level().getBlockState(pos);
            if (state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) || state.is(Blocks.LAVA)) {
                return PathType.LAVA;
            }
            if (state.is(BlockTags.FIRE) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CAMPFIRE)
                    || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.LAVA_CAULDRON)) {
                return PathType.DAMAGE_FIRE;
            }
            if (state.is(Blocks.CACTUS)) return PathType.DAMAGE_OTHER;
            PathType original = super.getPathType(context, x, y, z);
            if (isClimbPosition(pos)) {
                PathType surrounding = checkNeighbourBlocks(context, x, y, z, PathType.WALKABLE);
                if (this.mob.getPathfindingMalus(surrounding) < 0.0F) return surrounding;
                if (original != PathType.BLOCKED && original != PathType.OPEN
                        && original != PathType.WALKABLE && original != PathType.WATER
                        && this.mob.getPathfindingMalus(original) < 0.0F) return original;
                return hasClimbingSpace(climbingBox(pos)) ? PathType.WALKABLE : PathType.BLOCKED;
            }
            return original;
        }

        @Override
        public int getNeighbors(Node[] outputArray, Node node) {
            int count = super.getNeighbors(outputArray, node);
            if (this.dangerousStart) {
                int safeCount = 0;
                for (int i = 0; i < count; i++) {
                    if (outputArray[i].costMalus >= 0.0F) outputArray[safeCount++] = outputArray[i];
                }
                count = safeCount;
            }
            BlockPos origin = node.asBlockPos();
            for (Direction direction : new Direction[] {Direction.UP, Direction.DOWN}) {
                BlockPos destination = origin.relative(direction);
                // 顶端保留一格虚拟出口；没有相连攀爬段时不能凭空上下移动。
                if (!(isClimbBlock(origin) || isClimbBlock(destination))
                        || !isClimbPosition(origin) || !isClimbPosition(destination)) continue;
                PathType type = this.getCachedPathType(destination.getX(), destination.getY(), destination.getZ());
                if (type != PathType.WALKABLE || this.mob.getPathfindingMalus(type) < 0.0F
                        || !hasClimbingSpace(climbingBox(origin).minmax(climbingBox(destination)))) continue;
                Node neighbor = this.getNode(destination);
                if (!neighbor.closed && count < outputArray.length) {
                    neighbor.type = type;
                    neighbor.costMalus = Math.max(neighbor.costMalus, this.mob.getPathfindingMalus(type));
                    outputArray[count++] = neighbor;
                }
            }
            return count;
        }

        @Override
        protected Node findAcceptedNode(int x, int y, int z, int verticalDeltaLimit,
                double nodeFloorLevel, net.minecraft.core.Direction direction, PathType pathType) {
            Node node = super.findAcceptedNode(x, y, z, verticalDeltaLimit, nodeFloorLevel, direction, pathType);
            // 原版会把多格 OPEN 坑洞折叠为其底部 WALKABLE 节点，发生在通用 malus 判断之后。
            // 只过滤这一类落差，不影响正常一格下台阶和 evaluator 对楼梯的 WALKABLE 识别。
            if (node != null && node.y < y - 1
                    && this.getPathType(this.currentContext, node.x, node.y, node.z) == PathType.WALKABLE
                    && this.getPathType(this.currentContext, x, y - 1, z) == PathType.OPEN) {
                return null;
            }
            return node;
        }
    }

    /** 集中判断地面移动目标：脚部空间及其上方均不能有危险，且下方必须存在实体支撑面。 */
    public static boolean isSafeGroundDestination(BlockPos feet, Level level) {
        if (isDangerous(feet, level) || isDangerous(feet.above(), level) || isDangerous(feet.below(), level)) {
            return false;
        }
        if (!level.getFluidState(feet).isEmpty() || !level.getFluidState(feet.above()).isEmpty()) return false;
        BlockPos supportPos = feet.below();
        BlockState support = level.getBlockState(supportPos);
        if (!support.blocksMotion()) return false;
        VoxelShape shape = support.getCollisionShape(level, supportPos);
        return !shape.isEmpty() && shape.max(net.minecraft.core.Direction.Axis.Y) > 0.0D;
    }

    private boolean isProtectedNightSleep() {
        // 原版会从存档恢复 SleepingPos，夜间保护无需另外存储状态。
        return !level().isClientSide && isSleeping() && isTamed() && level().isNight();
    }

    /** 睡眠期间保持原版睡姿和床头位置。 */
    private void lockSleepingPosition() {
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        getSleepingPos().ifPresent(bedHead -> {
            BlockState state = level().getBlockState(bedHead);
            if (state.is(BlockTags.BEDS) && state.getValue(BedBlock.PART) == BedPart.HEAD) {
                setPos(bedHead.getX() + 0.5D, bedHead.getY() + 0.6875D, bedHead.getZ() + 0.5D);
                setPose(Pose.SLEEPING);
            }
        });
    }

    private void handleBedRest() {
        if (isSleeping() || !level().isNight() || getTarget() != null || isInWater()) return;
        BlockPos center = blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-8, -1, -8), center.offset(8, 1, 8))) {
            BlockState state = level().getBlockState(pos);
            if (!state.is(BlockTags.BEDS) || state.getValue(BedBlock.OCCUPIED)) continue;
            if (distanceToSqr(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D) > 64.0D) continue;

            // 搜索范围可能先命中床尾；startSleeping 必须收到实际床头坐标，否则姿态和位置会错位。
            BlockPos bedHead = state.getValue(BedBlock.PART) == BedPart.HEAD
                    ? pos.immutable()
                    : pos.relative(state.getValue(BedBlock.FACING)).immutable();
            BlockState headState = level().getBlockState(bedHead);
            if (!headState.is(BlockTags.BEDS) || headState.getValue(BedBlock.PART) != BedPart.HEAD) continue;
            getNavigation().stop();
            startSleeping(bedHead);
            return;
        }
    }

    private void eatFromCompanionInventory() {
        if (getHealth() > getMaxHealth() * 0.75F) return;
        for (int i = 0; i < companionInventory.getSlots(); i++) {
            ItemStack stack = companionInventory.getStackInSlot(i);
            if (!isHealingFood(stack)) continue;
            consumeFood(stack);
            if (stack.isEmpty()) companionInventory.setStackInSlot(i, ItemStack.EMPTY);
            return;
        }
    }

    private void consumeFood(ItemStack stack) {
        heal(8.0F);
        if (!(this instanceof HumanGirl)) {
            // 走 NEUTRAL 声道：否则会随"敌对生物"音量滑块一起被压低甚至静音，导致听不到啃肉声
            level().playSound(null, getX(), getY(), getZ(),
                    EndboundEmber.HUSK_GIRL_EAT_1.get(), SoundSource.NEUTRAL, 1.2F, 1.0F);
        }
        if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 1));
            addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
            addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600));
            addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600));
        }
        stack.shrink(1);
    }

    protected boolean isHealingFood(ItemStack stack) {
        return isTamingFood(stack);
    }

    private boolean feedByPlayer(Player player, ItemStack stack) {
        if (!isTamed() || !isOwnedBy(player) || !isHealingFood(stack) || getHealth() >= getMaxHealth()) return false;
        if (!player.getAbilities().instabuild) consumeFood(stack);
        else {
            ItemStack copy = stack.copyWithCount(1);
            consumeFood(copy);
        }
        addDailyAffection(1);
        return true;
    }

    public boolean isTamed() { return this.getOwnerUUID() != null; }
    public boolean isOwnedBy(Player player) {
        return player.getUUID().equals(this.getOwnerUUID());
    }
    @Nullable public UUID getOwnerUUID() {
        if (this.owner != null) return this.owner;
        String synced = this.entityData.get(OWNER_UUID);
        try { return synced.isEmpty() ? null : UUID.fromString(synced); }
        catch (IllegalArgumentException ignored) { return null; }
    }
    public void setOwnerUUID(@Nullable UUID owner) {
        this.owner = owner;
        this.entityData.set(OWNER_UUID, owner == null ? "" : owner.toString());
    }

    @Nullable
    public Player getOwnerPlayer() {
        UUID ownerId = this.getOwnerUUID();
        return ownerId == null ? null : this.level().getPlayerByUUID(ownerId);
    }

    protected boolean isTamingFood(ItemStack stack) {
        return stack.is(Items.ROTTEN_FLESH) || stack.is(Items.BEEF) || stack.is(Items.PORKCHOP)
                || stack.is(Items.CHICKEN) || stack.is(Items.MUTTON) || stack.is(Items.RABBIT);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        // 搬运组合键优先于背包交互；拾取条件和归属校验仍由 Carry On 处理。
        if (com.emberstar.endbounember.compat.CarryOnCompat.isPickupRequested(player)) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        // 手持生命之星右键少女时只进行治愈，不打开背包界面。
        if (stack.getItem() instanceof LifeStarItem) return InteractionResult.PASS;
        // 无主的星尘交给物品自身的 interactLivingEntity 处理收容。
        if (stack.getItem() instanceof UnownedStardustItem) return super.mobInteract(player, hand);
        if (this.isTamed() && feedByPlayer(player, stack)) {
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        if (!this.isTamed() && this.isTamingFood(stack)) {
            if (!player.getAbilities().instabuild) stack.shrink(1);
            if (!this.level().isClientSide) {
                this.setOwnerUUID(player.getUUID());
                this.setTarget(null);
                this.navigation.stop();
                this.addDailyAffection(1);
                // 驯服喂食与日常喂食体验一致，同样播放嚼肉音效（幸存者少女无专用音效，保持安静）
                if (!(this instanceof HumanGirl)) {
                    this.playSound(EndboundEmber.HUSK_GIRL_EAT_1.get(), 1.0F, 1.0F);
                }
                if (player instanceof ServerPlayer serverPlayer) {
                    ModAdvancements.award(serverPlayer, ModAdvancements.TAME_GIRL);
                }
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        // 用 isOwnedBy 而非直接读 this.owner：客户端的 owner 字段未同步可能为 null，
        // getOwnerUUID() 会回退到已同步的 entityData，避免在客户端 mobInteract 时 NPE。
        if (this.isTamed() && this.isOwnedBy(player)) {
            if (!this.level().isClientSide) {
                player.openMenu(new MenuProvider() {
                    @Override public Component getDisplayName() { return Component.translatable("entity.endbound_ember.companion_inventory"); }
                    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
                        return new CompanionMenu(id, inventory, ZombieGirl.this);
                    }
                }, buffer -> buffer.writeVarInt(this.getId()));
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    /** 车万女仆的实体 ID：野生与被驯服的女仆均在保护白名单内；敌对女仆妖精（touhou_little_maid:fairy）不在白名单。 */
    private static final ResourceLocation PROTECTED_MAID_ID =
            ResourceLocation.fromNamespaceAndPath("touhou_little_maid", "maid");

    @Override
    public boolean canAttackType(EntityType<?> type) {
        if (isFriendlySoul(type) || isProtectedMaid(type)) return false;
        return super.canAttackType(type);
    }

    /** 玩家、友好生物与同类（丧尸娘、溺尸娘）永远不能成为攻击目标。 */
    public static boolean isFriendlySoul(EntityType<?> type) {
        return type == EntityType.PLAYER
                || type.is(EndboundEmber.FRIENDLY_MOB_TAG)
                || type.is(ModTags.EntityTypes.ZOMBIE_GIRLS);
    }

    /**
     * 车万女仆保护白名单：野生或被玩家驯服的女仆即便被主人攻击，少女也不会协助攻击她们。
     * 通过实体注册 ID 判断而非直接引用类型，保持对车万女仆模组的软依赖（未安装时恒为 false）。
     */
    public static boolean isProtectedMaid(EntityType<?> type) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(PROTECTED_MAID_ID);
    }

    public boolean isRangedWeapon(ItemStack stack) {
        return stack.getItem() instanceof BowItem || stack.is(Items.CROSSBOW) || stack.is(Items.TRIDENT) || TaczCompat.isGun(stack);
    }

    /** 是否处于三叉戟远程姿态，背包中取出三叉戟时也算。 */
    public boolean isWieldingTrident() {
        return this.getWeaponForCombat().is(Items.TRIDENT);
    }

    private boolean hasUsableRangedWeapon() {
        ItemStack weapon = getWeaponForCombat();
        if (!isRangedWeapon(weapon)) return false;
        return hasUsableAmmoFor(weapon);
    }

    /** 依赖背包弹药的远程武器：弓、弩、枪械；三叉戟可回收，不在此列。 */
    public boolean isAmmoDependentRangedWeapon(ItemStack stack) {
        return stack.getItem() instanceof BowItem || stack.is(Items.CROSSBOW) || TaczCompat.isGun(stack);
    }

    /** 某种物品是否可作为该武器的弹药：箭矢（含药水箭、光灵箭）、破晓弓专用箭或枪械匹配的子弹/弹药箱。 */
    public boolean isAmmoUsableByWeapon(ItemStack weapon, ItemStack ammo) {
        if (weapon.isEmpty() || ammo.isEmpty()) return false;
        if (TaczCompat.isGun(weapon)) return TaczCompat.isAmmoForGun(weapon, ammo);
        if (weapon.getItem() instanceof com.emberstar.endbounember.item.DawnBreakBowItem) {
            return ammo.is(EndboundEmber.DAWN_ARROW.get());
        }
        return (weapon.getItem() instanceof BowItem || weapon.is(Items.CROSSBOW))
                && (ammo.is(Items.ARROW) || ammo.is(Items.TIPPED_ARROW) || ammo.is(Items.SPECTRAL_ARROW));
    }

    /** 这把武器当前是否还有可用弹药（枪械同时检查弹匣与背包储备）。 */
    public boolean hasUsableAmmoFor(ItemStack weapon) {
        if (TaczCompat.isGun(weapon)) return TaczCompat.canUse(this, weapon);
        if (weapon.is(Items.TRIDENT) || (weapon.is(Items.CROSSBOW) && CrossbowItem.isCharged(weapon))) return true;
        if (!(weapon.getItem() instanceof BowItem)) return false;
        for (int i = 0; i < this.companionInventory.getSlots(); i++) {
            if (isAmmoUsableByWeapon(weapon, this.companionInventory.getStackInSlot(i))) return true;
        }
        return false;
    }

    /** 背包中该武器可用的弹药总量；枪械额外计入弹匣内余弹与弹药箱/散装子弹。 */
    public int countUsableAmmo(ItemStack weapon) {
        if (weapon.isEmpty()) return 0;
        if (TaczCompat.isGun(weapon)) return TaczCompat.getGunTotalAmmo(this, weapon);
        int total = 0;
        for (int i = 0; i < this.companionInventory.getSlots(); i++) {
            ItemStack stack = this.companionInventory.getStackInSlot(i);
            if (isAmmoUsableByWeapon(weapon, stack)) total += stack.getCount();
        }
        return total;
    }

    /** 弹药储备目标量：弓弩 256 支，枪械 512 发；空闲时低于该值会主动捡拾地上的弹药补齐。 */
    public int ammoReserveTarget(ItemStack weapon) {
        return TaczCompat.isGun(weapon) ? TaczCompat.SPAWN_GUN_AMMO : SPAWN_ARROW_COUNT;
    }

    /** 每 4 tick 检查一次：远程武器弹药用尽时把背包里的剑换到主手，捡到弹药后再换回远程武器。 */
    private void updateWeaponFallback() {
        if (this.isSleeping() || !this.isAlive()) return;
        ItemStack mainHand = this.getMainHandItem();
        if (this.swordFallbackActive) {
            if (!mainHand.is(ItemTags.SWORDS)) {
                this.swordFallbackActive = false;
                return;
            }
            for (int i = 0; i < this.companionInventory.getSlots(); i++) {
                ItemStack stowed = this.companionInventory.getStackInSlot(i);
                if (!isAmmoDependentRangedWeapon(stowed) || !hasUsableAmmoFor(stowed)) continue;
                this.stopUsingItem();
                ItemStack sword = mainHand.copy();
                this.setItemSlot(EquipmentSlot.MAINHAND, stowed.copy());
                this.companionInventory.setStackInSlot(i, sword);
                this.swordFallbackActive = false;
                return;
            }
            return;
        }
        if (!isAmmoDependentRangedWeapon(mainHand) || hasUsableRangedWeapon()) return;
        int swordSlot = findCompanionSwordSlot();
        if (swordSlot < 0) return;
        this.stopUsingItem();
        if (TaczCompat.isGun(mainHand)) TaczCompat.stopAim(this);
        ItemStack sword = this.companionInventory.getStackInSlot(swordSlot).copy();
        this.companionInventory.setStackInSlot(swordSlot, mainHand.copy());
        this.setItemSlot(EquipmentSlot.MAINHAND, sword);
        this.swordFallbackActive = true;
    }

    private int findCompanionSwordSlot() {
        for (int i = 0; i < this.companionInventory.getSlots(); i++) {
            if (this.companionInventory.getStackInSlot(i).is(ItemTags.SWORDS)) return i;
        }
        return -1;
    }

    /** 主动捡弹药时对应的远程武器：主手远程武器，或换剑后收进背包的那把。 */
    public ItemStack findRangedWeaponForAmmo() {
        ItemStack mainHand = this.getMainHandItem();
        if (isAmmoDependentRangedWeapon(mainHand)) return mainHand;
        if (this.swordFallbackActive) {
            for (int i = 0; i < this.companionInventory.getSlots(); i++) {
                ItemStack stack = this.companionInventory.getStackInSlot(i);
                if (isAmmoDependentRangedWeapon(stack)) return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** 背包能否接纳这份弹药（箭矢可按堆叠合并，枪械弹药含弹药箱并入逻辑）。 */
    public boolean canAcceptAmmoItem(ItemStack candidate) {
        ItemStack weapon = findRangedWeaponForAmmo();
        if (weapon.isEmpty() || candidate.isEmpty() || !isAmmoUsableByWeapon(weapon, candidate)) return false;
        return TaczCompat.isGun(weapon)
                ? TaczCompat.canPickUpAmmo(this, weapon, candidate)
                : canAddItemToCompanionInventory(candidate);
    }

    /** 拾取地上的弹药实体并收入伙伴背包；全部拾取后移除实体。 */
    public boolean pickUpAmmoItem(ItemEntity itemEntity) {
        ItemStack weapon = findRangedWeaponForAmmo();
        if (weapon.isEmpty()) return false;
        ItemStack stack = itemEntity.getItem();
        if (!isAmmoUsableByWeapon(weapon, stack)) return false;
        boolean picked = TaczCompat.isGun(weapon)
                ? TaczCompat.pickUpAmmo(this, weapon, stack)
                : addItemToCompanionInventory(stack);
        if (picked || stack.isEmpty()) itemEntity.discard();
        else itemEntity.setItem(stack);
        return picked;
    }

    boolean isInAttackPosition(LivingEntity target) {
        if (!getSensing().hasLineOfSight(target)) return false;
        double distance = distanceToSqr(target);
        if (hasUsableRangedWeapon()) {
            if (TaczCompat.isGun(getMainHandItem())) return distance <= TaczCompat.rangeSquared(getMainHandItem());
            return distance <= (isWieldingTrident() ? 18.0D * 18.0D : 16.0D * 16.0D);
        }
        return isWithinMeleeAttackRange(target)
                || distance <= weaponReachSqr(getWeaponForCombat(), target, 0.0D);
    }

    /** 攻击时使用的武器：优先主手，主手无武器时使用背包中的三叉戟。 */
    public ItemStack getWeaponForCombat() {
        ItemStack mainHand = this.getMainHandItem();
        if (!mainHand.isEmpty()) return mainHand;
        return this.findCompanionTrident();
    }

    /** 背包中的三叉戟，供子类覆盖。 */
    public ItemStack findCompanionTrident() {
        return ItemStack.EMPTY;
    }

    public static void registerGunInventory(RegisterCapabilitiesEvent event) {
        event.registerEntity(Capabilities.ItemHandler.ENTITY, ModEntities.ZOMBIE_GIRL.get(), (girl, side) -> side == null ? girl.companionInventory : null);
        event.registerEntity(Capabilities.ItemHandler.ENTITY, ModEntities.DROWNED_GIRL.get(), (girl, side) -> side == null ? girl.companionInventory : null);
        event.registerEntity(Capabilities.ItemHandler.ENTITY, ModEntities.HUMAN_GIRL.get(), (girl, side) -> side == null ? girl.companionInventory : null);
    }

    public long getCompanionInventoryRevision() {
        return this.companionInventoryRevision;
    }

    public int getCompanionInventorySize() {
        return this.companionInventory.getSlots();
    }

    public ItemStack getCompanionStack(int index) {
        return this.companionInventory.getStackInSlot(index);
    }

    public void setCompanionStack(int index, ItemStack stack) {
        this.companionInventory.setStackInSlot(index, stack);
    }

    private ItemStack takeCompanionProjectile() {
        for (int i = 0; i < this.companionInventory.getSlots(); i++) {
            ItemStack stack = this.companionInventory.getStackInSlot(i);
            if (stack.is(Items.TIPPED_ARROW) || stack.is(Items.SPECTRAL_ARROW) || stack.is(Items.ARROW)) {
                ItemStack result = stack.copyWithCount(1);
                stack.shrink(1);
                return result;
            }
        }
        return ItemStack.EMPTY;
    }

    /** 背包能否接纳这份物品：可合并进同类未满堆叠，或存在空槽位。 */
    public boolean canAddItemToCompanionInventory(ItemStack candidate) {
        if (candidate.isEmpty()) return true;
        for (int i = 0; i < this.companionInventory.getSlots(); i++) {
            ItemStack stack = this.companionInventory.getStackInSlot(i);
            if (stack.isEmpty()) return true;
            if (ItemStack.isSameItemSameComponents(stack, candidate) && stack.getCount() < stack.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    /** 把物品合并进伙伴背包；返回 true 表示已全部放入，未放下的余量保留在 pending 中。 */
    public boolean addItemToCompanionInventory(ItemStack pending) {
        if (pending.isEmpty()) return true;
        for (int i = 0; i < this.companionInventory.getSlots(); i++) {
            ItemStack stack = this.companionInventory.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            int limit = Math.min(stack.getMaxStackSize(), MAX_SERIALIZED_STACK);
            if (ItemStack.isSameItemSameComponents(stack, pending) && stack.getCount() < limit) {
                int amount = Math.min(pending.getCount(), limit - stack.getCount());
                stack.grow(amount);
                pending.shrink(amount);
                if (pending.isEmpty()) return true;
            }
        }
        for (int i = 0; i < this.companionInventory.getSlots() && !pending.isEmpty(); i++) {
            if (this.companionInventory.getStackInSlot(i).isEmpty()) {
                int limit = Math.min(pending.getMaxStackSize(), MAX_SERIALIZED_STACK);
                int amount = Math.min(pending.getCount(), limit);
                this.companionInventory.setStackInSlot(i, pending.copyWithCount(amount));
                pending.shrink(amount);
            }
        }
        return pending.isEmpty();
    }

    public void addArrowToCompanionInventory(ItemStack recovered) {
        addItemToCompanionInventory(recovered);
    }

    public static boolean isAllowedEquipment(int index, ItemStack stack) {
        if (index < 0 || index > 5) return false;
        if (index == 4 || index == 5) return true;
        EquipmentSlot slot = EquipmentContainer.equipmentSlot(index);
        return stack.getItem() instanceof ArmorItem armor && armor.getEquipmentSlot() == slot;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float velocity) {
        ItemStack weapon = this.getWeaponForCombat();
        if (weapon.getItem() instanceof CrossbowItem crossbow) {
            crossbow.performShooting(this.level(), this, InteractionHand.MAIN_HAND, weapon, velocity, 1.0F, target);
            return;
        }
        if (weapon.is(Items.TRIDENT)) {
            ThrownTrident trident = new ThrownTrident(this.level(), this, weapon.copy());
            double distance = this.distanceTo(target);
            Vec3 predicted = target.position().add(target.getDeltaMovement().scale(Math.min(distance / 2.5D, 12.0D)));
            Vec3 delta = predicted.add(0.0D, target.getBbHeight() * 0.85D, 0.0D)
                    .subtract(this.getX(), this.getEyeY(), this.getZ());
            trident.shoot(delta.x, delta.y + delta.length() * 0.04D, delta.z, 2.5F, 1.0F);
            this.level().addFreshEntity(trident);
            this.releaseUsingItem();
            this.setAggressive(false);
            return;
        }
        if (weapon.getItem() instanceof com.emberstar.endbounember.item.DawnBreakBowItem bow
                && this.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            for (int i = 0; i < this.companionInventory.getSlots(); i++) {
                ItemStack ammo = this.companionInventory.getStackInSlot(i);
                if (bow.getAllSupportedProjectiles().test(ammo)) {
                    bow.shootFromCompanion(serverLevel, this, InteractionHand.MAIN_HAND, weapon, ammo, target);
                    return;
                }
            }
            return;
        }
        ItemStack projectile = weapon.getItem() instanceof BowItem
                ? this.takeCompanionProjectile()
                : this.getProjectile(weapon);
        if (projectile.isEmpty()) return;
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, projectile, velocity, weapon);
        double distance = this.distanceTo(target);
        Vec3 predicted = target.position().add(target.getDeltaMovement().scale(Math.min(distance / 3.0D, 12.0D)));
        double dx = predicted.x - this.getX();
        double dy = predicted.y + target.getBbHeight() * 0.3333333333333333D - arrow.getY();
        double dz = predicted.z - this.getZ();
        distance = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + distance * 0.2D, dz, 3.0F, 0.75F);
        this.level().addFreshEntity(arrow);
    }

    /**
     * 弩装填时的弹药来源。LivingEntity 默认返回空栈，而 1.21.1 的弩只有在 releaseUsing 阶段
     * 通过本方法取得弹药才会真正装填；返回空会让少女反复拉弩、永远装填不完，表现为原地站桩。
     */
    @Override
    public ItemStack getProjectile(ItemStack weaponStack) {
        if (weaponStack.getItem() instanceof CrossbowItem) {
            for (int i = 0; i < this.companionInventory.getSlots(); i++) {
                ItemStack stack = this.companionInventory.getStackInSlot(i);
                if (stack.is(Items.ARROW) || stack.is(Items.TIPPED_ARROW) || stack.is(Items.SPECTRAL_ARROW)) {
                    // draw() 内部会复制该栈再扣减副本，返回副本不会凭空消耗背包弹药
                    return stack.copyWithCount(1);
                }
            }
            return ItemStack.EMPTY;
        }
        return super.getProjectile(weaponStack);
    }

    @Override
    public void performCrossbowAttack(LivingEntity target, float velocity) {
        ItemStack weapon = this.getMainHandItem();
        if (weapon.getItem() instanceof CrossbowItem crossbow && CrossbowItem.isCharged(weapon)) {
            crossbow.performShooting(this.level(), this, InteractionHand.MAIN_HAND, weapon, velocity, 1.0F, target);
            // 装填时未扣减背包弹药，实际射出后在这里消耗一支
            this.takeCompanionProjectile();
        }
    }

    @Override public void setChargingCrossbow(boolean charging) { this.setAggressive(charging); }
    @Override public void onCrossbowAttackPerformed() { this.setAggressive(false); }

    public static class CompanionMenu extends AbstractContainerMenu {
        /** 界面宽度（与原版玩家背包一致）。 */
        public static final int IMAGE_WIDTH = 176;
        /** 界面高度：照搬参考截图（装备/预览 + 少女物品栏 3×9 + 玩家物品栏 3×9 + 快捷栏）。 */
        public static final int IMAGE_HEIGHT = 251;
        /** 物品栏网格的左起始 X，与原版玩家背包一致。 */
        public static final int LEFT_MARGIN = 8;
        /** 装备槽 X 坐标：前 4 个盔甲在左列(x=8)，后 2 个主手/副手在右上并排(x=98/116)，照搬参考截图。 */
        public static final int[] EQUIP_X = {8, 8, 8, 8, 98, 116};
        /** 装备槽 Y 坐标：前 4 个盔甲竖列(y=8/26/44/62)，后 2 个主手/副手在同一行(y=18)。 */
        public static final int[] EQUIP_Y = {8, 26, 44, 62, 18, 18};
        /** 少女物品栏 3×9 起点 Y。 */
        public static final int BACKPACK_Y = 84;
        public static final int BACKPACK_COLS = 9;
        public static final int BACKPACK_ROWS = 3;
        /** 玩家物品栏起点 Y。 */
        public static final int PLAYER_INV_Y = 143;
        /** 玩家快捷栏起点 Y。 */
        public static final int HOTBAR_Y = 197;

        private final CompanionContainer container;
        /** 菜单里全部槽位的引用，供界面按页签统一开关（非背包页需要隐藏并禁用全部槽位）。 */
        private final List<ActivatableSlot> allSlots = new ArrayList<>();

        public CompanionMenu(int id, Inventory playerInventory, ZombieGirl entity) {
            super(EndboundEmber.COMPANION_MENU.get(), id);
            this.container = new CompanionContainer(entity);
            EquipmentContainer equipmentContainer = new EquipmentContainer(entity);
            // 装备栏：独立容器，避免整理模组把装备槽和少女储物格混在一起排序
            for (int i = 0; i < 6; i++) registerSlot(new EquipmentSlotSlot(equipmentContainer, i, EQUIP_X[i], EQUIP_Y[i]));
            // 少女物品栏：3 行 × 9 列，照搬玩家主物品栏排布
            for (int i = 0; i < BACKPACK_ROWS * BACKPACK_COLS; i++) {
                registerSlot(new ActivatableSlot(container, i,
                        LEFT_MARGIN + (i % BACKPACK_COLS) * 18, BACKPACK_Y + (i / BACKPACK_COLS) * 18));
            }
            // 玩家物品栏 3 行
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    registerSlot(new ActivatableSlot(playerInventory, col + row * 9 + 9,
                            LEFT_MARGIN + col * 18, PLAYER_INV_Y + row * 18));
                }
            }
            // 玩家快捷栏
            for (int col = 0; col < 9; col++) {
                registerSlot(new ActivatableSlot(playerInventory, col, LEFT_MARGIN + col * 18, HOTBAR_Y));
            }
        }

        /** 添加槽位并记录，方便之后按页签切换是否激活。 */
        private void registerSlot(ActivatableSlot slot) {
            this.addSlot(slot);
            this.allSlots.add(slot);
        }

        /**
         * 切换全部槽位是否激活。1.21.1 的 AbstractContainerScreen 在渲染、hover 判定和点击查找时
         * 都会检查 {@link Slot#isActive()}，因此非“背包”页把槽位设为未激活即可隐藏并禁止操作。
         */
        public void setSlotsActive(boolean active) {
            for (ActivatableSlot slot : this.allSlots) {
                slot.setSlotActive(active);
            }
        }
        public CompanionMenu(int id, Inventory playerInventory, int entityId) {
            this(id, playerInventory, (ZombieGirl) playerInventory.player.level().getEntity(entityId));
        }
        /** 客户端 Screen 渲染活体预览用，返回本菜单绑定的少女实体。 */
        public ZombieGirl getEntity() { return container.entity; }
        @Override public boolean stillValid(Player player) { return container.entity.distanceToSqr(player) < 64.0D; }

        public static final int TOGGLE_HAND_CRANK = 0;

        @Override
        public boolean clickMenuButton(Player player, int button) {
            ZombieGirl girl = this.getEntity();
            if (button != TOGGLE_HAND_CRANK || !(player instanceof ServerPlayer owner)
                    || !girl.isAlive() || !girl.isOwnedBy(owner) || !this.stillValid(owner)
                    || owner.isSpectator() || !net.neoforged.fml.ModList.get().isLoaded("create")) return false;
            girl.handCrankWork.toggle(owner);
            return true;
        }
        @Override public void clicked(int slot, int button, ClickType type, Player player) {
            long before = container.entity.getCompanionInventoryRevision();
            super.clicked(slot, button, type, player);
            if (before != container.entity.getCompanionInventoryRevision()) {
                L2SonnetHooks.refreshCompanionEquipment(container.entity);
            }
        }
        @Override public ItemStack quickMoveStack(Player player, int index) {
            Slot source = this.slots.get(index);
            if (!source.hasItem()) return ItemStack.EMPTY;
            ItemStack original = source.getItem().copy();
            ItemStack moving = source.getItem();
            if (index < 33) {
                if (!moveItemStackTo(moving, 33, this.slots.size(), true)) return ItemStack.EMPTY;
            } else {
                boolean moved = false;
                for (int equipmentIndex = 0; equipmentIndex < 6; equipmentIndex++) {
                    Slot equipment = this.slots.get(equipmentIndex);
                    int before = moving.getCount();
                    if (!equipment.hasItem() && equipment.mayPlace(moving) && equipment.safeInsert(moving).getCount() != before) {
                        moved = true;
                        break;
                    }
                }
                if (!moved && !moveItemStackTo(moving, 6, 33, false)) return ItemStack.EMPTY;
            }
            if (moving.getCount() == original.getCount()) return ItemStack.EMPTY;
            if (moving.isEmpty()) source.set(ItemStack.EMPTY); else source.setChanged();
            return original;
        }
    }

    /**
     * 可动态开关的槽位基类。少女背包界面有“背包/跟随/配置”三个页签，
     * 只有背包页需要显示并允许操作槽位，其余页通过覆写 isActive() 把它们整体隐藏并禁用。
     */
    private static class ActivatableSlot extends Slot {
        private boolean slotActive = true;
        ActivatableSlot(Container container, int slot, int x, int y) { super(container, slot, x, y); }
        @Override public boolean isActive() { return this.slotActive; }
        void setSlotActive(boolean active) { this.slotActive = active; }
    }

    private static final class EquipmentSlotSlot extends ActivatableSlot {
        private final EquipmentContainer container;
        private final int equipmentIndex;
        EquipmentSlotSlot(EquipmentContainer container, int index, int x, int y) { super(container, index, x, y); this.container = container; this.equipmentIndex = index; }
        @Override public int getSlotIndex() { return EquipmentContainer.slotIndex(equipmentIndex); }
        @Override public boolean mayPlace(ItemStack stack) { return container.entity.isAllowedEquipment(equipmentIndex, stack); }
        @Override public com.mojang.datafixers.util.Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
            ResourceLocation icon = switch (equipmentIndex) {
                case 0 -> ResourceLocation.fromNamespaceAndPath("minecraft", "item/empty_armor_slot_helmet");
                case 1 -> ResourceLocation.fromNamespaceAndPath("minecraft", "item/empty_armor_slot_chestplate");
                case 2 -> ResourceLocation.fromNamespaceAndPath("minecraft", "item/empty_armor_slot_leggings");
                case 3 -> ResourceLocation.fromNamespaceAndPath("minecraft", "item/empty_armor_slot_boots");
                case 4 -> ResourceLocation.fromNamespaceAndPath("minecraft", "item/empty_slot_sword");
                default -> ResourceLocation.fromNamespaceAndPath("minecraft", "item/empty_armor_slot_shield");
            };
            return com.mojang.datafixers.util.Pair.of(InventoryMenu.BLOCK_ATLAS, icon);
        }
        @Override public int getMaxStackSize() { return 1; }
    }

    private static final class CompanionContainer implements net.minecraft.world.Container {
        private static final int SIZE = 27;
        private final ZombieGirl entity;
        CompanionContainer(ZombieGirl entity) { this.entity = entity; }
        @Override public ItemStack getItem(int slot) {
            if (slot < 0 || slot >= SIZE) return ItemStack.EMPTY;
            return entity.companionInventory.getStackInSlot(slot);
        }
        @Override public void setItem(int slot, ItemStack stack) {
            if (slot < 0 || slot >= SIZE) return;
            entity.companionInventory.setStackInSlot(slot, stack);
        }
        @Override public int getContainerSize() { return SIZE; }
        @Override public boolean isEmpty() { for (int i = 0; i < SIZE; i++) if (!getItem(i).isEmpty()) return false; return true; }
        @Override public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty()) return ItemStack.EMPTY;
            ItemStack result = current.split(amount);
            if (current.isEmpty()) entity.companionInventory.setStackInSlot(slot, ItemStack.EMPTY);
            return result;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) { ItemStack result = getItem(slot).copy(); setItem(slot, ItemStack.EMPTY); return result; }
        @Override public void setChanged() { entity.companionInventoryRevision++; }
        @Override public boolean stillValid(Player player) { return entity.isAlive(); }
        @Override public void clearContent() { for (int i = 0; i < SIZE; i++) setItem(i, ItemStack.EMPTY); }
    }

    /**
     * 装备槽容器：继承原版玩家物品栏类型，并把槽位索引放在玩家物品栏范围之外，
     * 让 Inventory Profiles Next 等整理模组跳过装备槽，只整理少女储物格与玩家背包。
     */
    private static final class EquipmentContainer extends Inventory {
        private static final int SIZE = 6;
        private static final int SORT_MOD_SLOT_INDEX_BASE = 100;
        private final ZombieGirl entity;
        EquipmentContainer(ZombieGirl entity) { super(null); this.entity = entity; }
        @Override public ItemStack getItem(int slot) {
            if (slot < 0 || slot >= SIZE) return ItemStack.EMPTY;
            return entity.getItemBySlot(equipmentSlot(slot));
        }
        @Override public void setItem(int slot, ItemStack stack) {
            if (slot < 0 || slot >= SIZE) return;
            entity.setItemSlot(equipmentSlot(slot), stack);
        }
        @Override public int getContainerSize() { return SIZE; }
        @Override public boolean isEmpty() { for (int i = 0; i < SIZE; i++) if (!getItem(i).isEmpty()) return false; return true; }
        @Override public ItemStack removeItem(int slot, int amount) {
            ItemStack current = getItem(slot);
            if (current.isEmpty()) return ItemStack.EMPTY;
            ItemStack result = current.split(amount);
            entity.setItemSlot(equipmentSlot(slot), current);
            return result;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) { ItemStack result = getItem(slot).copy(); setItem(slot, ItemStack.EMPTY); return result; }
        @Override public int getMaxStackSize() { return 1; }
        @Override public void setChanged() { entity.companionInventoryRevision++; }
        @Override public boolean stillValid(Player player) { return entity.isAlive(); }
        @Override public void clearContent() { for (int i = 0; i < SIZE; i++) setItem(i, ItemStack.EMPTY); }
        private static int slotIndex(int equipmentIndex) { return SORT_MOD_SLOT_INDEX_BASE + equipmentIndex; }
        private static EquipmentSlot equipmentSlot(int index) { return switch (index) { case 0 -> EquipmentSlot.HEAD; case 1 -> EquipmentSlot.CHEST; case 2 -> EquipmentSlot.LEGS; case 3 -> EquipmentSlot.FEET; case 4 -> EquipmentSlot.MAINHAND; default -> EquipmentSlot.OFFHAND; }; }
    }

    private static boolean isDangerous(BlockPos pos, net.minecraft.world.level.Level level) {
        var state = level.getBlockState(pos);
        return state.is(Blocks.LAVA) || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)
                || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(BlockTags.FIRE)
                || state.is(Blocks.CACTUS) || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE);
    }

    protected static final class SafeRandomStrollGoal extends net.minecraft.world.entity.ai.goal.RandomStrollGoal {
        SafeRandomStrollGoal(ZombieGirl mob, double speed) { super(mob, speed); }

        @Override
        @Nullable
        protected Vec3 getPosition() {
            for (int attempt = 0; attempt < 8; attempt++) {
                Vec3 candidate = super.getPosition();
                if (candidate != null && isSafeGroundDestination(BlockPos.containing(candidate), mob.level())) {
                    return candidate;
                }
            }
            return null;
        }
    }

    private static final class WildWanderGoal extends Goal {
        private final ZombieGirl mob;
        private int cooldown;
        WildWanderGoal(ZombieGirl mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }
        @Override public boolean canUse() {
            if (mob.isTamed() || mob.getTarget() != null || mob.isAggressive()) return false;
            return --cooldown <= 0;
        }
        @Override public boolean canContinueToUse() {
            return !mob.isTamed() && mob.getTarget() == null && !mob.isAggressive()
                    && mob.getNavigation().isInProgress();
        }
        @Override public void start() {
            cooldown = 40 + mob.getRandom().nextInt(80);
            for (int i = 0; i < 12; i++) {
                double x = mob.getX() + (mob.getRandom().nextDouble() - 0.5D) * 16.0D;
                double z = mob.getZ() + (mob.getRandom().nextDouble() - 0.5D) * 16.0D;
                BlockPos pos = BlockPos.containing(x, mob.getY(), z);
                if (isSafeGroundDestination(pos, mob.level())
                        && mob.getNavigation().moveTo(x, pos.getY(), z, 1.0D)) return;
            }
        }
        @Override public void tick() {
            if (!mob.getNavigation().isInProgress()) stop();
        }
        @Override public void stop() { mob.getNavigation().stop(); }
    }

    private static final class LowHealthEscapeGoal extends Goal {
        private final ZombieGirl mob;
        private Path path;
        private long nextEscapeTime;
        private long escapeDeadline;
        LowHealthEscapeGoal(ZombieGirl mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }
        private boolean shouldEscape() {
            LivingEntity attacker = mob.getLastHurtByMob();
            return attacker != null && attacker.isAlive() && !(attacker instanceof Player)
                    && mob.getHealth() <= mob.getMaxHealth() * 0.35F
                    && mob.tickCount - mob.getLastHurtByMobTimestamp() <= 100
                    && mob.distanceToSqr(attacker) <= 100.0D && mob.getSensing().hasLineOfSight(attacker);
        }
        @Override public boolean canUse() {
            if (mob.level().getGameTime() < nextEscapeTime || !shouldEscape()) return false;
            nextEscapeTime = mob.level().getGameTime() + 40L;
            LivingEntity attacker = mob.getLastHurtByMob();
            for (int attempt = 0; attempt < 3; attempt++) {
                Vec3 destination = DefaultRandomPos.getPosAway(mob, 10, 4, attacker.position());
                if (destination == null || !isSafeGroundDestination(BlockPos.containing(destination), mob.level())
                        || destination.distanceToSqr(attacker.position()) <= mob.distanceToSqr(attacker)) continue;
                path = mob.getNavigation().createPath(BlockPos.containing(destination), 0);
                if (path != null && path.canReach()) return true;
            }
            return false;
        }
        @Override public boolean canContinueToUse() {
            return shouldEscape() && mob.level().getGameTime() < escapeDeadline && mob.getNavigation().isInProgress();
        }
        @Override public void start() {
            escapeDeadline = mob.level().getGameTime() + 60L;
            nextEscapeTime = mob.level().getGameTime() + 100L;
            mob.getNavigation().stop();
            mob.getNavigation().moveTo(path, 1.35D);
        }
        @Override public void tick() {
            LivingEntity attacker = mob.getLastHurtByMob();
            if (attacker != null) mob.getLookControl().setLookAt(attacker, 30.0F, 30.0F);
        }
        @Override public void stop() {
            path = null;
            mob.getNavigation().stop();
        }
    }

    protected static final class ArrowRecoveryGoal extends Goal {
        private final ZombieGirl mob;
        private AbstractArrow arrow;
        private Path path;
        private long nextSearchTime;
        private long recoveryDeadline;
        protected ArrowRecoveryGoal(ZombieGirl mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }
        @Override public boolean canUse() {
            // 换剑后弓收在背包里，仍允许去回收射出的箭，捡回后由 fallback 逻辑换回弓
            ItemStack bow = mob.findRangedWeaponForAmmo();
            if (!(bow.getItem() instanceof BowItem) || mob.hasUsableRangedWeapon()
                    || mob.getTarget() == null || !mob.getTarget().isAlive()
                    || mob.level().getGameTime() < nextSearchTime) return false;
            nextSearchTime = mob.level().getGameTime() + 100L;
            this.arrow = mob.level().getEntitiesOfClass(AbstractArrow.class,
                    mob.getBoundingBox().inflate(16.0D), candidate -> candidate.isAlive() && !candidate.isPickable()
                            && candidate.getOwner() == mob && candidate.tickCount > 20
                            && candidate.pickup == AbstractArrow.Pickup.ALLOWED
                            && (bow.getItem() instanceof com.emberstar.endbounember.item.DawnBreakBowItem
                                    ? candidate instanceof DawnArrowEntity : candidate instanceof Arrow)
                            && !candidate.isInWater()).stream()
                    .min((first, second) -> Double.compare(mob.distanceToSqr(first), mob.distanceToSqr(second)))
                    .orElse(null);
            if (arrow == null) return false;
            path = mob.getNavigation().createPath(arrow, 0);
            return path != null && path.canReach();
        }
        @Override public void start() {
            recoveryDeadline = mob.level().getGameTime() + 60L;
            mob.getNavigation().stop();
            mob.getNavigation().moveTo(path, 1.2D);
        }
        @Override public boolean canContinueToUse() {
            return arrow != null && arrow.isAlive() && mob.findRangedWeaponForAmmo().getItem() instanceof BowItem
                    && !mob.hasUsableRangedWeapon() && mob.getTarget() != null && mob.getTarget().isAlive()
                    && mob.level().getGameTime() < recoveryDeadline
                    && (mob.getNavigation().isInProgress() || mob.distanceToSqr(arrow) <= 2.25D);
        }
        @Override public void tick() {
            mob.getLookControl().setLookAt(arrow, 30.0F, 30.0F);
            if (mob.distanceToSqr(arrow) <= 2.25D) {
                ItemStack recovered = arrow.getPickupItemStackOrigin().copyWithCount(1);
                arrow.discard();
                mob.addArrowToCompanionInventory(recovered);
                arrow = null;
            }
        }
        @Override public void stop() {
            arrow = null;
            path = null;
            mob.getNavigation().stop();
        }
    }

    /**
     * 主动捡拾地上的弹药：弓弩对应箭矢/药水箭/光灵箭，枪械对应匹配的子弹与弹药箱。
     * 战斗中弹药用尽时优先去捡；空闲时储备低于初始量也会补齐。
     */
    protected static final class AmmoPickupGoal extends Goal {
        private final ZombieGirl mob;
        private ItemEntity item;
        private Path path;
        private long nextSearchTime;
        private long pickupDeadline;

        protected AmmoPickupGoal(ZombieGirl mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        /** 是否需要补充弹药：弹药用尽随时需要；战斗中有弹药先专注战斗；空闲且储备不足初始量时补齐。 */
        private boolean wantsAmmo(ItemStack weapon) {
            if (weapon.isEmpty()) return false;
            if (!mob.hasUsableAmmoFor(weapon)) return true;
            LivingEntity target = mob.getTarget();
            if (target != null && target.isAlive()) return false;
            return mob.countUsableAmmo(weapon) < mob.ammoReserveTarget(weapon);
        }

        @Override public boolean canUse() {
            if (mob.isOrderedToSit() || mob.isSleeping() || mob.isPassenger() || mob.hasHandCrankJob()) return false;
            if (mob.level().getGameTime() < nextSearchTime) return false;
            ItemStack weapon = mob.findRangedWeaponForAmmo();
            if (!wantsAmmo(weapon)) return false;
            nextSearchTime = mob.level().getGameTime() + 40L;
            this.item = mob.level().getEntitiesOfClass(ItemEntity.class,
                    mob.getBoundingBox().inflate(16.0D),
                    candidate -> candidate.isAlive() && !candidate.hasPickUpDelay()
                            && mob.canAcceptAmmoItem(candidate.getItem())
                            && mob.isAmmoUsableByWeapon(weapon, candidate.getItem())).stream()
                    .min((first, second) -> Double.compare(mob.distanceToSqr(first), mob.distanceToSqr(second)))
                    .orElse(null);
            if (item == null) return false;
            path = mob.getNavigation().createPath(item, 0);
            return path != null && path.canReach();
        }

        @Override public void start() {
            pickupDeadline = mob.level().getGameTime() + 100L;
            mob.getNavigation().stop();
            mob.getNavigation().moveTo(path, 1.2D);
        }

        @Override public boolean canContinueToUse() {
            if (item == null || !item.isAlive()) return false;
            ItemStack weapon = mob.findRangedWeaponForAmmo();
            if (!wantsAmmo(weapon) || mob.level().getGameTime() >= pickupDeadline) return false;
            return mob.getNavigation().isInProgress() || mob.distanceToSqr(item) <= 2.25D;
        }

        @Override public void tick() {
            if (item == null) return;
            mob.getLookControl().setLookAt(item, 30.0F, 30.0F);
            if (mob.distanceToSqr(item) <= 2.25D) {
                mob.pickUpAmmoItem(item);
                if (!item.isAlive() || !mob.canAcceptAmmoItem(item.getItem())) item = null;
            }
        }

        @Override public void stop() {
            item = null;
            path = null;
            mob.getNavigation().stop();
        }
    }

    /** 所有攻击共用节流追击；结束的路径必须清掉，防止原版复用同节点路径的完成索引。 */
    private static final class CombatPursuit {
        private final ZombieGirl mob;
        private LivingEntity target;
        private Vec3 lastTargetPosition;
        private Vec3 lastMovementPosition;
        private long lastMovementTime;
        private long nextPathTime;

        CombatPursuit(ZombieGirl mob) { this.mob = mob; }

        void reset() {
            target = null;
            nextPathTime = 0L;
        }

        void tick(LivingEntity target, double speed) {
            long now = mob.level().getGameTime();
            boolean targetChanged = this.target != target;
            if (targetChanged) {
                this.target = target;
                lastTargetPosition = target.position();
                lastMovementPosition = mob.position();
                lastMovementTime = now;
                nextPathTime = 0L;
            }
            if (mob.position().distanceToSqr(lastMovementPosition) >= 0.25D) {
                lastMovementPosition = mob.position();
                lastMovementTime = now;
            }
            if (now < nextPathTime) return;
            nextPathTime = now + 20L;
            PathNavigation navigation = mob.getNavigation();
            if (!targetChanged && navigation.isInProgress() && target.position().distanceToSqr(lastTargetPosition) < 1.0D
                    && now - lastMovementTime < 40L) return;
            navigation.stop();
            Path path = navigation.createPath(target, 0);
            navigation.moveTo(path, speed);
            lastTargetPosition = target.position();
        }
    }

    /**
     * 持有武器时的近战触及距离：钻石/下界合金级 7 格，其余近战武器（铁/金/石/木剑、斧、三叉戟）5 格，
     * 非武器与空手沿用原版触及。触及按三维距离判定，因此持武器时对头顶数格内的目标同样有效（对空）。
     */
    static double weaponReachSqr(ItemStack weapon, LivingEntity target, double vanillaReachSqr) {
        if (weapon.isEmpty()) return vanillaReachSqr;
        boolean meleeWeapon = weapon.is(ItemTags.SWORDS) || weapon.getItem() instanceof AxeItem
                || weapon.getItem() instanceof TridentItem;
        if (!meleeWeapon) return vanillaReachSqr;
        double reach = weapon.is(Items.DIAMOND_SWORD) || weapon.is(Items.DIAMOND_AXE)
                || weapon.is(Items.NETHERITE_SWORD) || weapon.is(Items.NETHERITE_AXE) ? 7.0D : 5.0D;
        return reach * reach + target.getBbWidth();
    }

    /** 有弹药时使用远程攻击；弹药耗尽则追击近战，保留武器触及与世界时间攻击冷却。 */
    static final class ConditionalMeleeAttackGoal extends MeleeAttackGoal {
        private final ZombieGirl mob;
        private final CombatPursuit pursuit;
        private long lastAttackTime = Long.MIN_VALUE;
        ConditionalMeleeAttackGoal(ZombieGirl mob) {
            super(mob, 1.2D, true);
            this.mob = mob;
            this.pursuit = new CombatPursuit(mob);
        }
        @Override public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return !mob.hasUsableRangedWeapon() && target != null && target.isAlive();
        }
        @Override public boolean canContinueToUse() {
            return !mob.hasUsableRangedWeapon() && super.canContinueToUse();
        }
        @Override public void start() {
            super.start();
            pursuit.reset();
        }
        @Override public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null) return;
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (mob.isInAttackPosition(target)) {
                mob.getNavigation().stop();
                pursuit.reset();
            } else {
                pursuit.tick(target, 1.2D);
            }
            checkAndPerformAttack(target);
        }
        @Override public void stop() {
            super.stop();
            pursuit.reset();
        }

        @Override
        protected void resetAttackCooldown() {
            super.resetAttackCooldown();
            lastAttackTime = mob.level().getGameTime();
        }

        @Override
        protected boolean isTimeToAttack() {
            return lastAttackTime == Long.MIN_VALUE || mob.level().getGameTime() >= lastAttackTime + getAttackInterval();
        }

        @Override
        protected int getAttackInterval() {
            // 原版僵尸没有攻速属性，且近战 Goal 固定冷却 20 tick；直接缩短实际冷却使光环 +250% 生效。
            return this.adjustedTickDelay(StardustWitchHaloEvents.wearingStardustHalo(mob) ? 6 : 20);
        }

        @Override
        protected boolean canPerformAttack(LivingEntity entity) {
            if (!this.isTimeToAttack() || !this.mob.getSensing().hasLineOfSight(entity)) return false;
            // 空手或非近战武器时沿用原版触及；持近战武器时按 5~7 格触及判定（三维距离，支持对空）
            return this.mob.isWithinMeleeAttackRange(entity)
                    || this.mob.distanceToSqr(entity) <= weaponReachSqr(this.mob.getWeaponForCombat(), entity, 0.0D);
        }
    }

    protected static final class RangedThreatEscapeGoal extends Goal {
        private final ZombieGirl mob;
        private Path path;
        private long nextEscapeTime;
        private long escapeDeadline;
        protected RangedThreatEscapeGoal(ZombieGirl mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }
        private boolean shouldEscape(double rangeSqr) {
            ItemStack weapon = mob.getWeaponForCombat();
            LivingEntity attacker = mob.getLastHurtByMob();
            return (weapon.getItem() instanceof BowItem || weapon.is(Items.CROSSBOW)) && mob.hasUsableRangedWeapon()
                    && attacker != null && attacker.isAlive() && !(attacker instanceof Player)
                    && mob.tickCount - mob.getLastHurtByMobTimestamp() <= 60
                    && mob.distanceToSqr(attacker) <= rangeSqr && mob.getSensing().hasLineOfSight(attacker)
                    && mob.getTarget() != null && mob.getTarget().isAlive();
        }
        @Override public boolean canUse() {
            if (mob.level().getGameTime() < nextEscapeTime || !shouldEscape(36.0D)) return false;
            nextEscapeTime = mob.level().getGameTime() + 40L;
            LivingEntity attacker = mob.getLastHurtByMob();
            for (int attempt = 0; attempt < 3; attempt++) {
                Vec3 destination = DefaultRandomPos.getPosAway(mob, 8, 4, attacker.position());
                if (destination == null || !isSafeGroundDestination(BlockPos.containing(destination), mob.level())
                        || destination.distanceToSqr(attacker.position()) <= mob.distanceToSqr(attacker)) continue;
                path = mob.getNavigation().createPath(BlockPos.containing(destination), 0);
                if (path != null && path.canReach()) return true;
            }
            return false;
        }
        @Override public boolean canContinueToUse() {
            return shouldEscape(64.0D) && mob.level().getGameTime() < escapeDeadline
                    && mob.getNavigation().isInProgress();
        }
        @Override public void start() {
            mob.setAggressive(false);
            escapeDeadline = mob.level().getGameTime() + 40L;
            nextEscapeTime = mob.level().getGameTime() + 80L;
            mob.getNavigation().stop();
            mob.getNavigation().moveTo(path, 1.25D);
        }
        @Override public void tick() {
            LivingEntity attacker = mob.getLastHurtByMob();
            if (attacker != null) mob.getLookControl().setLookAt(attacker, 30.0F, 30.0F);
        }
        @Override public void stop() {
            path = null;
            mob.getNavigation().stop();
        }
    }

    protected static final class GunAttackGoal extends Goal {
        private final ZombieGirl mob;
        private final CombatPursuit pursuit;
        private int cooldown;

        GunAttackGoal(ZombieGirl mob) {
            this.mob = mob;
            this.pursuit = new CombatPursuit(mob);
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return target != null && target.isAlive() && !mob.isSleeping()
                    && TaczCompat.isGun(mob.getMainHandItem()) && mob.hasUsableRangedWeapon();
        }

        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null || !TaczCompat.isGun(mob.getMainHandItem())) return;
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (cooldown > 0) cooldown--;
            if (!mob.isInAttackPosition(target)) {
                TaczCompat.stopAim(mob);
                pursuit.tick(target, 1.2D);
                return;
            }
            mob.getNavigation().stop();
            pursuit.reset();
            if (cooldown == 0) cooldown = TaczCompat.attack(mob, target);
        }

        @Override public void stop() {
            TaczCompat.stopAim(mob);
            pursuit.reset();
            mob.getNavigation().stop();
            cooldown = 0;
        }
    }

    protected static final class StationaryBowAttackGoal extends Goal {
        private final ZombieGirl mob;
        private final CombatPursuit pursuit;
        private int attackCooldown;
        protected StationaryBowAttackGoal(ZombieGirl mob) {
            this.mob = mob;
            this.pursuit = new CombatPursuit(mob);
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }
        private boolean valid() {
            return mob.getWeaponForCombat().getItem() instanceof BowItem && mob.hasUsableRangedWeapon()
                    && mob.getTarget() != null && mob.getTarget().isAlive();
        }
        @Override public boolean canUse() { return valid(); }
        @Override public boolean canContinueToUse() { return valid(); }
        @Override public void start() { attackCooldown = 0; pursuit.reset(); }
        @Override public boolean requiresUpdateEveryTick() {
            return mob.getWeaponForCombat().getItem() instanceof com.emberstar.endbounember.item.DawnBreakBowItem;
        }
        @Override public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null) return;
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (attackCooldown > 0) attackCooldown--;
            if (!mob.isInAttackPosition(target)) {
                if (mob.getUseItem().getItem() instanceof com.emberstar.endbounember.item.DawnBreakBowItem) {
                    mob.stopUsingItem();
                }
                pursuit.tick(target, 1.2D);
                return;
            }
            mob.getNavigation().stop();
            pursuit.reset();
            if (mob.getWeaponForCombat().getItem() instanceof com.emberstar.endbounember.item.DawnBreakBowItem) {
                if (!mob.isUsingItem()) {
                    mob.startUsingItem(InteractionHand.MAIN_HAND);
                } else if (mob.getTicksUsingItem() >= com.emberstar.endbounember.item.DawnBreakBowItem.FULL_DRAW_TICKS) {
                    mob.performRangedAttack(target, 1.0F);
                    mob.stopUsingItem();
                }
            } else if (attackCooldown <= 0) {
                mob.performRangedAttack(target, 1.0F);
                attackCooldown = 20;
            }
        }
        @Override public void stop() {
            if (mob.getUseItem().getItem() instanceof com.emberstar.endbounember.item.DawnBreakBowItem) {
                mob.stopUsingItem();
            }
            pursuit.reset();
            mob.getNavigation().stop();
        }
    }

    protected static final class StationaryCrossbowAttackGoal extends Goal {
        private final ZombieGirl mob;
        private final CombatPursuit pursuit;
        private int attackCooldown;
        protected StationaryCrossbowAttackGoal(ZombieGirl mob) {
            this.mob = mob;
            this.pursuit = new CombatPursuit(mob);
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }
        private boolean valid() {
            return mob.getWeaponForCombat().getItem() instanceof CrossbowItem && mob.hasUsableRangedWeapon()
                    && mob.getTarget() != null && mob.getTarget().isAlive();
        }
        @Override public boolean canUse() { return valid(); }
        @Override public boolean canContinueToUse() { return valid(); }
        @Override public void start() { attackCooldown = 0; pursuit.reset(); }
        @Override public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null) return;
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            boolean attackPosition = mob.isInAttackPosition(target);
            if (attackPosition) {
                mob.getNavigation().stop();
                pursuit.reset();
            } else {
                pursuit.tick(target, 1.2D);
            }
            ItemStack crossbow = mob.getWeaponForCombat();
            if (CrossbowItem.isCharged(crossbow)) {
                mob.setAggressive(false);
                if (attackCooldown > 0) attackCooldown--;
                if (attackCooldown <= 0 && attackPosition) {
                    mob.performCrossbowAttack(target, 1.0F);
                    attackCooldown = 40;
                }
                return;
            }
            if (mob.isUsingItem()) {
                // 遮挡时保留蓄力并追击，蓄满后主动释放完成装填。
                if (mob.getTicksUsingItem() >= CrossbowItem.getChargeDuration(mob.getUseItem(), mob)) {
                    mob.releaseUsingItem();
                    attackCooldown = 10;
                }
                return;
            }
            if (!attackPosition) return;
            mob.setAggressive(true);
            mob.startUsingItem(InteractionHand.MAIN_HAND);
        }
        @Override public void stop() {
            pursuit.reset();
            mob.getNavigation().stop();
            mob.stopUsingItem();
            mob.setAggressive(false);
        }
    }

    protected static final class TridentAttackGoal extends Goal {
        private final ZombieGirl mob;
        private final CombatPursuit pursuit;
        protected TridentAttackGoal(ZombieGirl mob) {
            this.mob = mob;
            this.pursuit = new CombatPursuit(mob);
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }
        @Override public boolean canUse() {
            return mob.isWieldingTrident() && mob.getTarget() != null && mob.getTarget().isAlive();
        }
        @Override public boolean canContinueToUse() { return canUse(); }
        @Override public void start() { pursuit.reset(); mob.tridentCooldown = 10; }
        @Override public void stop() {
            pursuit.reset();
            mob.getNavigation().stop();
            mob.stopUsingItem();
            mob.setAggressive(false);
            mob.tridentCooldown = 0;
        }
        @Override public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null) return;
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (!mob.isInAttackPosition(target)) {
                mob.stopUsingItem();
                mob.setAggressive(false);
                pursuit.tick(target, 1.2D);
                return;
            }
            mob.getNavigation().stop();
            pursuit.reset();
            if (!mob.isUsingItem()) {
                mob.setAggressive(true);
                mob.startUsingItem(InteractionHand.MAIN_HAND);
            }
            if (--mob.tridentCooldown <= 0) {
                mob.performRangedAttack(target, 1.0F);
                mob.tridentCooldown = 40;
            }
        }
    }

    public void setCampGuardCenter(BlockPos center) {
        this.campGuardCenter = center == null ? null : center.immutable();
    }

    public boolean isCampGuard() {
        return this.campGuardCenter != null;
    }

    public boolean isInsideCampGuardRange(net.minecraft.world.entity.Entity entity) {
        return this.campGuardCenter != null
                && entity.distanceToSqr(this.campGuardCenter.getX() + 0.5D, entity.getY(),
                        this.campGuardCenter.getZ() + 0.5D) <= CAMP_GUARD_RADIUS * CAMP_GUARD_RADIUS;
    }

    public static boolean isHated(EntityType<?> type) { return type.is(ModTags.EntityTypes.ZOMBIE_GIRL_ENEMIES); }
}
