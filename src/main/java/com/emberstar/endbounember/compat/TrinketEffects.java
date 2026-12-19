package com.emberstar.endbounember.compat;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.tlm.TouhouMaidCompat;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.item.LifeHaloEvents;
import com.emberstar.endbounember.item.LifeStarItem;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForgeMod;

/**
 * 饰品对「非玩家佩戴者」的效果核心：少女（背包即佩戴）与车万女仆（自带饰品舱）。
 *
 * <p>玩家侧的判定与效果仍保留在各物品自己的 Events 中，这里只负责非玩家分支，
 * 效果数值与原物品保持一致；玩家专属（飞行、维度传送、经验、挖掘速度等）不在此实现。</p>
 */
public final class TrinketEffects {
    private TrinketEffects() {
    }

    /** 伤害结算结果：是否取消，以及结算后的伤害。 */
    public record DamageResult(boolean canceled, float amount) {
        public static DamageResult pass(float amount) {
            return new DamageResult(false, amount);
        }

        public static DamageResult cancel() {
            return new DamageResult(true, 0.0F);
        }
    }

    private static final ResourceLocation LIFE_HEALTH_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "trinket_life_health");
    private static final ResourceLocation STARLIGHT_SPEED_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "trinket_starlight_speed");
    private static final ResourceLocation OCEAN_SWIM_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "trinket_ocean_swim");
    private static final ResourceLocation BRACELET_ATTACK_SPEED_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "trinket_bracelet_attack_speed");

    private static final String LIFE_BLOOM_COOLDOWN = "EndboundEmberTrinketLifeBloomCooldown";
    private static final String LIFE_REVIVAL_COOLDOWN = "EndboundEmberTrinketLifeRevivalCooldown";
    private static final String LIFE_LAST_TICK = "EndboundEmberTrinketLifeLastTick";
    private static final String BRACELET_INVULNERABLE_UNTIL = "EndboundEmberTrinketBraceletInvulnerableUntil";
    private static final long LIFE_BLOOM_COOLDOWN_TICKS = 3600L;
    private static final long LIFE_REVIVAL_COOLDOWN_TICKS = 12000L;
    private static final long BRACELET_IMMUNITY_TICKS = 600L;
    private static final long BRACELET_MAX_PROGRESS_TICKS = 2400000L;

    private static final int STARLIGHT_LIGHT_THRESHOLD = 14;
    private static final double STARLIGHT_SPEED_BONUS = 0.20D;
    private static final int NIGHT_VISION_TICKS = 300;
    private static final int NIGHT_VISION_REFRESH = 220;
    private static final double OCEAN_SWIM_BONUS = 2.0D;
    private static final int VOID_RIPPLE_INTERVAL = 40;
    private static final double VOID_RIPPLE_RADIUS = 18.0D;
    private static final float VOID_RIPPLE_DAMAGE = 1.0F;
    private static final double ANAHITA_UNDEAD_MULTIPLIER = 5.0D;
    private static final double ANAHITA_BOSS_MULTIPLIER = 6.0D;
    private static final double DAWN_UNDEAD_BONUS = 3.0D;
    private static final double DAWN_BOSS_BONUS = 3.5D;

    /** 判断佩戴者是否拥有某件饰品：少女看背包，女仆看饰品舱。 */
    public static boolean wears(LivingEntity wearer, Item item) {
        return !wornStack(wearer, item).isEmpty();
    }

    public static ItemStack wornStack(LivingEntity wearer, Item item) {
        if (wearer instanceof ZombieGirl girl) {
            for (int i = 0; i < girl.getCompanionInventorySize(); i++) {
                ItemStack stack = girl.getCompanionStack(i);
                if (stack.is(item)) return stack;
            }
        } else if (ModList.get().isLoaded("touhou_little_maid")) {
            return TouhouMaidCompat.wornStack(wearer, item);
        }
        return ItemStack.EMPTY;
    }

    /** 是否为本系统支持的佩戴者（少女或车万女仆）。 */
    public static boolean isSupportedWearer(LivingEntity entity) {
        if (entity instanceof ZombieGirl) return true;
        return ModList.get().isLoaded("touhou_little_maid") && TouhouMaidCompat.isMaid(entity);
    }

    /** 逐 tick 结算全部饰品（少女侧入口）。 */
    public static void tick(LivingEntity wearer) {
        if (wearer.level().isClientSide) return;
        tickForItem(wearer, EndboundEmber.LIFE_STAR.get());
        tickForItem(wearer, EndboundEmber.STARLIGHT_STAR.get());
        tickForItem(wearer, EndboundEmber.OCEAN_STAR.get());
        tickForItem(wearer, EndboundEmber.END_STAR.get());
        tickForItem(wearer, EndboundEmber.VOID_STAR.get());
        tickForItem(wearer, EndboundEmber.STARDUST_CORD_BRACELET.get());
        tickForItem(wearer, EndboundEmber.DAWN_AMULET.get());
        tickForItem(wearer, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get());
    }

    /** 只结算单件饰品的 tick 效果（女仆侧按饰品逐个回调时使用，避免重复叠加）。 */
    public static void tickForItem(LivingEntity wearer, Item item) {
        if (wearer.level().isClientSide) return;
        boolean worn = wears(wearer, item);

        if (item == EndboundEmber.LIFE_STAR.get() || item == EndboundEmber.ENHANCED_LIFE_STAR.get()) {
            int multiplier = LifeStarItem.effectMultiplier(wearer);
            updateMaxHealth(wearer, multiplier > 0);
            if (multiplier > 0) tickLifeStar(wearer, multiplier);
        } else if (item == EndboundEmber.STARLIGHT_STAR.get()) {
            tickStarlightStar(wearer, worn);
        } else if (item == EndboundEmber.OCEAN_STAR.get()) {
            tickOceanStar(wearer, worn);
        } else if (item == EndboundEmber.END_STAR.get()) {
            if (worn) {
                if (wearer.hasEffect(MobEffects.DIG_SLOWDOWN)) wearer.removeEffect(MobEffects.DIG_SLOWDOWN);
                if (wearer.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) wearer.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            }
        } else if (item == EndboundEmber.VOID_STAR.get()) {
            if (worn && wearer.tickCount % VOID_RIPPLE_INTERVAL == 0) tickVoidRipple(wearer);
        } else if (item == EndboundEmber.STARDUST_CORD_BRACELET.get()) {
            updateBraceletAttackSpeed(wearer, worn);
        } else if (item == EndboundEmber.DAWN_AMULET.get()
                || item == EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get()) {
            if (worn) {
                wearer.removeEffect(MobEffects.DARKNESS);
                wearer.removeEffect(MobEffects.BLINDNESS);
                wearer.removeEffect(MobEffects.WITHER);
            }
        }
    }

    /** 卸下饰品时清理本系统添加的属性修饰符。 */
    public static void clearModifiers(LivingEntity wearer) {
        removeModifier(wearer, Attributes.MAX_HEALTH, LIFE_HEALTH_ID);
        removeModifier(wearer, Attributes.MOVEMENT_SPEED, STARLIGHT_SPEED_ID);
        removeModifier(wearer, NeoForgeMod.SWIM_SPEED, OCEAN_SWIM_ID);
        removeModifier(wearer, Attributes.ATTACK_SPEED, BRACELET_ATTACK_SPEED_ID);
        if (wearer.getHealth() > wearer.getMaxHealth()) wearer.setHealth(wearer.getMaxHealth());
    }

    /** 穿戴者受到伤害时结算全部饰品。 */
    public static DamageResult onIncomingDamage(LivingEntity wearer, DamageSource source, float amount) {
        DamageResult result = DamageResult.pass(amount);
        for (Item item : new Item[] {
                EndboundEmber.LIFE_STAR.get(),
                EndboundEmber.END_STAR.get(),
                EndboundEmber.VOID_STAR.get(),
                EndboundEmber.OCEAN_STAR.get(),
                EndboundEmber.STARDUST_CORD_BRACELET.get(),
                EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get() }) {
            if (!wears(wearer, item)) continue;
            result = onIncomingDamageForItem(wearer, item, source, result.amount());
            if (result.canceled()) return result;
        }
        return result;
    }

    /** Incoming 只结算类型免疫、已生效无敌及普通减伤，不预判致命。 */
    public static DamageResult onIncomingDamageForItem(
            LivingEntity wearer, Item item, DamageSource source, float amount) {
        long now = wearer.level().getGameTime();

        if (item == EndboundEmber.END_STAR.get()) {
            if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                return DamageResult.cancel();
            }
            if (isEndKin(source.getEntity())) return DamageResult.cancel();
            if (source.is(DamageTypes.FELL_OUT_OF_WORLD)) return DamageResult.cancel();
            if (source.is(DamageTypeTags.IS_EXPLOSION)) return DamageResult.cancel();
            return DamageResult.pass(reduceDamageBeforeArmorForItem(wearer, item, source, amount));
        }

        if (item == EndboundEmber.VOID_STAR.get()) {
            if (source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.FALL)) {
                return DamageResult.cancel();
            }
            return DamageResult.pass(amount);
        }

        if (item == EndboundEmber.OCEAN_STAR.get()) {
            if (source.is(DamageTypes.DROWN)) return DamageResult.cancel();
            return DamageResult.pass(amount);
        }

        if (item == EndboundEmber.STARDUST_CORD_BRACELET.get()) {
            long invulnerableUntil = wearer.getPersistentData().getLong(BRACELET_INVULNERABLE_UNTIL);
            if (invulnerableUntil > now) return DamageResult.cancel();
            if (source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.GENERIC_KILL)) {
                return DamageResult.cancel();
            }
            return DamageResult.pass(reduceDamageBeforeArmorForItem(wearer, item, source, amount));
        }

        if (item == EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get()) {
            return DamageResult.pass(reduceDamageBeforeArmorForItem(wearer, item, source, amount));
        }

        return DamageResult.pass(amount);
    }

    /** Pre LOWEST 使用最终护甲/抗性后伤害，吸收生命尚未扣除。手绳优先，避免消耗生命星冷却。 */
    public static boolean preventLethalDamage(LivingEntity wearer, float amount) {
        if (!(amount > 0.0F) || !(wearer.getHealth() > 0.0F)) return false;
        float healthDamage = Math.max(0.0F, amount - wearer.getAbsorptionAmount());
        if (healthDamage <= 0.0F || healthDamage < wearer.getHealth()) return false;
        // 不依赖同为 LOWEST 的光环监听器注册顺序，也不抢占星尘的无消耗保护。
        if (StardustWitchHaloEvents.wearingStardustHalo(wearer)) return false;
        long now = wearer.level().getGameTime();
        if (wears(wearer, EndboundEmber.STARDUST_CORD_BRACELET.get())) {
            if (wearer.getPersistentData().getLong(BRACELET_INVULNERABLE_UNTIL) <= now) {
                wearer.setHealth(wearer.getMaxHealth());
                wearer.getPersistentData().putLong(BRACELET_INVULNERABLE_UNTIL, now + BRACELET_IMMUNITY_TICKS);
            }
            return true;
        }
        if (LifeStarItem.effectMultiplier(wearer) > 0
                && wearer.getPersistentData().getLong(LIFE_REVIVAL_COOLDOWN) <= now) {
            for (var effect : new java.util.ArrayList<>(wearer.getActiveEffects())) {
                if (!effect.getEffect().value().isBeneficial()) wearer.removeEffect(effect.getEffect());
            }
            wearer.setHealth(wearer.getMaxHealth() * 0.75F);
            wearer.getPersistentData().putLong(LIFE_REVIVAL_COOLDOWN, now + LIFE_REVIVAL_COOLDOWN_TICKS);
            return true;
        }
        return false;
    }

    /** 仅计算普通饰品倍率，不触发免疫、回血或冷却。 */
    public static float reduceDamageBeforeArmorForItem(
            LivingEntity wearer, Item item, DamageSource source, float amount) {
        if (item == EndboundEmber.END_STAR.get()) {
            return amount * endStarDamageMultiplier(source);
        }
        if (item == EndboundEmber.STARDUST_CORD_BRACELET.get()) {
            long now = wearer.level().getGameTime();
            double progress = Math.min(1.0D, Math.max(0.0D, now / (double) BRACELET_MAX_PROGRESS_TICKS));
            double reduction = 0.25D + 0.749D * progress;
            return (float) (amount * (1.0D - reduction));
        }
        // Anahita's shared Pre handler applies its 60% once, after discipline XI and before XIII.
        return amount;
    }

    /** 穿戴者攻击其他生物时的伤害加成（护符对亡灵 / BOSS）。 */
    public static float onAttack(LivingEntity wearer, LivingEntity target, float amount) {
        double multiplier = 1.0D;
        boolean boss = isBoss(target);
        boolean undead = target.getType().is(EntityTypeTags.UNDEAD);
        if (!boss && !undead) return amount;
        if (wears(wearer, EndboundEmber.DAWN_AMULET.get())) {
            multiplier = Math.max(multiplier, boss ? DAWN_BOSS_BONUS : DAWN_UNDEAD_BONUS);
        }
        if (wears(wearer, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get())) {
            multiplier = Math.max(multiplier, boss ? ANAHITA_BOSS_MULTIPLIER : ANAHITA_UNDEAD_MULTIPLIER);
        }
        return (float) (amount * multiplier);
    }

    /** 末影系生物是否对佩戴者被动中立。 */
    public static boolean pacifiesEndKin(LivingEntity wearer) {
        return wears(wearer, EndboundEmber.END_STAR.get());
    }

    /** 怪物是否不再主动将佩戴者设为目标（手绳）。 */
    public static boolean pacifiesMonsters(LivingEntity wearer) {
        return wears(wearer, EndboundEmber.STARDUST_CORD_BRACELET.get());
    }

    /** 守卫者是否对佩戴者被动中立（海洋之星）。 */
    public static boolean pacifiesGuardians(LivingEntity wearer) {
        return wears(wearer, EndboundEmber.OCEAN_STAR.get());
    }

    public static boolean isEndKin(net.minecraft.world.entity.Entity entity) {
        return entity instanceof EnderMan || entity instanceof Endermite
                || entity instanceof Shulker || entity instanceof EnderDragon;
    }

    public static boolean isGuardian(net.minecraft.world.entity.Entity entity) {
        return entity instanceof Guardian;
    }

    private static void tickLifeStar(LivingEntity wearer, int multiplier) {
        long now = wearer.level().getGameTime();
        var data = wearer.getPersistentData();
        if (data.contains(LIFE_LAST_TICK) && data.getLong(LIFE_LAST_TICK) == now) return;
        data.putLong(LIFE_LAST_TICK, now);
        // 少女统一入口及女仆逐件回调都只结算一次，优先使用强化版倍率。
        int regularHealing = multiplier - (StardustWitchHaloEvents.wearingLifeHalo(wearer) ? 1 : 0);
        if (regularHealing > 0 && wearer.tickCount % 8 == 0
                && wearer.getHealth() < wearer.getMaxHealth()) wearer.heal(1.0F * regularHealing);
        if (wearer.getHealth() < wearer.getMaxHealth() * 0.5F
                && data.getLong(LIFE_BLOOM_COOLDOWN) <= now) {
            wearer.heal(wearer.getMaxHealth() * 0.33F * multiplier);
            data.putLong(LIFE_BLOOM_COOLDOWN, now + LIFE_BLOOM_COOLDOWN_TICKS);
        }
        if (wearer.level().isRainingAt(wearer.blockPosition()) && wearer.tickCount % 60 == 0) wearer.heal(1.5F * multiplier);
    }

    private static void tickStarlightStar(LivingEntity wearer, boolean worn) {
        boolean active = worn
                && wearer.level().getMaxLocalRawBrightness(wearer.blockPosition()) <= STARLIGHT_LIGHT_THRESHOLD;
        if (!active) {
            removeModifier(wearer, Attributes.MOVEMENT_SPEED, STARLIGHT_SPEED_ID);
            return;
        }
        AttributeInstance speed = wearer.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(STARLIGHT_SPEED_ID) == null) {
            speed.addTransientModifier(new AttributeModifier(
                    STARLIGHT_SPEED_ID, STARLIGHT_SPEED_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        MobEffectInstance current = wearer.getEffect(MobEffects.NIGHT_VISION);
        if (current == null || current.getDuration() <= NIGHT_VISION_REFRESH) {
            wearer.addEffect(new MobEffectInstance(
                    MobEffects.NIGHT_VISION, NIGHT_VISION_TICKS, 0, false, false, true));
        }
    }

    private static void tickOceanStar(LivingEntity wearer, boolean worn) {
        if (worn && wearer.hasEffect(MobEffects.DIG_SLOWDOWN)) wearer.removeEffect(MobEffects.DIG_SLOWDOWN);
        if (!worn || !wearer.isInWater()) {
            removeModifier(wearer, NeoForgeMod.SWIM_SPEED, OCEAN_SWIM_ID);
            return;
        }
        wearer.setAirSupply(wearer.getMaxAirSupply());
        if (wearer.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) wearer.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        AttributeInstance swim = wearer.getAttribute(NeoForgeMod.SWIM_SPEED);
        if (swim != null && swim.getModifier(OCEAN_SWIM_ID) == null) {
            swim.addTransientModifier(new AttributeModifier(
                    OCEAN_SWIM_ID, OCEAN_SWIM_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void tickVoidRipple(LivingEntity wearer) {
        var area = wearer.getBoundingBox().inflate(VOID_RIPPLE_RADIUS);
        for (Mob mob : wearer.level().getEntitiesOfClass(Mob.class, area,
                entity -> entity instanceof Enemy && !FriendlyMobs.isProtected(entity))) {
            mob.hurt(wearer.damageSources().fellOutOfWorld(), VOID_RIPPLE_DAMAGE);
        }
    }

    private static void updateMaxHealth(LivingEntity wearer, boolean active) {
        LifeHaloEvents.updateHealthBonuses(wearer, active);
    }

    private static void updateBraceletAttackSpeed(LivingEntity wearer, boolean active) {
        AttributeInstance instance = wearer.getAttribute(Attributes.ATTACK_SPEED);
        if (instance == null) return;
        AttributeModifier existing = instance.getModifier(BRACELET_ATTACK_SPEED_ID);
        if (active && existing == null) {
            instance.addTransientModifier(new AttributeModifier(
                    BRACELET_ATTACK_SPEED_ID, 0.5D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else if (!active && existing != null) {
            instance.removeModifier(BRACELET_ATTACK_SPEED_ID);
        }
    }

    private static void removeModifier(LivingEntity wearer, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
            ResourceLocation id) {
        AttributeInstance instance = wearer.getAttribute(attribute);
        if (instance != null && instance.getModifier(id) != null) instance.removeModifier(id);
    }

    /** 玩家和同伴共用：魔法投射物只取较强的 80%，不在单件饰品内重复叠乘。 */
    public static float endStarDamageMultiplier(DamageSource source) {
        if (isMagic(source)) return 0.2F;
        if (source.is(DamageTypeTags.IS_PROJECTILE)) return 0.25F;
        return 0.5F;
    }

    private static boolean isMagic(DamageSource source) {
        return source.is(net.neoforged.neoforge.common.Tags.DamageTypes.IS_MAGIC)
                || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypes.DRAGON_BREATH)
                || source.is(DamageTypes.SONIC_BOOM)
                || source.is(DamageTypes.WITHER);
    }

    private static boolean isBoss(LivingEntity entity) {
        var type = entity.getType();
        return type == net.minecraft.world.entity.EntityType.WITHER
                || type == net.minecraft.world.entity.EntityType.ENDER_DRAGON
                || type == net.minecraft.world.entity.EntityType.ELDER_GUARDIAN
                || type == net.minecraft.world.entity.EntityType.WARDEN;
    }
}
