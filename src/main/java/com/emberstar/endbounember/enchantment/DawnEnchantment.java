package com.emberstar.endbounember.enchantment;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.DawnEnergyClient;
import com.emberstar.endbounember.compat.FriendlyMobs;
import com.emberstar.endbounember.entity.DawnArrowEntity;
import com.emberstar.endbounember.entity.DawnSwordQiEntity;
import com.emberstar.endbounember.entity.Herobrine;
import com.emberstar.endbounember.item.DawnBreakBowItem;
import com.emberstar.endbounember.item.SwordOfTheFreeWillItem;
import com.emberstar.endbounember.network.DawnEnergyPayload;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import org.joml.Vector3f;

/**
 * 拂晓附魔的全部逻辑：击杀成长、四维加成、能量与「刺破长夜的黎明」。
 * 附魔固定为 1 级，独立成长组件记录 1~500 级成长。
 */
public final class DawnEnchantment {
    public static final ResourceKey<Enchantment> KEY = ResourceKey.create(Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "dawn"));
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "dawn_light"));

    public static final int MAX_LEVEL = 500;
    public static final int PASSIVE_LEVEL = 250;
    public static final int MAX_ENERGY = 100;
    /** 第一次领取自选袋时授予「踏上旅途」。 */
    public static final ResourceLocation JOURNEY_ADVANCEMENT =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "dawn_journey");
    public static final String JOURNEY_CRITERION = "obtain_dawn";

    private static final int ENERGY_PER_HIT = 2;
    private static final int ENERGY_PER_KILL = 10;
    /** 剑气最大飞行距离（格）。 */
    private static final double SKILL_RANGE = 15.0D;
    /** 剑气命中判定的横向容差（格）。 */
    private static final double HIT_TOLERANCE = 1.0D;
    private static final int STAT_COLOR = 0xFFE9A8;
    private static final int SKILL_COLOR = 0xFFF4D6;

    private static final ResourceLocation RANGE_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "dawn_attack_range");
    private static final String ENERGY_TAG = "EndboundEmberDawnEnergy";
    private static final String RECEIVED_TAG = "EndboundEmberDawnReceived";
    private static final String GUIDE_RECEIVED_TAG = "EndboundEmberGuideReceived";
    private static final String BAG_RECEIVED_TAG = "EndboundEmberEnchantmentChoiceBagReceived";

    private DawnEnchantment() {
    }

    /**
     * 读取物品的拂晓成长等级。
     *
     * 附魔等级本身固定为 1 级（保证物品提示里只显示「拂晓」），
     * 成长层数存放在独立的 {@link EndboundEmber#DAWN_LEVEL} 组件里。
     */
    public static int levelOf(ItemStack stack) {
        if (stack.isEmpty() || !hasDawn(stack)) return 0;
        Integer growth = stack.get(EndboundEmber.DAWN_LEVEL.get());
        if (growth == null) return 1;
        return Math.max(1, Math.min(MAX_LEVEL, growth));
    }

    /** 物品是否带有拂晓附魔（武器看 ENCHANTMENTS，附魔书看 STORED_ENCHANTMENTS）。 */
    private static boolean hasDawn(ItemStack stack) {
        ItemEnchantments enchantments = stack.get(DataComponents.ENCHANTMENTS);
        if (enchantments != null && levelIn(enchantments) > 0) return true;
        enchantments = stack.get(DataComponents.STORED_ENCHANTMENTS);
        return enchantments != null && levelIn(enchantments) > 0;
    }

    private static int levelIn(ItemEnchantments enchantments) {
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            Optional<ResourceKey<Enchantment>> key = entry.getKey().unwrapKey();
            if (key.isPresent() && key.get().equals(KEY)) return entry.getIntValue();
        }
        return 0;
    }

    /** 以主手武器判定当前拂晓等级。 */
    public static int levelOf(Player player) {
        return levelOf(player.getMainHandItem());
    }

    public static double damageMultiplier(int level) {
        return 1.0D + stat(level, 0.15D, 4.0D, 8.0D);
    }

    public static double critChance(int level) {
        return Math.min(1.0D, stat(level, 0.05D, 0.40D, 0.60D));
    }

    public static double critMultiplier(int level) {
        return 1.0D + stat(level, 0.50D, 1.20D, 1.80D);
    }

    public static double rangeBonus(int level) {
        return stat(level, 1.0D, 3.0D, 3.0D);
    }

    /** 成长曲线的指数：小于 1 时前段涨得快、后段趋于平缓。 */
    private static final double GROWTH_EXPONENT = 0.65D;

    /**
     * 保留 1~100 级原曲线；101~500 级使用独立的指数成长段。
     */
    private static double stat(int level, double atOne, double atHundred, double atMax) {
        if (level <= 0) return 0.0D;
        if (level > 100) {
            double progress = (Math.min(level, MAX_LEVEL) - 100) / 400.0D;
            return atHundred + (atMax - atHundred) * Math.pow(progress, GROWTH_EXPONENT);
        }
        double progress = (level - 1) / 99.0D;
        return atOne + (atHundred - atOne) * Math.pow(progress, GROWTH_EXPONENT);
    }

    private static Holder<Enchantment> holder(Level level) {
        return level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(KEY).orElse(null);
    }

    /** 确保物品上的拂晓附魔等级为 1 级；附魔书写入 STORED_ENCHANTMENTS，其它物品写入 ENCHANTMENTS。 */
    private static void ensureLevelOne(LivingEntity player, ItemStack stack) {
        Holder<Enchantment> holder = holder(player.level());
        if (holder == null) return;
        boolean isBook = stack.is(Items.ENCHANTED_BOOK);
        DataComponentType<ItemEnchantments> componentType =
                isBook ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
        ItemEnchantments current = stack.getOrDefault(componentType, ItemEnchantments.EMPTY);
        if (levelIn(current) == 1) return;
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(current);
        mutable.set(holder, 1);
        stack.set(componentType, mutable.toImmutable());
    }

    /** 写入拂晓成长层数。 */
    private static void setGrowthLevel(LivingEntity player, ItemStack stack, int value) {
        ensureLevelOne(player, stack);
        stack.set(EndboundEmber.DAWN_LEVEL.get(), Math.max(1, Math.min(MAX_LEVEL, value)));
    }

    /**
     * 旧存档迁移：早期版本把成长层数直接写在附魔等级上，
     * 这里把超出的等级搬进成长组件，让附魔等级回到固定的 1 级。
     * 武器与附魔书的附魔组件都会处理。
     */
    private static void migrateLegacyLevel(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (levelIn(stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY)) <= 1
                && levelIn(stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY)) <= 1) {
            return;
        }
        Holder<Enchantment> holder = holder(player.level());
        if (holder == null) return;

        migrateLegacyComponent(stack, DataComponents.ENCHANTMENTS, holder);
        migrateLegacyComponent(stack, DataComponents.STORED_ENCHANTMENTS, holder);
    }

    private static void migrateLegacyComponent(ItemStack stack,
            DataComponentType<ItemEnchantments> componentType, Holder<Enchantment> holder) {
        ItemEnchantments enchantments = stack.get(componentType);
        if (enchantments == null) return;
        int enchantLevel = levelIn(enchantments);
        if (enchantLevel <= 1) return;

        // 武器的旧等级搬进成长组件；附魔书只把等级降回 1
        if (componentType == DataComponents.ENCHANTMENTS) {
            int growth = stack.getOrDefault(EndboundEmber.DAWN_LEVEL.get(), enchantLevel);
            stack.set(EndboundEmber.DAWN_LEVEL.get(), Math.max(1, Math.min(MAX_LEVEL, growth)));
        }

        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(enchantments);
        mutable.set(holder, 1);
        stack.set(componentType, mutable.toImmutable());
    }

    /** 构建一本带 1 级拂晓附魔的附魔书（成长层数从 1 开始）。 */
    public static ItemStack createEnchantedBook(ServerPlayer player, int level) {
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        ensureLevelOne(player, book);
        book.set(EndboundEmber.DAWN_LEVEL.get(), Math.max(1, Math.min(MAX_LEVEL, level)));
        return book;
    }

    /** 专属武器技能不走通用剑气入口。 */
    private static boolean canCastSwordQi(ItemStack weapon) {
        return !DawnRangedSkill.isRanged(weapon) && !DawnTridentSkill.isTrident(weapon)
                && !DawnSpearSkill.isSpear(weapon) && levelOf(weapon) > 0;
    }

    public static boolean hasFullEnergy(Player player) {
        return canCastSwordQi(player.getMainHandItem()) && energy(player) >= MAX_ENERGY;
    }

    static double skillGrowthMultiplier(int growth) {
        if (growth <= 100) return 2.0D + growth * 0.02D;
        return 4.0D + (Math.min(growth, MAX_LEVEL) - 100) * 0.01D;
    }

    /** 启示录只乘技能伤害；武器由各技能的实际使用场景传入。 */
    static double skillExpansionMultiplier(ItemStack weapon) {
        return 1.0D + 0.10D * ProtectionExpansion.levelOf(weapon, ProtectionExpansion.Type.DAWN);
    }

    public static boolean consumeRangedEnergy(ServerPlayer player) {
        if (energy(player) < MAX_ENERGY) return false;
        resetEnergy(player);
        return true;
    }

    private static int energy(Player player) {
        return player.getPersistentData().getInt(ENERGY_TAG);
    }

    private static void addEnergy(Player player, int amount) {
        CompoundTag data = player.getPersistentData();
        data.putInt(ENERGY_TAG, Math.min(MAX_ENERGY, data.getInt(ENERGY_TAG) + amount));
    }

    private static void resetEnergy(Player player) {
        player.getPersistentData().putInt(ENERGY_TAG, 0);
    }

    private static void updateRange(Player player, int level) {
        AttributeInstance instance = player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (instance == null) return;
        AttributeModifier existing = instance.getModifier(RANGE_MODIFIER_ID);
        if (level <= 0) {
            if (existing != null) instance.removeModifier(RANGE_MODIFIER_ID);
            return;
        }
        double bonus = rangeBonus(level);
        if (existing != null && existing.amount() == bonus) return;
        if (existing != null) instance.removeModifier(RANGE_MODIFIER_ID);
        instance.addTransientModifier(new AttributeModifier(RANGE_MODIFIER_ID, bonus,
                AttributeModifier.Operation.ADD_VALUE));
    }

    /** 快捷键或自动触发的入口：只有满能量时才会真正释放。 */
    public static void tryCast(ServerPlayer player) {
        boolean spear = DawnSpearSkill.isSpear(player.getMainHandItem()) && levelOf(player) > 0;
        if (!spear && !canCastSwordQi(player.getMainHandItem())) return;
        if (spear && !DawnSpearSkill.ready(player)) {
            DawnSpearSkill.tryCast(player);
            return;
        }
        if (energy(player) < MAX_ENERGY) {
            player.displayClientMessage(Component.translatable("endbound_ember.dawn.not_ready",
                    String.valueOf(energy(player)), String.valueOf(MAX_ENERGY)), true);
            return;
        }
        if (spear) DawnSpearSkill.tryCast(player);
        else cast(player);
    }

    /** 返回是否拦截右键；长矛激活后继续执行 Backport 的举矛动作。 */
    private static boolean tryCastFromMainHand(Player entity, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return false;
        if (!(entity instanceof ServerPlayer player)) return false;
        if (DawnSpearSkill.isSpear(player.getMainHandItem())) {
            if (energy(player) >= MAX_ENERGY && DawnSpearSkill.ready(player)) DawnSpearSkill.tryCast(player);
            return false;
        }
        if (!hasFullEnergy(player)) return false;
        cast(player);
        return true;
    }

    /** 刺破长夜的黎明：朝视线方向射出穿透方块、不衰减伤害的剑气。 */
    private static void cast(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        ItemStack weapon = player.getMainHandItem();
        if (!canCastSwordQi(weapon)) return;
        int growth = levelOf(weapon);

        resetEnergy(player);

        double attack = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float damage = (float) (attack * skillGrowthMultiplier(growth) * skillExpansionMultiplier(weapon));
        Vec3 eye = player.getEyePosition();
        Vec3 direction = player.getLookAngle().normalize();
        DamageSource source = level.damageSources().source(DAMAGE_TYPE, player);

        // 沿视线以 0.5 格步长扫描，保证穿透路径上的每个目标都被命中一次
        Set<UUID> hit = new HashSet<>();
        for (double travelled = 0.0D; travelled <= SKILL_RANGE; travelled += 0.5D) {
            Vec3 point = eye.add(direction.scale(travelled));
            AABB area = new AABB(point, point).inflate(HIT_TOLERANCE);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                    candidate -> canHit(player, candidate))) {
                if (!hit.add(target.getUUID())) continue;
                target.invulnerableTime = 0;
                target.hurt(source, damage);
            }
        }

        level.addFreshEntity(new DawnSwordQiEntity(level, player, eye, direction, SKILL_RANGE));
        spawnBurst(level, player);
        player.displayClientMessage(Component.translatable("endbound_ember.dawn.cast"), true);
    }

    /** 剑气与技能的通用友伤过滤：不命中玩家、友方生物与已驯服生物。 */
    public static boolean canHit(LivingEntity attacker, LivingEntity target) {
        if (target == attacker || !target.isAlive() || target.isSpectator()) return false;
        return !attacker.isAlliedTo(target) && !target.isAlliedTo(attacker)
                && !FriendlyMobs.isProtected(target);
    }

    /** 敌对生物判定：丧尸娘、溺尸娘等带敌对标签但属于友好分类的生物不算。 */
    static boolean isHostile(LivingEntity dead) {
        if (FriendlyMobs.isProtected(dead)) return false;
        if (dead instanceof Enemy || dead instanceof EnderDragon) return true;
        // 部分模组敌对生物没有实现 Enemy 接口，用怪物分类兜底
        return dead.getType().getCategory() == MobCategory.MONSTER;
    }

    /** 击杀目标对应的成长层数：普通敌对生物 +1，Boss 分级成长。 */
    private static int growthOf(LivingEntity dead) {
        if (dead instanceof Herobrine) return 15;
        if (dead instanceof EnderDragon || dead instanceof WitherBoss) return 10;
        if (dead instanceof Warden) return 5;
        return 1;
    }

    /** 释放瞬间的起手特效。 */
    private static void spawnBurst(ServerLevel level, ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.5F, 0.8F);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 0.6F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLASH,
                eye.x, eye.y, eye.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(new DustParticleOptions(new Vector3f(0.988F, 0.965F, 0.973F), 1.0F),
                eye.x, eye.y, eye.z, 12, 0.35D, 0.35D, 0.35D, 0.0D);
    }

    private static void spawnHalo(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        double angle = player.tickCount * 0.35D;
        for (int i = 0; i < 3; i++) {
            double a = angle + i * (Math.PI * 2.0D / 3.0D);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    player.getX() + Math.cos(a) * 0.9D,
                    player.getY() + 1.1D + Math.sin(angle * 0.5D) * 0.25D,
                    player.getZ() + Math.sin(a) * 0.9D,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                player.getX(), player.getY() + 1.0D, player.getZ(), 3, 0.4D, 0.6D, 0.4D, 0.0D);
    }

    @EventBusSubscriber(modid = EndboundEmber.MODID)
    public static class Events {
        @SubscribeEvent
        public static void onPlayerTick(PlayerTickEvent.Post event) {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            // 每 20 tick 扫一遍背包，把旧存档里超出 1 级的附魔等级迁移掉
            if (player.tickCount % 20 == 0) {
                for (ItemStack stack : player.getInventory().items) {
                    migrateLegacyLevel(player, stack);
                }
                migrateLegacyLevel(player, player.getInventory().offhand.get(0));
            }
            int level = levelOf(player);
            // Remove legacy reach modifiers; the new bonus is confined to the vanilla sweep branch.
            updateRange(player, 0);

            // 每 5 tick 把能量同步给客户端，用于物品提示中的能量显示
            if (player.tickCount % 5 == 0) {
                PacketDistributor.sendToPlayer(player, new DawnEnergyPayload(energy(player), level));
            }

            if (level <= 0 && !DawnRangedSkill.eligible(player.getMainHandItem())) return;
            if (DawnRangedSkill.isRanged(player.getMainHandItem())) return;
            if (DawnSpearSkill.isSpear(player.getMainHandItem()) && !DawnSpearSkill.ready(player)) return;

            if (energy(player) >= MAX_ENERGY) {
                if (player.tickCount % 4 == 0) spawnHalo(player);
                if (player.tickCount % 20 == 0) {
                    String readyKey = DawnSpearSkill.isSpear(player.getMainHandItem())
                            ? "endbound_ember.dawn.spear_ready"
                            : DawnTridentSkill.isTrident(player.getMainHandItem())
                                    ? "endbound_ember.dawn.trident_ready" : "endbound_ember.dawn.ready";
                    player.displayClientMessage(Component.translatable(readyKey), true);
                }
            }
        }

        /** 满能量后右键（对空气或方块）射出剑气。 */
        @SubscribeEvent
        public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
            if (tryCastFromMainHand(event.getEntity(), event.getHand())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
            if (tryCastFromMainHand(event.getEntity(), event.getHand())) {
                event.setCanceled(true);
            }
        }

        /** 近战获得伤害、暴击和能量收益，黎明圣裁弓只结算远程伤害与暴击。 */
        @SubscribeEvent
        public static void onIncomingDamage(LivingIncomingDamageEvent event) {
            if (event.getEntity().level().isClientSide) return;
            DamageSource source = event.getSource();
            if (source.is(DAMAGE_TYPE)) return;
            if (source.is(FreeWillEnchantments.VOID_SPARK)) return;
            if (source.is(FreeWillEnchantments.BLUE_FLAME)) return;
            if (source.is(FreeWillEnchantments.FREE_WILL_LIGHT)) return;
            if (!(source.getEntity() instanceof LivingEntity attacker)) return;
            boolean trident = source.is(DamageTypes.TRIDENT) && source.getDirectEntity() instanceof ThrownTrident;
            boolean ranged = !trident && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow
                    && (source.is(DamageTypes.ARROW) || source.is(DawnRangedSkill.AOE));
            if (!(attacker instanceof ServerPlayer)
                    && !(ranged && attacker instanceof com.emberstar.endbounember.entity.ZombieGirl)) return;
            ItemStack weapon;
            if (trident) {
                weapon = ((ThrownTrident) source.getDirectEntity()).getWeaponItem();
                if (weapon == null || !DawnTridentSkill.isTrident(weapon)) return;
            } else if (ranged) {
                weapon = DawnRangedSkill.weapon((net.minecraft.world.entity.projectile.AbstractArrow) source.getDirectEntity());
                if (!DawnRangedSkill.eligible(weapon)) return;
            } else {
                if (!(attacker instanceof ServerPlayer player) || source.getDirectEntity() != player) return;
                weapon = player.getMainHandItem();
                if (DawnRangedSkill.isRanged(weapon)) return;
            }
            int level = levelOf(weapon);
            if (level <= 0) return;

            double multiplier = damageMultiplier(level);
            boolean crit = attacker.getRandom().nextDouble() < critChance(level);
            if (crit) multiplier *= critMultiplier(level);
            // 三种被动互相独立；不消耗能量，不作用于友方或散射范围伤害。
            if (canHit(attacker, event.getEntity())) {
                if (trident && level >= PASSIVE_LEVEL) {
                    multiplier *= 1.20D;
                } else if (ranged && source.is(DamageTypes.ARROW)
                        && DawnRangedSkill.hasDistancePassive(
                                (net.minecraft.world.entity.projectile.AbstractArrow) source.getDirectEntity(), event.getEntity())) {
                    multiplier *= 1.30D;
                } else if (!trident && !ranged && level >= PASSIVE_LEVEL
                        && (weapon.getItem() instanceof SwordItem || weapon.getItem() instanceof AxeItem)
                        && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK))
                        && event.getEntity().getHealth() > event.getEntity().getMaxHealth() * 0.5F) {
                    multiplier *= 1.25D;
                }
            }
            multiplier *= DawnSpearSkill.damageMultiplier(source, event.getEntity());
            event.setAmount((float) (event.getAmount() * multiplier));

            if (!ranged && !trident && attacker instanceof ServerPlayer player) addEnergy(player, ENERGY_PER_HIT);
            if (!ranged && !trident && crit && attacker.level() instanceof ServerLevel levelObj) {
                LivingEntity target = event.getEntity();
                levelObj.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                        target.getX(), target.getY(0.5D), target.getZ(), 12, 0.3D, 0.3D, 0.3D, 0.2D);
                levelObj.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT,
                        SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        }

        @SubscribeEvent
        public static void onRangedDamageApplied(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
            if (event.getNewDamage() <= 0 || !(event.getSource().getEntity() instanceof ServerPlayer player)
                    || !(event.getSource().getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow)
                    || !(event.getSource().is(DamageTypes.ARROW) || event.getSource().is(DawnRangedSkill.AOE))) return;
            if (DawnRangedSkill.eligible(DawnRangedSkill.weapon(arrow)) && canHit(player, event.getEntity())) {
                addEnergy(player, ENERGY_PER_HIT);
            }
        }

        /** 击杀成长：按目标强度提升拂晓成长层数，并额外积攒能量。 */
        @SubscribeEvent
        public static void onDeath(LivingDeathEvent event) {
            LivingEntity dead = event.getEntity();
            if (dead.level().isClientSide) return;
            if (!(event.getSource().getEntity() instanceof LivingEntity player)) return;
            if (!(player instanceof ServerPlayer)
                    && !(player instanceof com.emberstar.endbounember.entity.ZombieGirl
                    && event.getSource().getDirectEntity() instanceof DawnArrowEntity)) return;

            DamageSource source = event.getSource();
            ItemStack snapshot = source.getWeaponItem();
            ItemStack weapon = player.getMainHandItem();
            boolean ranged = false;
            if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow) {
                snapshot = DawnRangedSkill.weapon(arrow);
                if (!DawnRangedSkill.eligible(snapshot)) return;
                ranged = true;
                if (player instanceof ServerPlayer serverPlayer && isHostile(dead)
                        && !com.emberstar.endbounember.compat.FriendlyMobs.isProtected(dead)
                        && !player.isAlliedTo(dead) && !dead.isAlliedTo(player)) addEnergy(serverPlayer, ENERGY_PER_KILL);
                weapon = ItemStack.EMPTY;
                for (ItemStack held : player.getHandSlots()) {
                    if (ItemStack.isSameItemSameComponents(held, snapshot)) { weapon = held; break; }
                }
            } else if (weapon.getItem() instanceof DawnBreakBowItem) {
                return;
            }
            int level = levelOf(weapon);
            if (level <= 0) return;

            // 只有击杀敌对生物才会成长：丧尸娘、溺尸娘虽带敌对标签，但属于友好生物分类
            if (!isHostile(dead)) return;

            if (level < MAX_LEVEL) {
                setGrowthLevel(player, weapon, level + growthOf(dead));
                if (player.level() instanceof ServerLevel levelObj) {
                    levelObj.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                            player.getX(), player.getY() + 1.2D, player.getZ(), 16, 0.4D, 0.6D, 0.4D, 0.05D);
                    levelObj.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.PLAYERS, 0.8F, 1.4F);
                }
            }
            if (!ranged && player instanceof ServerPlayer serverPlayer) addEnergy(serverPlayer, ENERGY_PER_KILL);
        }

        /** 物品提示：在拂晓附魔行之后追加四维数值与技能说明。 */
        @SubscribeEvent
        public static void onItemTooltip(ItemTooltipEvent event) {
            ItemStack stack = event.getItemStack();
            int level = levelOf(stack);
            List<Component> tooltip = event.getToolTip();
            // 在所有提前返回分支之前添加，包含人权剑与弓弩。
            if (level > 0 || DawnRangedSkill.eligible(stack)) appendPassiveTooltip(tooltip, stack, level);
            if (DawnRangedSkill.eligible(stack)) {
                if (level > 0) appendGrowthTooltip(tooltip, level);
                tooltip.add(stat("endbound_ember.dawn.energy", String.valueOf(DawnEnergyClient.energy()), String.valueOf(MAX_ENERGY)));
                tooltip.add(Component.translatable("endbound_ember.dawn.ranged_skill").withStyle(s -> s.withColor(SKILL_COLOR)));
                tooltip.add(Component.translatable("endbound_ember.dawn.ranged_aoe").withStyle(s -> s.withColor(SKILL_COLOR)));
                return;
            }
            if (level <= 0) return;
            // 人权剑和黎明圣裁弓只显示成长数值。
            if (stack.getItem() instanceof SwordOfTheFreeWillItem || stack.getItem() instanceof DawnBreakBowItem) {
                appendGrowthTooltip(tooltip, level);
                return;
            }
            // 定位到拂晓附魔名称行，把数值插在它后面
            String enchantName = Component.translatable("enchantment.endbound_ember.dawn").getString();
            int insertAt = tooltip.size();
            for (int i = 0; i < tooltip.size(); i++) {
                if (tooltip.get(i).getString().startsWith(enchantName)) {
                    insertAt = i + 1;
                    break;
                }
            }

            tooltip.add(insertAt, stat("endbound_ember.dawn.level",
                    String.valueOf(level), String.valueOf(MAX_LEVEL)));
            tooltip.add(insertAt + 1, stat("endbound_ember.dawn.damage",
                    String.format(java.util.Locale.ROOT, "%.0f", (damageMultiplier(level) - 1.0D) * 100.0D)));
            tooltip.add(insertAt + 2, stat("endbound_ember.dawn.crit",
                    String.format(java.util.Locale.ROOT, "%.0f", critChance(level) * 100.0D)));
            tooltip.add(insertAt + 3, stat("endbound_ember.dawn.crit_damage",
                    String.format(java.util.Locale.ROOT, "%.0f", (critMultiplier(level) - 1.0D) * 100.0D)));
            tooltip.add(insertAt + 4, stat("endbound_ember.dawn.range",
                    String.format(java.util.Locale.ROOT, "%.1f", rangeBonus(level))));
            tooltip.add(insertAt + 5, stat("endbound_ember.dawn.energy",
                    String.valueOf(DawnEnergyClient.energy()), String.valueOf(MAX_ENERGY)));
            if (DawnSpearSkill.isSpear(stack)) {
                tooltip.add(insertAt + 6, Component.translatable("endbound_ember.dawn.spear_skill")
                        .withStyle(style -> style.withColor(SKILL_COLOR)));
                return;
            }
            if (DawnTridentSkill.isTrident(stack)) {
                tooltip.add(insertAt + 6, Component.translatable("endbound_ember.dawn.trident_skill")
                        .withStyle(style -> style.withColor(SKILL_COLOR)));
                return;
            }
            tooltip.add(insertAt + 6, Component.translatable("endbound_ember.dawn.skill")
                    .withStyle(style -> style.withColor(SKILL_COLOR)));
            tooltip.add(insertAt + 7, Component.translatable("endbound_ember.dawn.skill_key")
                    .withStyle(style -> style.withColor(SKILL_COLOR)));
        }

        /** 人权剑只展示拂晓的成长数值，不展示通用技能说明或能量状态。 */
        private static void appendGrowthTooltip(List<Component> tooltip, int level) {
            String enchantName = Component.translatable("enchantment.endbound_ember.dawn").getString();
            int insertAt = tooltip.size();
            for (int i = 0; i < tooltip.size(); i++) {
                if (tooltip.get(i).getString().startsWith(enchantName)) {
                    insertAt = i + 1;
                    break;
                }
            }
            tooltip.add(insertAt, stat("endbound_ember.dawn.level",
                    String.valueOf(level), String.valueOf(MAX_LEVEL)));
            tooltip.add(insertAt + 1, stat("endbound_ember.dawn.damage",
                    String.format(java.util.Locale.ROOT, "%.0f", (damageMultiplier(level) - 1.0D) * 100.0D)));
            tooltip.add(insertAt + 2, stat("endbound_ember.dawn.crit",
                    String.format(java.util.Locale.ROOT, "%.0f", critChance(level) * 100.0D)));
            tooltip.add(insertAt + 3, stat("endbound_ember.dawn.crit_damage",
                    String.format(java.util.Locale.ROOT, "%.0f", (critMultiplier(level) - 1.0D) * 100.0D)));
        }

        private static void appendPassiveTooltip(List<Component> tooltip, ItemStack stack, int level) {
            String key;
            if (DawnTridentSkill.isTrident(stack)) key = "endbound_ember.dawn.passive_trident";
            else if (DawnRangedSkill.isRanged(stack)) key = "endbound_ember.dawn.passive_ranged";
            else if (stack.getItem() instanceof SwordItem || stack.getItem() instanceof AxeItem) {
                key = "endbound_ember.dawn.passive_melee";
            } else return;
            if (level < PASSIVE_LEVEL) {
                tooltip.add(Component.translatable("endbound_ember.dawn.passive_locked", PASSIVE_LEVEL)
                        .append(" ").append(Component.translatable(key)).withStyle(net.minecraft.ChatFormatting.GRAY));
            } else {
                tooltip.add(Component.translatable(key).withStyle(style -> style.withColor(SKILL_COLOR)));
            }
        }

        private static Component stat(String key, String... args) {
            return Component.translatable(key, (Object[]) args).withStyle(style -> style.withColor(STAT_COLOR));
        }

        /** 有空位时分别发放教程书和自选袋；独立袋子标记允许老玩家补领一次。 */
        @SubscribeEvent
        public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            giveInitialBooks(player);
        }

        /** 死亡重生会重建玩家实体，持久化数据不会自动继承，需手动搬运，否则会重复发放初始书。 */
        @SubscribeEvent
        public static void onClone(PlayerEvent.Clone event) {
            CompoundTag source = event.getOriginal().getPersistentData();
            CompoundTag target = event.getEntity().getPersistentData();
            if (source.getBoolean(GUIDE_RECEIVED_TAG)) target.putBoolean(GUIDE_RECEIVED_TAG, true);
            if (source.getBoolean(RECEIVED_TAG)) target.putBoolean(RECEIVED_TAG, true);
            if (source.getBoolean(BAG_RECEIVED_TAG)) target.putBoolean(BAG_RECEIVED_TAG, true);
        }

        @SubscribeEvent
        public static void deliverInitialBooksTick(PlayerTickEvent.Post event) {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            if (player.tickCount % 20 == 0) giveInitialBooks(player);
        }

        private static void giveInitialBooks(ServerPlayer player) {
            CompoundTag data = player.getPersistentData();
            boolean guideReceived = data.getBoolean(GUIDE_RECEIVED_TAG);
            boolean bagReceived = data.getBoolean(BAG_RECEIVED_TAG);
            if (guideReceived && bagReceived) return;

            if (!guideReceived) {
                ItemStack guideBook = EndboundEmber.createGuideBookForGift();
                if (!guideBook.isEmpty() && giveToSpareSlot(player, guideBook)) {
                    data.putBoolean(GUIDE_RECEIVED_TAG, true);
                }
            }
            if (!bagReceived) {
                ItemStack bag = new ItemStack(EndboundEmber.ENCHANTMENT_CHOICE_BAG.get());
                if (giveToSpareSlot(player, bag)) {
                    data.putBoolean(BAG_RECEIVED_TAG, true);
                    var server = player.getServer();
                    if (server != null) {
                        var advancement = server.getAdvancements().get(JOURNEY_ADVANCEMENT);
                        if (advancement != null) player.getAdvancements().award(advancement, JOURNEY_CRITERION);
                    }
                }
            }
        }

        /**
         * 自己找空位发放：先并入已有同类堆叠，再从背包主区末尾往前找空格，最后才占用快捷栏，
         * 避免抢先占掉其他模组开局物品常用的位置。没有任何空位时返回 false，交给每秒重试等玩家腾出空间。
         */
        private static boolean giveToSpareSlot(ServerPlayer player, ItemStack stack) {
            Inventory inventory = player.getInventory();
            // 0~8 为快捷栏，9~35 为主背包区
            for (int slot = 0; slot < 36; slot++) {
                ItemStack existing = inventory.getItem(slot);
                if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack)
                        && existing.getCount() < existing.getMaxStackSize()) {
                    int moved = Math.min(stack.getCount(), existing.getMaxStackSize() - existing.getCount());
                    existing.grow(moved);
                    stack.shrink(moved);
                    inventory.setChanged();
                    if (stack.isEmpty()) return true;
                }
            }
            for (int slot = 35; slot >= 9; slot--) {
                if (inventory.getItem(slot).isEmpty()) {
                    inventory.setItem(slot, stack);
                    return true;
                }
            }
            for (int slot = 8; slot >= 0; slot--) {
                if (inventory.getItem(slot).isEmpty()) {
                    inventory.setItem(slot, stack);
                    return true;
                }
            }
            return false;
        }
    }
}
