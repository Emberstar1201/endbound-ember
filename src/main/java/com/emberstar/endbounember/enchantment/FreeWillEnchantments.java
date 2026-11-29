package com.emberstar.endbounember.enchantment;

import java.util.Optional;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.TrinketEffects;
import com.emberstar.endbounember.item.SwordOfTheFreeWillItem;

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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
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
    /** 星火不灭：每次攻击追加目标最大生命值的虚空伤害。 */
    public static final ResourceKey<Enchantment> ETERNAL_SPARK = key("eternal_spark");

    /** 停滞穿透：命中时直接削弱任意生物的受击无敌帧，任意武器可附 */
    public static final ResourceKey<Enchantment> STAGNATION_PIERCE = key("stagnation_pierce");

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
    /** 星火不灭扩散特效的半径（格）。 */
    private static final double SPARK_SPREAD_RADIUS = 5.0D;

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
     * 星火不灭：每次近战命中追加一段虚空伤害，数值为目标最大生命值的 5%/10%/15%。
     * 追加伤害单独结算，因此不会被护甲、保护附魔或抗性削减。
     */
    @SubscribeEvent
    public static void onLivingDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide) return;
        var source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer attacker)) return;
        if (source.getDirectEntity() != attacker) return;
        // 剑气与虚空追加伤害本身不再触发星火不灭
        if (source.is(VOID_SPARK) || source.is(BLUE_FLAME) || source.is(FREE_WILL_LIGHT)
                || source.is(DawnEnchantment.DAMAGE_TYPE)) return;

        LivingEntity target = event.getEntity();
        if (!target.isAlive()) return;

        ItemStack weapon = attacker.getMainHandItem();
        if (!(weapon.getItem() instanceof SwordOfTheFreeWillItem)) return;

        int level = levelOf(weapon, ETERNAL_SPARK);
        if (level <= 0) return;

        int index = Math.min(level, ETERNAL_SPARK_RATIOS.length - 1);
        float extra = (float) (target.getMaxHealth() * ETERNAL_SPARK_RATIOS[index]);
        if (extra <= 0.0F) return;

        target.hurt(target.level().damageSources().source(VOID_SPARK, attacker), extra);

        if (target.level() instanceof ServerLevel levelObj) {
            spawnEmberFlame(levelObj, target.getX(), target.getY(0.6D), target.getZ(),
                    20, 0.4D, 0.6D, 0.4D, 0.06D);
            levelObj.playSound(null, target.blockPosition(), SoundEvents.BLAZE_SHOOT,
                    SoundSource.PLAYERS, 1.0F, 0.6F);
        }
    }

    /** 薪火粒子：两枚贴图同时出现，用于替换原灵魂火特效。 */
    public static void spawnEmberFlame(ServerLevel level, double x, double y, double z,
            int count, double dx, double dy, double dz, double speed) {
        level.sendParticles(EndboundEmber.FLAME_OF_THE_TORCH_0.get(), x, y, z, count, dx, dy, dz, speed);
        level.sendParticles(EndboundEmber.FLAME_OF_THE_TORCH_1.get(), x, y, z, count, dx, dy, dz, speed);
    }

    /**
     * 星火不灭的旧版特效：被星火燃尽的目标死亡时，薪火以双重扩散环向外炸开。
     */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        if (dead == attacker) return;

        ItemStack weapon = attacker.getMainHandItem();
        if (!(weapon.getItem() instanceof SwordOfTheFreeWillItem)) return;
        if (levelOf(weapon, ETERNAL_SPARK) <= 0) return;
        if (!(dead.level() instanceof ServerLevel level)) return;

        spawnSparkSpread(level, dead.position(), SPARK_SPREAD_RADIUS);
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
        event.setAmount((float) (event.getAmount() * HOPE_DAMAGE_MULTIPLIER));
    }
}
