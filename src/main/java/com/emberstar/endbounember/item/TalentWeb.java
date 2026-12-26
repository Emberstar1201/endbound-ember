package com.emberstar.endbounember.item;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent.LivingVisibilityEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class TalentWeb {
    public static final int POINTS_PER_LEVEL = 5;
    public static final int COST = 5;
    public static final int NODE_COUNT = 41;
    public static final int CORE_NODE = 21;
    public static final long CORE_BIT = 1L << CORE_NODE;
    public static final int MAX_SCHEMES = 10;

    // 节点编号与参考图一致：上 11 战斗、右 24 生存、下 29 采集、左 23 探索。
    public static final long COMBAT = 1L << 11;
    public static final long SURVIVAL = 1L << 24;
    public static final long GATHERING = 1L << 29;
    public static final long EXPLORATION = 1L << 23;
    /** 探索最终天赋「绝处逢生」（原天涯，改为迅捷图标），强化钢筋铁骨。 */
    public static final long EXPLORATION_END = 1L << 22;
    public static final long COMBAT_APEX = 1L << 0;
    public static final long SURVIVAL_UNDYING = 1L << 17;
    public static final long GATHERING_CORE = 1L << 39;
    public static final long FINAL_TALENTS = COMBAT_APEX | SURVIVAL_UNDYING | EXPLORATION_END | GATHERING_CORE;
    public static final int MAX_FINAL_TALENTS = 2;

    // 第二圈节点：紧邻四个初始分支。
    public static final long COMBAT_EDGE = 1L << 6;
    public static final long COMBAT_RUSH = 1L << 9;
    public static final long COMBAT_SKYFALL = 1L << 10;
    public static final long SURVIVAL_FULL = 1L << 14;
    public static final long SURVIVAL_SHELTER = 1L << 19;
    public static final long SURVIVAL_WARMTH = 1L << 25;
    public static final long GATHERING_WOOD = 1L << 30;
    public static final long GATHERING_FISH = 1L << 31;
    public static final long GATHERING_DEEP = 1L << 34;
    public static final long EXPLORATION_SIGHT = 1L << 15;
    public static final long EXPLORATION_STEP = 1L << 18;
    public static final long EXPLORATION_STEALTH = 1L << 26;

    /** 节点连线，同时用于校验解锁前置（相邻节点至少解锁一个）；结构参考第五人格人格网的径向线性分支。 */
    public static final int[][] EDGES = {
            // 四条主轴：中心 → 初始天赋 → 第二圈 → 第三圈 → 最终天赋。
            {21, 11}, {11, 6}, {6, 1}, {1, 0},
            {21, 24}, {24, 19}, {19, 16}, {16, 17},
            {21, 29}, {29, 34}, {34, 38}, {38, 39},
            {21, 23}, {23, 18}, {18, 20}, {20, 22},
            // 每个对角小网有两个内圈起点，各只连向相邻主轴的一个初始天赋，再线性分叉出两个末端节点。
            // 东北：战斗/生存。
            {11, 9}, {9, 2}, {9, 5},
            {24, 14}, {14, 7}, {14, 12},
            // 西北：战斗/探索。
            {11, 10}, {10, 3}, {10, 4},
            {23, 15}, {15, 8}, {15, 13},
            // 东南：生存/采集。
            {24, 25}, {25, 27}, {25, 32},
            {29, 31}, {31, 36}, {31, 40},
            // 西南：探索/采集。
            {23, 26}, {26, 28}, {26, 33},
            {29, 30}, {30, 35}, {30, 37}
    };

    private static final String TAG_ROOT = "endbound_ember.talent_web";
    private static final String TAG_COUNT = TAG_ROOT + ".count";
    private static final String TAG_CURRENT = TAG_ROOT + ".current";
    private static final String TAG_POINTS = TAG_ROOT + ".points";
    private static final AttributeModifier ATTACK = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "talent_web_combat"),
            0.5, AttributeModifier.Operation.ADD_VALUE);
    private static final ResourceLocation COMBO_SPEED = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "talent_web_combat_rush");
    private static final String TAG_COMBO = TAG_ROOT + ".combo";
    private static final String TAG_LAST_HIT = TAG_ROOT + ".last_hit";
    private static final String TAG_SKYFALL = TAG_ROOT + ".skyfall_ready";
    private static final String TAG_UNDYING = TAG_ROOT + ".undying_ready";
    private static final String TAG_APEX = TAG_ROOT + ".apex_ready";
    private static final String TAG_TREASURE_PITY = TAG_ROOT + ".treasure_pity";
    private static final String TAG_XP_BONUS = TAG_ROOT + ".xp_bonus";
    /** 宝藏节点 36：打开自然生成战利品箱时额外掉落稀有战利品的基础概率。 */
    private static final float TREASURE_CHANCE = 0.10F;
    /** 宝藏节点 36 保底：累计开启到第 5 个战利品箱必定触发。 */
    private static final int TREASURE_PITY_LIMIT = 5;
    private static final ResourceKey<LootTable> TREASURE_LOOT_TABLE = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "chests/talent_treasure"));
    /** 采集最终天赋「丰饶之赐」：用正确工具采集方块时复制本次掉落的概率。 */
    private static final float CORE_DROP_CHANCE = 0.30F;
    /** 丰饶之赐额外掉落触发时给予的经验与生命恢复。 */
    private static final int CORE_DROP_XP = 2;
    private static final float CORE_DROP_HEAL = 2.0F;
    private static final int COMBO_WINDOW = 40;
    private static final TagKey<Block> ORES = BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "ores"));

    // 外围常驻属性按节点编号绑定，随当前方案一起装卸。
    private record Passive(int node, Holder<Attribute> attribute, AttributeModifier modifier) {
        private Passive(int node, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
            this(node, attribute, new AttributeModifier(ResourceLocation.fromNamespaceAndPath(
                    EndboundEmber.MODID, "talent_web_node_" + node), amount, operation));
        }
    }

    private static final List<Passive> OUTER_PASSIVES = List.of(
            new Passive(0, Attributes.ATTACK_DAMAGE, 0.30, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
            new Passive(1, Attributes.ATTACK_DAMAGE, 2.0, AttributeModifier.Operation.ADD_VALUE),
            new Passive(16, Attributes.KNOCKBACK_RESISTANCE, 0.25, AttributeModifier.Operation.ADD_VALUE),
            new Passive(20, Attributes.MOVEMENT_SPEED, 0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
            new Passive(28, Attributes.STEP_HEIGHT, 0.4, AttributeModifier.Operation.ADD_VALUE),
            new Passive(32, Attributes.ARMOR, 2.0, AttributeModifier.Operation.ADD_VALUE),
            new Passive(33, Attributes.SNEAKING_SPEED, 0.20, AttributeModifier.Operation.ADD_VALUE),
            new Passive(39, Attributes.BLOCK_BREAK_SPEED, 0.60, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
            new Passive(40, Attributes.LUCK, 1.0, AttributeModifier.Operation.ADD_VALUE));
    private static final AttributeModifier ATTACK_SPEED = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "talent_web_combat_edge"),
            0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttributeModifier MINING = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "talent_web_gathering"),
            0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttributeModifier MAX_HEALTH = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "talent_web_survival_full"),
            4.0, AttributeModifier.Operation.ADD_VALUE);
    private static final AttributeModifier MOVE_SPEED = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "talent_web_exploration_sight"),
            0.05, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private TalentWeb() {
    }

    private static String schemeKey(int index) {
        return TAG_ROOT + ".scheme." + index;
    }

    private static void ensureInit(ServerPlayer player) {
        CompoundTag tag = player.getPersistentData();
        if (tag.contains(TAG_COUNT)) return;

        // 兼容旧版单方案 int 掩码：把四个旧分支迁移到新节点编号并保留为方案 1。
        long migrated = CORE_BIT;
        if (tag.contains(TAG_ROOT)) {
            int legacy = tag.getInt(TAG_ROOT);
            if ((legacy & 1) != 0) migrated |= COMBAT;
            if ((legacy & 2) != 0) migrated |= SURVIVAL;
            if ((legacy & 4) != 0) migrated |= GATHERING;
            if ((legacy & 8) != 0) migrated |= EXPLORATION;
            tag.remove(TAG_ROOT);
        }
        tag.putInt(TAG_COUNT, 1);
        tag.putInt(TAG_CURRENT, 0);
        tag.putInt(TAG_POINTS, Config.TALENT_WEB_INITIAL_POINTS.get());
        tag.putLong(schemeKey(0), migrated);
    }

    public static int points(ServerPlayer player) {
        ensureInit(player);
        CompoundTag tag = player.getPersistentData();
        // 旧多方案存档缺少点数键时，按配置补齐一次；已有点数不受配置变更影响。
        if (!tag.contains(TAG_POINTS)) tag.putInt(TAG_POINTS, Config.TALENT_WEB_INITIAL_POINTS.get());
        return Math.max(0, tag.getInt(TAG_POINTS));
    }

    public static long unlocked(ServerPlayer player) {
        ensureInit(player);
        int current = current(player);
        return player.getPersistentData().getLong(schemeKey(current)) | CORE_BIT;
    }

    public static int count(ServerPlayer player) {
        ensureInit(player);
        return Mth.clamp(player.getPersistentData().getInt(TAG_COUNT), 1, MAX_SCHEMES);
    }

    public static int current(ServerPlayer player) {
        ensureInit(player);
        return Mth.clamp(player.getPersistentData().getInt(TAG_CURRENT), 0, MAX_SCHEMES - 1);
    }

    public static long[] schemes(ServerPlayer player) {
        ensureInit(player);
        CompoundTag tag = player.getPersistentData();
        long[] result = new long[MAX_SCHEMES];
        int count = count(player);
        for (int i = 0; i < count; i++) {
            result[i] = tag.getLong(schemeKey(i)) | CORE_BIT;
        }
        return result;
    }

    public static int remaining(long unlocked, int points) {
        // 中心节点始终点亮，不消耗点数；其余每个已解锁节点固定消耗 5 点。
        int spent = Long.bitCount(unlocked & ~CORE_BIT) * COST;
        return Math.max(0, points - spent);
    }

    public static boolean isFinalTalent(int node) {
        return (FINAL_TALENTS & (1L << node)) != 0;
    }

    /** 最终天赋同一方案最多点亮两个；非最终天赋返回 false。 */
    public static boolean finalTalentLimitReached(long mask, int node) {
        return isFinalTalent(node) && Long.bitCount(mask & FINAL_TALENTS) >= MAX_FINAL_TALENTS;
    }

    /** 未解锁节点必须与某个已解锁节点相邻才能解锁。 */
    private static boolean hasUnlockedNeighbor(long mask, int node) {
        for (int[] edge : EDGES) {
            if (edge[0] == node && (mask & (1L << edge[1])) != 0) return true;
            if (edge[1] == node && (mask & (1L << edge[0])) != 0) return true;
        }
        return false;
    }

    public static long unlock(ServerPlayer player, int node) {
        ensureInit(player);
        if (node < 0 || node >= NODE_COUNT || node == CORE_NODE) return unlocked(player);
        long mask = unlocked(player);
        long bit = 1L << node;
        if ((mask & bit) != 0 || remaining(mask, points(player)) < COST || !hasUnlockedNeighbor(mask, node)
                || finalTalentLimitReached(mask, node)) return mask;
        mask |= bit;
        saveCurrent(player, mask);
        applyAttributes(player);
        return mask;
    }

    /** 重置当前方案：只保留默认点亮的中心节点。 */
    public static void reset(ServerPlayer player) {
        ensureInit(player);
        saveCurrent(player, CORE_BIT);
        applyAttributes(player);
    }

    /** 新增方案页并切换过去；之前使用的方案保留在原位置。最多 10 页。 */
    public static boolean createScheme(ServerPlayer player) {
        ensureInit(player);
        CompoundTag tag = player.getPersistentData();
        int count = count(player);
        if (count >= MAX_SCHEMES) return false;
        int next = count;
        tag.putInt(TAG_COUNT, count + 1);
        tag.putInt(TAG_CURRENT, next);
        tag.putLong(schemeKey(next), CORE_BIT);
        applyAttributes(player);
        return true;
    }

    public static void switchScheme(ServerPlayer player, int index) {
        ensureInit(player);
        if (index < 0 || index >= count(player)) return;
        player.getPersistentData().putInt(TAG_CURRENT, index);
        applyAttributes(player);
    }

    private static void saveCurrent(ServerPlayer player, long mask) {
        player.getPersistentData().putLong(schemeKey(current(player)), mask | CORE_BIT);
    }

    public static boolean has(ServerPlayer player, long talent) {
        return (unlocked(player) & talent) != 0;
    }

    private static boolean has(long mask, int node) {
        return (mask & (1L << node)) != 0;
    }

    public static float skyfallAttackStrength(ServerPlayer player, float strength) {
        if (strength >= 1.0F || player.onGround() || player.isInWater() || player.onClimbable()
                || player.isPassenger() || player.getAbilities().flying || player.isFallFlying()
                || !has(player, COMBAT_SKYFALL)) return strength;
        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();
        if (now < data.getLong(TAG_SKYFALL) || player.getRandom().nextFloat() >= 0.20F) return strength;
        data.putLong(TAG_SKYFALL, now + 160);
        return 1.0F;
    }

    private static void clearCombo(ServerPlayer player) {
        player.getPersistentData().remove(TAG_COMBO);
        player.getAttribute(Attributes.ATTACK_SPEED).removeModifier(COMBO_SPEED);
    }

    private static void applyAttributes(ServerPlayer player) {
        long mask = unlocked(player);
        setModifier(player, Attributes.ATTACK_DAMAGE, ATTACK, (mask & COMBAT) != 0);
        if ((mask & COMBAT_RUSH) == 0) clearCombo(player);
        setModifier(player, Attributes.ATTACK_SPEED, ATTACK_SPEED, (mask & COMBAT_EDGE) != 0);
        setModifier(player, Attributes.BLOCK_BREAK_SPEED, MINING, (mask & GATHERING) != 0);
        setModifier(player, Attributes.MAX_HEALTH, MAX_HEALTH, (mask & SURVIVAL_FULL) != 0);
        setModifier(player, Attributes.MOVEMENT_SPEED, MOVE_SPEED, (mask & EXPLORATION_SIGHT) != 0);
        for (Passive passive : OUTER_PASSIVES) {
            setModifier(player, passive.attribute(), passive.modifier(), has(mask, passive.node()));
        }
    }

    private static void setModifier(ServerPlayer player, Holder<Attribute> attribute,
                                    AttributeModifier modifier, boolean active) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        AttributeModifier existing = instance.getModifier(modifier.id());
        if (existing != null) instance.removeModifier(existing);
        if (active) instance.addOrUpdateTransientModifier(modifier);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearCombo(player);
            applyAttributes(player);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer original && event.getEntity() instanceof ServerPlayer player) {
            ensureInit(original);
            CompoundTag from = original.getPersistentData();
            CompoundTag to = player.getPersistentData();
            to.putInt(TAG_COUNT, from.getInt(TAG_COUNT));
            to.putInt(TAG_CURRENT, from.getInt(TAG_CURRENT));
            to.putInt(TAG_POINTS, from.getInt(TAG_POINTS));
            to.putLong(TAG_SKYFALL, from.getLong(TAG_SKYFALL));
            to.putLong(TAG_UNDYING, from.getLong(TAG_UNDYING));
            to.putLong(TAG_APEX, from.getLong(TAG_APEX));
            to.putInt(TAG_TREASURE_PITY, from.getInt(TAG_TREASURE_PITY));
            to.putFloat(TAG_XP_BONUS, from.getFloat(TAG_XP_BONUS));
            for (int i = 0; i < MAX_SCHEMES; i++) {
                if (from.contains(schemeKey(i))) to.putLong(schemeKey(i), from.getLong(schemeKey(i)));
            }
            applyAttributes(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) applyAttributes(player);
    }

    @SubscribeEvent
    public static void onLevelChange(PlayerXpEvent.LevelChange event) {
        if (event.getLevels() > 0 && event.getEntity() instanceof ServerPlayer player) {
            ensureInit(player);
            CompoundTag tag = player.getPersistentData();
            tag.putInt(TAG_POINTS, points(player) + event.getLevels() * POINTS_PER_LEVEL);
        }
    }

    /** 探索根节点 23：全部经验来源 +10%，用小数余量累计避免小额经验被取整吞掉。 */
    @SubscribeEvent
    public static void onXpChange(PlayerXpEvent.XpChange event) {
        if (event.isCanceled() || event.getAmount() <= 0) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || (unlocked(player) & EXPLORATION) == 0) return;
        CompoundTag data = player.getPersistentData();
        float bonus = event.getAmount() * 0.10F + data.getFloat(TAG_XP_BONUS);
        int extra = (int) bonus;
        data.putFloat(TAG_XP_BONUS, bonus - extra);
        if (extra > 0) event.setAmount(event.getAmount() + extra);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (target instanceof ServerPlayer player) {
            long mask = unlocked(player);
            if ((mask & SURVIVAL) != 0) event.setNewDamage(event.getNewDamage() * 0.98F);
            if ((mask & SURVIVAL_SHELTER) != 0) event.setNewDamage(event.getNewDamage() * 0.97F);
            if (has(mask, 3) && event.getSource().is(DamageTypeTags.IS_PROJECTILE)) {
                event.setNewDamage(event.getNewDamage() * 0.85F);
            }
        }
        // 烬锋处决：近战或玩家射出的箭命中低血量目标且原本不致命时放大本次伤害。
        boolean apexHit = event.getSource().is(DamageTypes.PLAYER_ATTACK) || event.getSource().is(DamageTypes.ARROW);
        if (target instanceof Mob && target.getHealth() <= target.getMaxHealth() * 0.40F
                && event.getNewDamage() > 0.0F && event.getNewDamage() < target.getHealth() + target.getAbsorptionAmount()
                && apexHit && event.getSource().getEntity() instanceof ServerPlayer attacker && has(attacker, COMBAT_APEX)) {
            long now = attacker.level().getGameTime();
            CompoundTag data = attacker.getPersistentData();
            if (now >= data.getLong(TAG_APEX)) {
                data.putLong(TAG_APEX, now + 80);
                float damage = event.getNewDamage();
                event.setNewDamage(damage + Math.min(damage, 24.0F));
            }
        }
        if (event.getSource().is(DamageTypes.ARROW)
                && event.getSource().getDirectEntity() instanceof AbstractArrow arrow
                && event.getSource().getEntity() instanceof ServerPlayer attacker) {
            long mask = unlocked(attacker);
            ItemStack weapon = arrow.getWeaponItem();
            if (weapon != null && ((has(mask, 2) && weapon.getItem() instanceof BowItem)
                    || (has(mask, 5) && weapon.getItem() instanceof CrossbowItem))) {
                event.setNewDamage(event.getNewDamage() * 1.20F);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCriticalHit(CriticalHitEvent event) {
        if (event.isCriticalHit() && event.getEntity() instanceof ServerPlayer player && !player.onGround()
                && has(player, COMBAT_SKYFALL)) {
            event.setDamageMultiplier(Math.max(2.5F, event.getDamageMultiplier()));
        }
    }

    @SubscribeEvent
    public static void onHit(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0.0F || !(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        long mask = unlocked(player);
        if (has(mask, 13) && event.getEntity() instanceof Mob mob) {
            mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0), player);
        }
        if ((mask & COMBAT_RUSH) == 0 || !event.getSource().is(DamageTypes.PLAYER_ATTACK)
                || event.getSource().getDirectEntity() != player) return;
        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();
        if (data.contains(TAG_COMBO) && now == data.getLong(TAG_LAST_HIT)) return;
        int combo = now - data.getLong(TAG_LAST_HIT) <= COMBO_WINDOW ? data.getInt(TAG_COMBO) : 0;
        combo = Math.min(combo + 1, 5);
        data.putLong(TAG_LAST_HIT, now);
        data.putInt(TAG_COMBO, combo);
        // 冷却 = 20 / 攻速。按冷却比例换算，满层才是真正缩短 75%。
        player.getAttribute(Attributes.ATTACK_SPEED).addOrUpdateTransientModifier(new AttributeModifier(
                COMBO_SPEED, 1.0 / (1.0 - combo * 0.15) - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    @SubscribeEvent
    public static void onShieldBlock(LivingShieldBlockEvent event) {
        if (!event.getBlocked() || event.getBlockedDamage() <= 0.0F
                || !(event.getEntity() instanceof ServerPlayer player)) return;
        long mask = unlocked(player);
        if (has(mask, 16)) event.setShieldDamage(event.shieldDamage() * 0.5F);
        if (has(mask, 4) && event.getDamageSource().getDirectEntity() instanceof LivingEntity attacker
                && attacker != player) {
            attacker.knockback(0.7, player.getX() - attacker.getX(), player.getZ() - attacker.getZ());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !has(player, SURVIVAL_UNDYING)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        long now = player.level().getGameTime();
        if (now < player.getPersistentData().getLong(TAG_UNDYING)) return;
        player.getPersistentData().putLong(TAG_UNDYING, now + 3600);
        player.setHealth(player.getMaxHealth() * 0.50F);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 2));
        event.setCanceled(true);
        player.displayClientMessage(Component.translatable("gui.endbound_ember.talent_web.survival_undying.title"), true);
    }

    @SubscribeEvent
    public static void onItemFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        long mask = unlocked(player);
        if (has(mask, 12) && event.getItem().is(Items.POTION)) player.heal(2.0F);
        if (has(mask, 27) && event.getItem().is(Items.MILK_BUCKET)) {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 0));
        }
    }

    @SubscribeEvent
    public static void onVisibility(LivingVisibilityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLookingEntity() instanceof Mob)
                || !has(player, EXPLORATION_STEALTH)) return;
        AABB body = player.getBoundingBox().deflate(0.01);
        CollisionContext collision = CollisionContext.of(player);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(body.minX, body.minY, body.minZ),
                BlockPos.containing(body.maxX, body.maxY, body.maxZ))) {
            BlockState state = player.level().getBlockState(pos);
            if (!state.isAir() && state.getFluidState().isEmpty() && state.getCollisionShape(player.level(), pos, collision).isEmpty()) {
                event.modifyVisibility(0.40);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onBlockDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer player)) return;
        long mask = unlocked(player);
        BlockState state = event.getState();
        if (state.is(ORES) && has(mask, 38)) {
            event.setDroppedExperience(event.getDroppedExperience() * 2);
        }
        // 只奖励矿石产物和成熟作物，且不复制任何方块物品，阻断普通方块放置后重复挖掘的收益循环。
        boolean harvestable = state.is(ORES)
                || state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state);
        if ((mask & GATHERING_CORE) != 0 && harvestable && event.getTool().isCorrectToolForDrops(state)
                && player.getRandom().nextFloat() < CORE_DROP_CHANCE) {
            boolean duplicated = false;
            List<ItemEntity> drops = event.getDrops();
            for (ItemEntity drop : List.copyOf(drops)) {
                ItemStack stack = drop.getItem();
                if (stack.isEmpty()) continue;
                if (stack.getItem() instanceof BlockItem) continue;
                drops.add(new ItemEntity(event.getLevel(), drop.getX(), drop.getY(), drop.getZ(), stack.copy()));
                duplicated = true;
            }
            if (duplicated) {
                player.giveExperiencePoints(CORE_DROP_XP);
                if (player.getHealth() < player.getMaxHealth()) player.heal(CORE_DROP_HEAL);
            }
        }
        boolean extraLog = has(mask, 35) && state.is(BlockTags.LOGS);
        boolean extraCrop = has(mask, 37) && state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state);
        if ((!extraLog && !extraCrop) || player.getRandom().nextFloat() >= 0.25F) return;
        List<ItemEntity> drops = event.getDrops();
        for (ItemEntity drop : List.copyOf(drops)) {
            drops.add(new ItemEntity(event.getLevel(), drop.getX(), drop.getY(), drop.getZ(), drop.getItem().copy()));
        }
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && (unlocked(player) & EXPLORATION_STEP) != 0) {
            event.setDamageMultiplier(event.getDamageMultiplier() * 0.5F);
        }
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        long mask = unlocked(player);
        ItemStack tool = player.getMainHandItem();
        if ((mask & GATHERING_WOOD) != 0 && tool.getItem() instanceof AxeItem) {
            event.setNewSpeed(event.getNewSpeed() * 1.5F);
        }
        if ((mask & GATHERING_DEEP) != 0 && tool.getItem() instanceof PickaxeItem) {
            event.setNewSpeed(event.getNewSpeed() * 1.5F);
        }
    }

    /**
     * 宝藏节点 36：开启自然生成的战利品箱后追加一份稀有战利品。
     * <p>每次开箱计数一次，基础概率 {@link #TREASURE_CHANCE}；累计到第 {@link #TREASURE_PITY_LIMIT}
     * 个箱子必定触发，触发后计数清零。奖励优先放进箱内空槽，箱子已满则掉落在箱口。</p>
     */
    public static void onLootChestOpened(ServerPlayer player, RandomizableContainer container) {
        if (!has(player, 36)) return;
        CompoundTag data = player.getPersistentData();
        int opened = data.getInt(TAG_TREASURE_PITY) + 1;
        boolean triggered = opened >= TREASURE_PITY_LIMIT || player.getRandom().nextFloat() < TREASURE_CHANCE;
        if (!triggered) {
            data.putInt(TAG_TREASURE_PITY, opened);
            return;
        }
        data.putInt(TAG_TREASURE_PITY, 0);
        if (!(container.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = container.getBlockPos();
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withOptionalParameter(LootContextParams.THIS_ENTITY, player)
                .withLuck(player.getLuck())
                .create(LootContextParamSets.CHEST);
        LootTable table = level.getServer().reloadableRegistries().getLootTable(TREASURE_LOOT_TABLE);
        for (ItemStack stack : table.getRandomItems(params)) {
            if (stack.isEmpty()) continue;
            boolean stored = false;
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (container.getItem(slot).isEmpty()) {
                    container.setItem(slot, stack);
                    stored = true;
                    break;
                }
            }
            if (!stored) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            }
        }
        player.displayClientMessage(Component.translatable("gui.endbound_ember.talent_web.gathering_treasure.trigger"), true);
        level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag data = player.getPersistentData();
        if (data.contains(TAG_COMBO) && player.level().getGameTime() - data.getLong(TAG_LAST_HIT) > COMBO_WINDOW) {
            clearCombo(player);
        }
        if (player.tickCount % 20 != 0) return;
        long mask = unlocked(player);
        if (has(mask, 8) && player.level().getMaxLocalRawBrightness(player.blockPosition()) <= 7) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false));
        }
        // 再生：饥饿值未满时每 2 秒恢复 2 点生命。
        if (player.tickCount % 40 == 0 && has(mask, 7)
                && player.getFoodData().getFoodLevel() < 20) player.heal(2.0F);
        if (player.tickCount % 100 != 0) return;
        if ((mask & SURVIVAL_WARMTH) != 0 && player.getHealth() < player.getMaxHealth()) player.heal(1.0F);
    }
}
