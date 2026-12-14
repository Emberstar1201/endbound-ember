package com.emberstar.endbounember.enchantment;

import java.util.Optional;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.TrinketEffects;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.AnahitaSonnet;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.network.EternalSparkMarkPayload;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.SweepAttackEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 武器附魔效果：晨映之花、希望之花与星火不灭；强化人权剑的固有技能在物品类中判定。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class FreeWillEnchantments {
    /** 晨映之花：剑气额外 +250%。 */
    public static final ResourceKey<Enchantment> DAWN_BLOOM = key("dawn_bloom");
    /** 希望之花：低血量增伤、提升抗性、免疫一次即死。 */
    public static final ResourceKey<Enchantment> HOPE_BLOOM = key("hope_bloom");
    /** 星火不灭：首击施加持久标记，所有者后续命中追加最大生命值比例的虚空伤害。 */
    public static final ResourceKey<Enchantment> ETERNAL_SPARK = key("eternal_spark");

    /** 停滞穿透：命中时直接削弱任意生物的受击无敌帧，任意武器可附 */
    public static final ResourceKey<Enchantment> STAGNATION_PIERCE = key("stagnation_pierce");
    /** 等级剥削：仅安装 L2 Hostility 时注册的五级武器附魔。 */
    public static final ResourceKey<Enchantment> LEVEL_EXPLOITATION = key("level_exploitation");

    /** 停滞穿透：每级把目标无敌帧压低的比率。 */
    private static final float STAGNATION_INVULN_REDUCTION_PER_LEVEL = 0.2F;
    /** 停滞穿透：无敌帧基准值（原版默认 20 tick）与下限（tick）。 */
    private static final int BASE_INVULNERABLE_TICKS = 20;
    private static final int MIN_INVULNERABLE_TICKS = 2;

    /** 蓝火剑气使用的伤害类型（已在 bypasses_armor 标签中，无视护甲）。 */
    public static final ResourceKey<DamageType> BLUE_FLAME = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "blue_flame"));
    /** 白火（晨光）剑气使用的伤害类型，正常结算护甲。 */
    public static final ResourceKey<DamageType> FREE_WILL_LIGHT = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "free_will_light"));
    /** 星火不灭追加的虚空伤害，无视护甲、保护附魔与抗性。 */
    public static final ResourceKey<DamageType> VOID_SPARK = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "void_spark"));

    /** 晨映之花生效后的剑气倍率（100% + 250%）。 */
    public static final double DAWN_BLOOM_MULTIPLIER = 3.5D;
    /** 蓝火剑气倍率（500%）。 */
    public static final double BLUE_FLAME_MULTIPLIER = 5.0D;
    /** 蓝火剑气必定暴击，按 1.5 倍结算。 */
    public static final double BLUE_CRIT_MULTIPLIER = 1.5D;

    /** 希望之花的低血量判定线。 */
    public static final double HOPE_THRESHOLD = 0.5D;
    /** 希望之花的近战增伤倍率。 */
    public static final double HOPE_DAMAGE_MULTIPLIER = 1.5D;
    /** 抗性提升 II（0 为 I 级）。 */
    public static final int HOPE_RESISTANCE_AMPLIFIER = 1;
    /** 免疫即死的冷却：15 分钟。 */
    public static final int INSTANT_KILL_COOLDOWN_TICKS = 18000;

    /** 星火不灭 1~3 级对应的最大生命值比例，索引 0 不使用。 */
    public static final double[] ETERNAL_SPARK_RATIOS = {0.0D, 0.02D, 0.05D, 0.10D};
    /** 星火不灭的扩散范围与旧动画外环共用半径，垂直方向上下各 7 格。 */
    private static final double SPARK_SPREAD_RADIUS = 7.0D;
    /** 目标持久数据中的标记所有者 UUID 与首次施加时的附魔等级。 */
    private static final String SPARK_OWNER_TAG = "EndboundEmberEternalSparkOwner";
    private static final String SPARK_LEVEL_TAG = "EndboundEmberEternalSparkLevel";
    private static final String SPARK_EXPANSION_TAG = "EndboundEmberEternalSparkExpansion";

    private static final String INSTANT_KILL_COOLDOWN_TAG = "EndboundEmberHopeBloomCooldown";
    private static final int HOPE_RESISTANCE_DURATION = 100;

    private FreeWillEnchantments() {
    }

    private static ResourceKey<Enchantment> key(String name) {
        return ResourceKey.create(Registries.ENCHANTMENT,
                ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, name));
    }

    /** 读取物品上的指定附魔等级（武器看 ENCHANTMENTS，附魔书看 STORED_ENCHANTMENTS）。 */
    public static int levelOf(ItemStack stack, ResourceKey<Enchantment> key) {
        if (stack.isEmpty()) return 0;
        int level = levelIn(stack, DataComponents.ENCHANTMENTS, key);
        if (level > 0) return level;
        return levelIn(stack, DataComponents.STORED_ENCHANTMENTS, key);
    }

    private static int levelIn(ItemStack stack, DataComponentType<ItemEnchantments> type,
            ResourceKey<Enchantment> key) {
        ItemEnchantments enchantments = stack.getOrDefault(type, ItemEnchantments.EMPTY);
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            Optional<ResourceKey<Enchantment>> entryKey = entry.getKey().unwrapKey();
            if (entryKey.isPresent() && entryKey.get().equals(key)) return entry.getIntValue();
        }
        return 0;
    }

    // 实际战斗只认已附着的附魔；附魔书中的存储附魔仅供展示和铁砧转移。
    public static boolean hasDawnBloom(ItemStack stack) {
        return !stack.isEmpty() && levelIn(stack, DataComponents.ENCHANTMENTS, DAWN_BLOOM) > 0;
    }

    public static boolean hasHopeBloom(ItemStack stack) {
        return !stack.isEmpty() && levelIn(stack, DataComponents.ENCHANTMENTS, HOPE_BLOOM) > 0;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        tickHopeBloom(player);
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity wearer) || wearer instanceof Player) return;
        if (wearer.level().isClientSide || !TrinketEffects.isSupportedWearer(wearer)) return;
        tickHopeBloom(wearer);
    }

    /** 希望之花：玩家与受支持同伴共用主手附魔判定，低血量时持续获得抗性提升 II。 */
    private static void tickHopeBloom(LivingEntity wearer) {
        ItemStack weapon = wearer.getMainHandItem();
        boolean lowHealth = wearer.getHealth() <= wearer.getMaxHealth() * HOPE_THRESHOLD;
        if (hasHopeBloom(weapon) && lowHealth && wearer.tickCount % 20 == 0) {
            wearer.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,
                    HOPE_RESISTANCE_DURATION, HOPE_RESISTANCE_AMPLIFIER, true, false, true));
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;

        applyStagnationPierce(event);

        LivingEntity victim = event.getEntity();
        if (victim instanceof Player || TrinketEffects.isSupportedWearer(victim)) {
            handleInstantKillImmunity(event, victim);
        }

        var source = event.getSource();
        if (!(source.getEntity() instanceof LivingEntity attacker)) return;
        if (!(attacker instanceof Player) && !TrinketEffects.isSupportedWearer(attacker)) return;
        if (source.getDirectEntity() != attacker) return;
        // 剑气伤害与虚空追加伤害已经结算完毕，不再参与近战加成
        if (source.is(VOID_SPARK) || source.is(BLUE_FLAME) || source.is(FREE_WILL_LIGHT)
                || source.is(DawnEnchantment.DAMAGE_TYPE)) return;

        ItemStack weapon = attacker.getMainHandItem();
        applyHopeBloom(event, attacker, weapon);
    }

    /** 停滞穿透：命中时直接削弱目标的无敌帧，任意生物通用。 */
    private static void applyStagnationPierce(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)) return;

        int level = EnchantmentHelper.getEnchantmentLevel(
                attacker.level().holderLookup(Registries.ENCHANTMENT).getOrThrow(STAGNATION_PIERCE),
                attacker);
        if (level <= 0) return;

        int reduced = Math.max(MIN_INVULNERABLE_TICKS, Math.round(
                BASE_INVULNERABLE_TICKS * (1.0F - STAGNATION_INVULN_REDUCTION_PER_LEVEL * level)));
        // 本次命中后的无敌帧直接缩短
        event.setInvulnerabilityTicks(reduced);
        // 目标身上残留的无敌帧同样压低，让连击立刻吃满伤害
        LivingEntity target = event.getEntity();
        if (target.invulnerableTime > reduced) target.invulnerableTime = reduced;
    }

    /** 希望之花：玩家与受支持同伴免疫一次即死伤害，冷却 15 分钟。 */
    private static void handleInstantKillImmunity(LivingIncomingDamageEvent event, LivingEntity wearer) {
        if (!event.getSource().is(DamageTypes.GENERIC_KILL)) return;
        ItemStack weapon = wearer.getMainHandItem();
        if (!hasHopeBloom(weapon)) return;

        long gameTime = wearer.level().getGameTime();
        CompoundTag data = wearer.getPersistentData();
        if (data.getLong(INSTANT_KILL_COOLDOWN_TAG) > gameTime) return;

        event.setCanceled(true);
        data.putLong(INSTANT_KILL_COOLDOWN_TAG, gameTime + INSTANT_KILL_COOLDOWN_TICKS);
        int expansion = ProtectionExpansion.levelOf(weapon, ProtectionExpansion.Type.HOPE_BLOOM);
        if (expansion > 0) wearer.heal(2.0F * expansion);
        if (wearer instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("endbound_ember.hope_bloom.saved"), true);
        }
        if (wearer.level() instanceof ServerLevel level) {
            level.playSound(null, wearer.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.PLAYERS, 1.2F, 1.4F);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                    wearer.getX(), wearer.getY(0.8D), wearer.getZ(), 40, 0.6D, 0.8D, 0.6D, 0.25D);
        }
    }

    /**
     * 星火不灭：武器命中先给目标施加头顶标记；此后标记所有者换用任意武器命中，
     * 都会按标记记录的等级追加最大生命值 2%/5%/10% 的虚空伤害。
     * 追加伤害单独结算，因此不会被护甲、保护附魔或抗性削减。
     */
    @SubscribeEvent
    public static void onLivingDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getNewDamage() <= 0.0F) return;
        var source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer attacker)) return;
        // 允许近战直接命中与投掷三叉戟；其余投射物不参与
        Entity direct = source.getDirectEntity();
        if (direct != attacker && !(direct instanceof ThrownTrident)) return;
        // 剑气与虚空追加伤害本身不再触发星火不灭
        if (source.is(VOID_SPARK) || source.is(BLUE_FLAME) || source.is(FREE_WILL_LIGHT)
                || source.is(DawnEnchantment.DAMAGE_TYPE)) return;

        // 直接命中与副手伤害都从伤害源取实际武器，避免只认主手
        ItemStack weapon = source.getWeaponItem();
        if (weapon == null || weapon.isEmpty()) return;

        LivingEntity target = event.getEntity();
        // 圣女星火标记等副作用也必须遵守挑战归属，不能只依赖追加伤害的 hurt 检查。
        if (target instanceof Anahita boss && !boss.canReceiveChallengeDamage(source)) return;
        // 第十四行「人类的赞歌」：只对圣女生效，使用独立的标记与触发规则。
        if (target instanceof Anahita boss && AnahitaSonnet.bossOf(attacker) == boss
                && boss.sonnet().has(14)) {
            handleHymnOfHumanity(boss, attacker, weapon);
            return;
        }
        CompoundTag data = target.getPersistentData();
        if (!data.contains(SPARK_OWNER_TAG)) {
            // 首击：只有实际附着星火不灭的武器才能上标，本击只加标、不追加伤害
            if (isSparkProtectedTarget(target, attacker)) return;
            int enchantLevel = levelIn(weapon, DataComponents.ENCHANTMENTS, ETERNAL_SPARK);
            if (enchantLevel <= 0) return;
            markTarget(target, attacker, enchantLevel,
                    ProtectionExpansion.levelOf(weapon, ProtectionExpansion.Type.ETERNAL_SPARK));
            return;
        }

        if (!target.isAlive()) return;
        // 只认标记所有者；换成未附魔武器也能触发，但不会叠层或改写等级
        if (!data.getUUID(SPARK_OWNER_TAG).equals(attacker.getUUID())) return;

        int index = Math.min(Math.max(1, data.getInt(SPARK_LEVEL_TAG)), ETERNAL_SPARK_RATIOS.length - 1);
        float extra = (float) (target.getMaxHealth() * sparkRatio(index, data.getInt(SPARK_EXPANSION_TAG)));
        if (extra <= 0.0F) return;

        target.hurt(target.level().damageSources().source(VOID_SPARK, attacker), extra);

        if (target.level() instanceof ServerLevel levelObj) {
            spawnEmberFlame(levelObj, target.getX(), target.getY(0.6D), target.getZ(),
                    20, 0.4D, 0.6D, 0.4D, 0.06D);
            levelObj.playSound(null, target.blockPosition(), SoundEvents.BLAZE_SHOOT,
                    SoundSource.PLAYERS, 1.0F, 0.6F);
        }
    }

    /** 服务端查询目标是否带有星火不灭标记；客户端外观由网络包单独同步。 */
    public static boolean hasEternalSparkMark(LivingEntity entity) {
        return entity.getPersistentData().contains(SPARK_OWNER_TAG);
    }

    private static double sparkRatio(int level, int expansion) {
        return ETERNAL_SPARK_RATIOS[level] + 0.005D * expansion;
    }

    private static void markTarget(LivingEntity target, ServerPlayer owner, int level, int expansion) {
        // 附近死亡扩散也走此入口，防止旁人的星火绕过命中检查给圣女上标。
        if (target instanceof Anahita boss && !boss.canReceiveChallengeDamage(
                target.level().damageSources().source(VOID_SPARK, owner))) return;
        CompoundTag data = target.getPersistentData();
        data.putUUID(SPARK_OWNER_TAG, owner.getUUID());
        data.putInt(SPARK_LEVEL_TAG, level);
        data.putInt(SPARK_EXPANSION_TAG, expansion);
        EternalSparkMarkPayload.sync(target);
    }

    /** 圣女战斗结束时清理十四行诗留下的头顶标记。 */
    public static void clearSonnetMark(LivingEntity target) {
        CompoundTag data = target.getPersistentData();
        if (!data.contains(SPARK_OWNER_TAG)) return;
        data.remove(SPARK_OWNER_TAG);
        data.remove(SPARK_LEVEL_TAG);
        data.remove(SPARK_EXPANSION_TAG);
        EternalSparkMarkPayload.sync(target);
    }

    /**
     * 第十四行「人类的赞歌」：视为星火不灭 II（5% 最大生命），武器自带更高等级时采用武器等级。
     * 星火伤害无视圣女减伤；第一次触发改为直接扣减生命上限，之后才是正常的虚空伤害。
     */
    private static void handleHymnOfHumanity(Anahita boss, ServerPlayer attacker, ItemStack weapon) {
        var sparkSource = boss.level().damageSources().source(VOID_SPARK, attacker);
        if (!boss.canReceiveChallengeDamage(sparkSource)) return;
        var sonnet = boss.sonnet();
        int weaponLevel = levelIn(weapon, DataComponents.ENCHANTMENTS, ETERNAL_SPARK);
        int level = Math.min(3, Math.max(2, weaponLevel));
        if (!sonnet.isSparkMarked()) {
            sonnet.markSpark(level);
            markTarget(boss, attacker, level,
                    ProtectionExpansion.levelOf(weapon, ProtectionExpansion.Type.ETERNAL_SPARK));
            return;
        }
        float spark = (float) (boss.getMaxHealth() * sparkRatio(level,
                boss.getPersistentData().getInt(SPARK_EXPANSION_TAG)));
        if (spark <= 0.0F) return;
        if (!sonnet.isMaxHealthReduced()) {
            sonnet.markMaxHealthReduced();
            boss.reduceMaxHealthForSonnet(sparkSource, spark);
        } else {
            boss.hurtBySonnetSpark(boss.level().damageSources().source(VOID_SPARK, attacker), spark);
        }
        if (boss.level() instanceof ServerLevel levelObj) {
            spawnEmberFlame(levelObj, boss.getX(), boss.getY(0.6D), boss.getZ(),
                    20, 0.4D, 0.6D, 0.4D, 0.06F);
            levelObj.playSound(null, boss.blockPosition(), SoundEvents.BLAZE_SHOOT,
                    SoundSource.PLAYERS, 1.0F, 0.6F);
        }
    }

    /**
     * 星火标记不施加给攻击者本人、已驯服的生物与任何车万女仆（野生和被驯服都排除）。
     * 其他玩家仍可被标记。
     */
    private static boolean isSparkProtectedTarget(LivingEntity entity, LivingEntity attacker) {
        if (entity == attacker) return true;
        if (entity instanceof Player) return false;
        if (entity instanceof ZombieGirl girl && girl.isTamed()) return true;
        if (entity instanceof TamableAnimal tamable && tamable.isTame()) return true;
        if (entity instanceof AbstractHorse horse && horse.isTamed()) return true;
        if (entity instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) return true;
        // 车万女仆：按注册 ID 判定，未安装车万女仆时恒为 false
        return ZombieGirl.isProtectedMaid(entity.getType());
    }

    /**
     * 星火不灭：被标记目标由标记所有者击杀时，旧版扩散动画照常播放，
     * 并把标记传染给圆内未标记的存活生物；不要求击杀时手持附魔武器。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        if (dead == attacker) return;

        CompoundTag data = dead.getPersistentData();
        if (!data.contains(SPARK_OWNER_TAG)) return;
        if (!data.getUUID(SPARK_OWNER_TAG).equals(attacker.getUUID())) return;
        if (!(dead.level() instanceof ServerLevel level)) return;

        spawnSparkSpread(level, dead.position(), SPARK_SPREAD_RADIUS);
        seedSparkAround(level, dead, attacker, Math.max(1, data.getInt(SPARK_LEVEL_TAG)),
                data.getInt(SPARK_EXPANSION_TAG));
    }

    /** 以死者为圆心传染标记：水平 dx²+dz² ≤ 49（直径 14 格），垂直上下各 7 格。 */
    private static void seedSparkAround(ServerLevel level, LivingEntity center, ServerPlayer owner,
            int sparkLevel, int expansion) {
        double radiusSq = SPARK_SPREAD_RADIUS * SPARK_SPREAD_RADIUS;
        AABB bounds = center.getBoundingBox().inflate(SPARK_SPREAD_RADIUS);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, bounds)) {
            if (!entity.isAlive() || hasEternalSparkMark(entity) || isSparkProtectedTarget(entity, owner)) {
                continue;
            }
            // 先按包围盒粗筛，再按水平圆形精筛，避免把方形角落也算进范围
            double dx = entity.getX() - center.getX();
            double dz = entity.getZ() - center.getZ();
            if (dx * dx + dz * dz > radiusSq) continue;
            if (Math.abs(entity.getY() - center.getY()) > SPARK_SPREAD_RADIUS) continue;

            // 扩散继承首击记录的附魔等级、拓展和归属，不立即造成伤害。
            markTarget(entity, owner, sparkLevel, expansion);
        }
    }

    /** 薪火粒子：两枚贴图同时出现，用于替换原灵魂火特效。 */
    public static void spawnEmberFlame(ServerLevel level, double x, double y, double z,
            int count, double dx, double dy, double dz, double speed) {
        level.sendParticles(EndboundEmber.FLAME_OF_THE_TORCH_0.get(), x, y, z, count, dx, dy, dz, speed);
        level.sendParticles(EndboundEmber.FLAME_OF_THE_TORCH_1.get(), x, y, z, count, dx, dy, dz, speed);
    }

    /** 旧版星火扩散动画：0.6 / 1.0 两道末地烛光环，外环叠加薪火，中心爆燃。 */
    private static void spawnSparkSpread(ServerLevel level, Vec3 center, double radius) {
        int perRing = 24;
        for (double ringScale : new double[]{0.6D, 1.0D}) {
            double r = radius * ringScale;
            for (int i = 0; i < perRing; i++) {
                double angle = 2.0D * Math.PI * i / perRing;
                double x = center.x + r * Math.cos(angle);
                double z = center.z + r * Math.sin(angle);
                level.sendParticles(ParticleTypes.END_ROD,
                        x, center.y + 0.2D, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                if (ringScale >= 1.0D) {
                    spawnEmberFlame(level, x, center.y + 0.2D, z, 1, 0.0D, 0.05D, 0.0D, 0.05D);
                }
            }
        }
        spawnEmberFlame(level, center.x, center.y + 0.5D, center.z, 16, 0.3D, 0.3D, 0.3D, 0.1D);
    }

    /** 希望之花：低血量时近战伤害提升 50%。 */
    private static void applyHopeBloom(LivingIncomingDamageEvent event, LivingEntity attacker, ItemStack weapon) {
        if (!hasHopeBloom(weapon)) return;
        if (attacker.getHealth() > attacker.getMaxHealth() * HOPE_THRESHOLD) return;
        int expansion = ProtectionExpansion.levelOf(weapon, ProtectionExpansion.Type.HOPE_BLOOM);
        event.setAmount((float) (event.getAmount() * (HOPE_DAMAGE_MULTIPLIER + 0.1D * expansion)));
    }
}
