package com.emberstar.endbounember.item;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.CuriosCompat;
import com.emberstar.endbounember.compat.TrinketEffects;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.world.TimeTurbulenceLevels;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 光环通用事件（星尘、时光、生命光环共享），各自的专属被动分别判定：
 * <p>
 * <b>星尘光环</b>：虚无中的微光（移动光源 + 攻击速度 +250%）、创造模式飞行、99% 全伤害减伤、
 * 生物强制中立、免疫虚空 / 真实伤害、致命伤免死、星海锚定（万法皆通星之魔女二阶段不再被放逐回主世界），
 * 以及星之魔女虚空招式（虚空相位追加伤害、星影斩击、星影长矛追加伤害、掌中黑洞脉冲与爆炸）的独立 99% 减伤。
 * <br>
 * <b>时光光环</b>：创造模式飞行、50% 伤害减伤、维度传送轮盘（见 {@code TimeTurbulenceLevels}）。
 * <p>
 * <b>生命光环</b>：仅共用飞行、惩罚免疫与受攻击后可报复的中立；生命与效果免疫见 {@link LifeHaloEvents}。
 * <p>
 * <b>三者共有</b>：挖掘惩罚（水下 / 悬空）免疫、移动减速效果与负向移速修饰符清除。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class StardustWitchHaloEvents {
    /** 星尘光环 soulless heart：伤害减免至原来的 1%（99% 减伤） */
    private static final float STARDUST_DAMAGE_MULTIPLIER = 0.01F;
    /** 时光光环：伤害减免至原来的 50% */
    private static final float TIME_DAMAGE_MULTIPLIER = 0.5F;

    /** 万法皆通模组 ID 与星之魔女实体 ID；仅用于软联动识别，不建立硬依赖。 */
    private static final String MAID_SPELL_MOD_ID = "touhou_little_maid_spell";
    private static final ResourceLocation STELLAR_WITCH_ID =
            ResourceLocation.fromNamespaceAndPath(MAID_SPELL_MOD_ID, "stellar_witch");
    /** 星海锚定触发提示的节流间隔（tick），避免二阶段多段攻击连续刷屏。 */
    private static final long STELLAR_ANCHOR_NOTICE_INTERVAL = 60L;
    private static final Map<UUID, Long> STELLAR_ANCHOR_NOTICE_TICKS = new ConcurrentHashMap<>();
    /** 反射缓存的星之魔女阶段与战斗状态方法，万法皆通未安装或 API 变化时保持为空。 */
    private static Class<?> stellarWitchClass;
    private static Method stellarWitchPhaseTwoMethod;
    private static Method stellarWitchBattleActiveMethod;

    /** 虚无中的微光：攻击恢复速度 +250% 的属性修饰符标识（仅星尘光环） */
    private static final ResourceLocation ATTACK_SPEED_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "stardust_witch_halo_swiftness");
    /** 移动光源同时记录维度，避免跨维度后按相同坐标误删其他世界的光源。 */
    private static final Map<UUID, HaloLight> HALO_LIGHT_POSITIONS = new ConcurrentHashMap<>();

    private record HaloLight(ResourceKey<Level> dimension, BlockPos pos) {
    }

    /** 每只 Mob 独立记录实际伤害它的攻击者 UUID，不把中立扩展给佩戴者的宠物。 */
    private static final String PROVOKED_ATTACKERS = "EndboundEmberHaloProvokedAttackers";
    /** 目标仍在可见交战范围内时续期，脱战后 30 秒恢复中立。 */
    private static final long PROVOCATION_TIMEOUT = 600L;

    /** 飞行：佩戴者当前是否处于「光环授予飞行」状态（三种光环共用同一份状态） */
    private static final String FLIGHT_GRANTED = "EndboundEmberHaloFlightGranted";
    /** 飞行：授予飞行前是否本来就能飞（创造模式等） */
    private static final String FLIGHT_PREV_MAYFLY = "EndboundEmberHaloFlightPrevMayfly";
    /** 飞行：授予飞行前是否正在飞 */
    private static final String FLIGHT_PREV_FLYING = "EndboundEmberHaloFlightPrevFlying";

    private StardustWitchHaloEvents() {
    }

    // ===== 光环判定助手 =====
    /** 玩家保留头盔栏 / Curios 判定；受支持同伴额外检查背包或女仆饰品舱。 */
    public static boolean wearingStardustHalo(LivingEntity entity) {
        if (entity instanceof Player player) {
            if (player.getItemBySlot(EquipmentSlot.HEAD).is(EndboundEmber.STARDUST_WITCH_HALO.get())) {
                return true;
            }
            return ModList.get().isLoaded("curios")
                    && CuriosCompat.isEquipped(player, EndboundEmber.STARDUST_WITCH_HALO.get());
        }
        return TrinketEffects.isSupportedWearer(entity)
                && (entity.getItemBySlot(EquipmentSlot.HEAD).is(EndboundEmber.STARDUST_WITCH_HALO.get())
                        || TrinketEffects.wears(entity, EndboundEmber.STARDUST_WITCH_HALO.get()));
    }

    /** 生命光环独立判定；只有明确接入的共享被动生效，不获得星尘减伤、免死或时光技能。 */
    public static boolean wearingLifeHalo(LivingEntity entity) {
        if (entity instanceof Player player) {
            if (player.getItemBySlot(EquipmentSlot.HEAD).is(EndboundEmber.LIFE_HALO.get())) {
                return true;
            }
            return ModList.get().isLoaded("curios")
                    && CuriosCompat.isEquipped(player, EndboundEmber.LIFE_HALO.get());
        }
        return TrinketEffects.isSupportedWearer(entity)
                && (entity.getItemBySlot(EquipmentSlot.HEAD).is(EndboundEmber.LIFE_HALO.get())
                        || TrinketEffects.wears(entity, EndboundEmber.LIFE_HALO.get()));
    }

    /** 时光光环同样支持同伴头盔栏、少女背包和女仆饰品舱。 */
    public static boolean wearingTimeHalo(LivingEntity entity) {
        if (entity instanceof Player player) {
            return TimeTurbulenceLevels.wearsTimeHalo(player);
        }
        return TrinketEffects.isSupportedWearer(entity)
                && (entity.getItemBySlot(EquipmentSlot.HEAD).is(EndboundEmber.TIME_HALO.get())
                        || TrinketEffects.wears(entity, EndboundEmber.TIME_HALO.get()));
    }

    /** 只供飞行、挖掘与减速惩罚共用，不能用于伤害减免或技能判定。 */
    private static boolean wearingAnyHalo(LivingEntity entity) {
        return wearingStardustHalo(entity) || wearingTimeHalo(entity) || wearingLifeHalo(entity);
    }

    // ===== 直面于虚无（仅星尘光环）：免疫虚空伤害与真实伤害；坠落虚空送回最近的重生点 =====
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (wearingStardustHalo(entity)) {
            if (event.getSource().is(DamageTypes.FELL_OUT_OF_WORLD)) {
                // 星之魔女虚空招式独立 99% 减伤：万法皆通的星之魔女有部分招式以 fell_out_of_world 结算，
                // 不会经过下方通用 99% 减伤分支（原本会被当作虚空伤害整段取消并触发传送/星海锚定）。
                // 这里单独识别这些招式（虚空相位追加、星影斩击、星影长矛追加、掌中黑洞脉冲与爆炸），
                // 改为独立乘算 1% 伤害，且不再把玩家送回重生点。
                if (isStellarWitchAttack(event.getSource())) {
                    event.setAmount(event.getAmount() * STARDUST_DAMAGE_MULTIPLIER);
                    if (entity instanceof ServerPlayer serverPlayer && isStellarWitchPhaseTwoAttack(event.getSource())) {
                        notifyStellarWitchAnchor(serverPlayer);
                    }
                    return;
                }
                event.setCanceled(true);
                if (entity instanceof ServerPlayer serverPlayer) {
                    // 星海锚定：星之魔女二阶段的虚空攻击会借「跌落虚空送回重生点」的庇护规则把玩家送离星海。
                    // 未被上方识别的星之魔女虚空伤害仍保留虚空免疫，不再触发送往重生点（通常是主世界）的传送。
                    if (isStellarWitchPhaseTwoAttack(event.getSource())) {
                        notifyStellarWitchAnchor(serverPlayer);
                        return;
                    }
                    returnToNearestSpawn(serverPlayer);
                } else if (entity instanceof ZombieGirl girl) {
                    returnGirlToOwner(girl);
                }
                // 女仆没有在此确认可用的安全传送 API，继续保留虚空免疫。
                return;
            }
            // 真实伤害：绕过护甲、抗性、无敌帧的伤害类型一律无效（含 generic_kill 等强制击杀伤害）
            if (event.getSource().is(DamageTypeTags.BYPASSES_ARMOR)
                    || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                    || event.getSource().is(DamageTypeTags.BYPASSES_EFFECTS)
                    || event.getSource().is(DamageTypeTags.BYPASSES_RESISTANCE)
                    || event.getSource().is(DamageTypes.GENERIC_KILL)) {
                event.setCanceled(true);
                return;
            }
            // 饰品减伤先于原版护甲、抗性和保护附魔结算。
            event.setAmount(event.getAmount() * STARDUST_DAMAGE_MULTIPLIER);
        }

        if (wearingTimeHalo(entity)) {
            // 不同来源的减伤独立叠乘；类型免疫仍在上方提前返回。
            event.setAmount(event.getAmount() * TIME_DAMAGE_MULTIPLIER);
        }
    }

    /** 致命免伤在持剑星火不灭之后处理，且必须计入尚未扣除的吸收生命。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onLethalDamage(LivingDamageEvent.Pre event) {
        LivingEntity entity = event.getEntity();
        if (wearingStardustHalo(entity) && event.getNewDamage() > 0.0F
                && Math.max(0.0F, event.getNewDamage() - entity.getAbsorptionAmount()) >= entity.getHealth()) {
            event.setNewDamage(0.0F);
        }
    }

    // ===== 存在的意义？（仅星尘光环）：兜底免死，拦截 setHealth(0)/kill() 等强制击杀 =====
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide) {
            clearTrackedLight(event.getEntity(), event.getEntity().level());
        }
        if (!wearingStardustHalo(event.getEntity())) {
            return;
        }
        event.setCanceled(true);
        event.getEntity().setHealth(event.getEntity().getMaxHealth());
    }

    // ===== 星尘保留原中立规则；生命使用实际伤害后的独立挑衅记录 =====
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity newTarget = event.getNewAboutToBeSetTarget();
        if (newTarget == null) return;
        if (event.getEntity() instanceof Anahita boss && boss.isActiveChallenger(newTarget)) return;
        if (wearingStardustHalo(newTarget)) {
            if (!(event.getEntity() instanceof Mob mob) || !isProvokedBy(mob, newTarget)) {
                event.setNewAboutToBeSetTarget(null);
            }
        } else if (event.getEntity() instanceof Mob mob && isLifeHaloNeutralTo(mob, newTarget)) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    @SubscribeEvent
    public static void onLivingPreTick(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof Mob mob && !mob.level().isClientSide) {
            updateLifeNeutrality(mob);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(EntityTickEvent.Post event) {
        LivingEntity entity = event.getEntity() instanceof LivingEntity living ? living : null;
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        if (!(entity instanceof Player) && TrinketEffects.isSupportedWearer(entity)) {
            if (entity.isAlive()) {
                boolean stardust = wearingStardustHalo(entity);
                boolean time = wearingTimeHalo(entity);
                boolean life = wearingLifeHalo(entity);
                boolean amulet = TrinketEffects.wears(entity, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get());
                // 同伴只维护被动效果；玩家创造飞行不改写同伴原有的寻路与移动控制。
                updatePenaltyClearing(entity, stardust || time || life || amulet);
                updateHaloLight(entity, stardust || amulet);
                updateAttackSpeed(entity, stardust);
            } else {
                clearTrackedLight(entity, entity.level());
                updateAttackSpeed(entity, false);
            }
        }
        if (entity instanceof Mob mob) {
            // 星尘保持原来的 tick 目标清理，不接入生命环的 Brain 与超时机制。
            LivingEntity target = mob.getTarget();
            if (target != null && !(mob instanceof Anahita boss && boss.isActiveChallenger(target))
                    && wearingStardustHalo(target) && !isProvokedBy(mob, target)) {
                mob.setTarget(null);
            }
            updateLifeNeutrality(mob);
        }
    }

    /** 原有星尘受击规则保留；生命光环不从此入口取消攻击或 PvP。 */
    @SubscribeEvent
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (!wearingStardustHalo(victim) || event.getSource().getEntity() == victim) {
            return;
        }
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != victim) {
            if (attacker instanceof Mob mob && isProvokedBy(mob, victim)) {
                return;
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDamageApplied(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        // 护盾挡下或被取消的攻击不算挑衅；实际扣血或消耗吸收生命后才记账。
        if (victim.level().isClientSide || !(event.getNewDamage() > 0.0F
                || event.getReduction(net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction.ABSORPTION) > 0.0F)) {
            return;
        }
        if (victim instanceof Mob mob && event.getSource().getEntity() instanceof LivingEntity attacker
                && attacker != victim && wearingLifeHalo(attacker)) {
            CompoundTag attackers = mob.getPersistentData().getCompound(PROVOKED_ATTACKERS);
            attackers.putLong(attacker.getUUID().toString(), mob.level().getGameTime() + PROVOCATION_TIMEOUT);
            mob.getPersistentData().put(PROVOKED_ATTACKERS, attackers);
        }
        if (event.getSource().getEntity() instanceof Mob mob && wearingLifeHalo(victim)
                && isLifeProvokedBy(mob, victim)) {
            // 还击造成实际伤害时延长已有交战，不会凭空授权未经挑衅的 Mob 攻击。
            mob.getPersistentData().getCompound(PROVOKED_ATTACKERS).putLong(
                    victim.getUUID().toString(), mob.level().getGameTime() + PROVOCATION_TIMEOUT);
        }
    }

    /** 生命专属目标过滤；不授予星尘任何新的独立技能豁免，也不取消伤害或 PvP。 */
    static boolean isLifeHaloNeutralTo(Mob mob, LivingEntity target) {
        return mob != target && !(mob instanceof Anahita boss && boss.isActiveChallenger(target))
                && wearingLifeHalo(target) && !isLifeProvokedBy(mob, target);
    }

    /** 星尘沿用旧的两个临时引用判据，不使用生命光环的 NBT 挑衅或超时规则。 */
    private static boolean isProvokedBy(Mob mob, LivingEntity haloWearer) {
        return mob.getLastHurtByMob() == haloWearer || mob.getLastHurtMob() == haloWearer;
    }

    private static boolean isLifeProvokedBy(Mob mob, LivingEntity haloWearer) {
        CompoundTag attackers = mob.getPersistentData().getCompound(PROVOKED_ATTACKERS);
        String key = haloWearer.getUUID().toString();
        long now = mob.level().getGameTime();
        if (attackers.getLong(key) <= now) {
            attackers.remove(key);
            return false;
        }
        var brain = mob.getBrain();
        boolean activelyTargeting = mob.getTarget() == haloWearer
                || (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                        && brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == haloWearer);
        var followRange = mob.getAttribute(Attributes.FOLLOW_RANGE);
        double range = followRange == null ? 32.0D : Math.max(16.0D, followRange.getValue());
        if (activelyTargeting && haloWearer.isAlive() && haloWearer.level() == mob.level()
                && mob.distanceToSqr(haloWearer) <= range * range && mob.hasLineOfSight(haloWearer)) {
            attackers.putLong(key, now + PROVOCATION_TIMEOUT);
        }
        return true;
    }

    private static void updateLifeNeutrality(Mob mob) {
        LivingEntity target = mob.getTarget();
        boolean clearedAttack = target != null && isLifeHaloNeutralTo(mob, target);
        if (clearedAttack) {
            mob.setTarget(null);
        }
        // Brain 的记忆并不一定注册在所有 Mob 上；先检查再读，避免普通怪物崩溃。
        clearedAttack |= clearNeutralMemory(mob, MemoryModuleType.ATTACK_TARGET);
        clearNeutralMemory(mob, MemoryModuleType.HURT_BY_ENTITY);
        clearNeutralMemory(mob, MemoryModuleType.NEAREST_ATTACKABLE);
        clearNeutralMemory(mob, MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYER);
        clearNeutralMemory(mob, MemoryModuleType.NEAREST_TARGETABLE_PLAYER_NOT_WEARING_GOLD);
        clearNeutralMemory(mob, MemoryModuleType.ROAR_TARGET);
        var brain = mob.getBrain();
        if (brain.hasMemoryValue(MemoryModuleType.ANGRY_AT) && mob.level() instanceof ServerLevel level) {
            UUID angryAt = brain.getMemory(MemoryModuleType.ANGRY_AT).orElse(null);
            if (angryAt != null && level.getEntity(angryAt) instanceof LivingEntity angryTarget
                    && isLifeHaloNeutralTo(mob, angryTarget)) {
                brain.eraseMemory(MemoryModuleType.ANGRY_AT);
            }
        }
        if (clearedAttack && mob.getTarget() == null) {
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            mob.getNavigation().stop();
        }
        if (mob.tickCount % 20 == 0 && mob.getPersistentData().contains(PROVOKED_ATTACKERS)) {
            CompoundTag attackers = mob.getPersistentData().getCompound(PROVOKED_ATTACKERS);
            long now = mob.level().getGameTime();
            for (String key : new ArrayList<>(attackers.getAllKeys())) {
                if (attackers.getLong(key) <= now) attackers.remove(key);
            }
            if (attackers.isEmpty()) mob.getPersistentData().remove(PROVOKED_ATTACKERS);
        }
    }

    private static <T extends LivingEntity> boolean clearNeutralMemory(Mob mob, MemoryModuleType<T> memory) {
        var brain = mob.getBrain();
        if (!brain.hasMemoryValue(memory)) return false;
        T target = brain.getMemory(memory).orElse(null);
        if (target == null || !isLifeHaloNeutralTo(mob, target)) return false;
        brain.eraseMemory(memory);
        return true;
    }

    // ===== 每 tick 维护：飞行（三光环）、光源（仅星尘）、攻击速度（仅星尘）、惩罚免疫（三光环） =====
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        boolean stardust = wearingStardustHalo(player);
        boolean time = wearingTimeHalo(player);
        boolean life = wearingLifeHalo(player);
        boolean amulet = AnahitaFirstlightLiddellItem.isEquipped(player);
        boolean any = stardust || time || life;

        updateFlight(player, any);
        // 惩罚免疫：光环或上位护符任一佩戴即可
        updatePenaltyClearing(player, any || amulet);
        // 上位护符同样提供随身照明，与光环共用同一份光源跟踪
        updateHaloLight(player, stardust || amulet);
        updateAttackSpeed(player, stardust);
    }

    /**
     * 创造模式飞行：三种光环均可授予。摘下全部光环后恢复原状态。
     * <p>
     * 创造与旁观模式的飞行由原版管理，这里不覆盖其状态，避免摘下光环后把创造模式的飞行能力一并收回。
     */
    private static void updateFlight(Player player, boolean wearing) {
        CompoundTag data = player.getPersistentData();
        boolean granted = data.getBoolean(FLIGHT_GRANTED);

        if (player.isCreative() || player.isSpectator()) {
            if (granted) {
                data.remove(FLIGHT_GRANTED);
                data.remove(FLIGHT_PREV_MAYFLY);
                data.remove(FLIGHT_PREV_FLYING);
            }
            return;
        }

        if (wearing && !granted) {
            data.putBoolean(FLIGHT_PREV_MAYFLY, player.getAbilities().mayfly);
            data.putBoolean(FLIGHT_PREV_FLYING, player.getAbilities().flying);
            data.putBoolean(FLIGHT_GRANTED, true);
        }

        if (wearing) {
            if (!player.getAbilities().mayfly) {
                player.getAbilities().mayfly = true;
                player.onUpdateAbilities();
            }
            return;
        }

        if (granted) {
            if (!data.getBoolean(FLIGHT_PREV_MAYFLY)) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
            data.remove(FLIGHT_GRANTED);
            data.remove(FLIGHT_PREV_MAYFLY);
            data.remove(FLIGHT_PREV_FLYING);
        }
    }

    /**
     * 惩罚免疫：清除挖掘疲劳、缓慢等原版负面移速 / 挖掘减速效果，
     * 以及任何负向的 MOVEMENT_SPEED 属性修饰符（药水、模组等来源）。
     */
    private static void updatePenaltyClearing(LivingEntity entity, boolean wearing) {
        if (!wearing) {
            return;
        }
        if (entity.hasEffect(MobEffects.DIG_SLOWDOWN)) {
            entity.removeEffect(MobEffects.DIG_SLOWDOWN);
        }
        if (entity.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
            entity.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
        AttributeInstance moveSpeed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (moveSpeed != null) {
            List<ResourceLocation> negatives = new ArrayList<>();
            for (AttributeModifier modifier : moveSpeed.getModifiers()) {
                if (modifier.amount() < 0.0D && !Anahita.isChallengeControlModifier(modifier.id())) {
                    negatives.add(modifier.id());
                }
            }
            for (ResourceLocation id : negatives) {
                moveSpeed.removeModifier(id);
            }
        }
    }

    /** 挖掘速度事件：三种光环都免疫水下 / 悬空惩罚（抵消原版 ÷5 的逻辑） */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (!wearingAnyHalo(player) && !AnahitaFirstlightLiddellItem.isEquipped(player)) {
            return;
        }
        float speed = event.getNewSpeed();
        // 水中惩罚：除以原版算出来的「水下挖掘速度」（若有水下速掘则 ≈1，相除等于 1；默认为 0.2）
        if (player.isEyeInFluid(FluidTags.WATER)) {
            double submerged = player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
            if (submerged > 0.0D) {
                speed /= (float) submerged;
            }
        }
        // 空中惩罚：原版在离地时除以 5，这里乘回去
        if (!player.onGround()) {
            speed *= 5.0F;
        }
        event.setNewSpeed(speed);
    }

    /** 在头部放置 15 级移动光源，星尘光环与 Anahita 护符共用跟踪记录。 */
    private static void updateHaloLight(LivingEntity entity, boolean wearing) {
        UUID id = entity.getUUID();
        HaloLight last = HALO_LIGHT_POSITIONS.get(id);
        Level level = entity.level();
        if (!wearing || !entity.isAlive()) {
            clearTrackedLight(entity, level);
            return;
        }
        BlockPos headPos = BlockPos.containing(entity.getX(), entity.getY() + entity.getEyeHeight(), entity.getZ());
        if (last != null && last.dimension().equals(level.dimension()) && headPos.equals(last.pos())) {
            return;
        }
        if (last != null) {
            // 正常跨维度由离开事件清理；这里兜底也只访问记录所属的旧维度。
            Level previousLevel = last.dimension().equals(level.dimension()) ? level
                    : entity.getServer() == null ? null : entity.getServer().getLevel(last.dimension());
            if (previousLevel != null) {
                clearTrackedLight(entity, previousLevel);
            }
        }
        BlockState current = level.getBlockState(headPos);
        if (current.isAir() || current.is(Blocks.LIGHT)) {
            level.setBlock(headPos, Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL, 15), 3);
            HALO_LIGHT_POSITIONS.put(id, new HaloLight(level.dimension(), headPos));
        } else {
            HALO_LIGHT_POSITIONS.remove(id);
        }
    }

    /** 攻击恢复速度 +250%（仅星尘光环）：佩戴时挂载属性修饰符，摘下时移除 */
    private static void updateAttackSpeed(LivingEntity entity, boolean wearing) {
        // 部分同伴没有攻击速度属性；只修改已有属性，不为实体补建属性。
        AttributeInstance attackSpeed = entity.getAttribute(Attributes.ATTACK_SPEED);
        if (attackSpeed == null) {
            return;
        }
        boolean has = attackSpeed.hasModifier(ATTACK_SPEED_ID);
        if (wearing && !has) {
            attackSpeed.addTransientModifier(new AttributeModifier(
                    ATTACK_SPEED_ID, 2.5D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else if (!wearing && has) {
            attackSpeed.removeModifier(ATTACK_SPEED_ID);
        }
    }

    // ===== 移动光源善后：实体卸载、死亡、跨维度，以及玩家登出 / 重生 =====
    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof LivingEntity entity) {
            // 使用事件中的旧世界，不能用同 UUID 实体后来进入的新世界清理。
            clearTrackedLight(entity, event.getLevel());
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearTrackedLight(event.getEntity(), event.getEntity().level());
        STELLAR_ANCHOR_NOTICE_TICKS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity().getServer() != null) {
            ServerLevel previousLevel = event.getEntity().getServer().getLevel(event.getFrom());
            if (previousLevel != null) {
                clearTrackedLight(event.getEntity(), previousLevel);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        clearTrackedLight(event.getEntity(), event.getEntity().level());
    }

    private static void clearTrackedLight(LivingEntity entity, Level level) {
        HaloLight last = HALO_LIGHT_POSITIONS.get(entity.getUUID());
        // 先核对维度再移除记录，防止迟到的旧维度事件误清新光源。
        if (last != null && last.dimension().equals(level.dimension())
                && HALO_LIGHT_POSITIONS.remove(entity.getUUID(), last)) {
            clearLight(level, last.pos());
        }
    }

    private static void clearLight(Level level, BlockPos pos) {
        if (level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.LIGHT)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** 复用少女现有的主人与安全地面 API；找不到同维度安全落点时仅保留虚空免疫。 */
    private static void returnGirlToOwner(ZombieGirl girl) {
        if (!(girl.level() instanceof ServerLevel level)) {
            return;
        }
        Player owner = girl.getOwnerPlayer();
        if (owner == null || !owner.isAlive() || owner.level() != level) {
            return;
        }
        BlockPos origin = owner.blockPosition();
        for (int radius = 2; radius <= 4; radius++) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (Math.abs(x) != radius && Math.abs(z) != radius) continue;
                    for (int y = -1; y <= 2; y++) {
                        BlockPos feet = origin.offset(x, y, z);
                        if (!level.isLoaded(feet.below()) || !level.isLoaded(feet.above())
                                || !level.getWorldBorder().isWithinBounds(feet)
                                || !ZombieGirl.isSafeGroundDestination(feet, level)) continue;
                        double targetX = feet.getX() + 0.5D;
                        double targetZ = feet.getZ() + 0.5D;
                        // 按少女实际体积检查碰撞，不能只验证脚部和头部方块。
                        if (!level.noCollision(girl, girl.getBoundingBox().move(
                                targetX - girl.getX(), feet.getY() - girl.getY(), targetZ - girl.getZ()))) continue;
                        clearTrackedLight(girl, level);
                        girl.teleportTo(targetX, feet.getY(), targetZ);
                        girl.getNavigation().stop();
                        girl.setDeltaMovement(Vec3.ZERO);
                        girl.fallDistance = 0.0F;
                        return;
                    }
                }
            }
        }
    }

    /**
     * 星之魔女虚空招式判定：只看伤害来源实体是否为万法皆通的星之魔女，不依赖反射。
     * <p>
     * 该模组的虚空相位追加伤害、星影斩击、星影长矛追加伤害、掌中黑洞脉冲与爆炸都以
     * {@code fell_out_of_world} 类型结算，直接伤害实体可能是法术/黑球实体，因此同时检查
     * {@code getEntity()} 与 {@code getDirectEntity()}。
     */
    private static boolean isStellarWitchAttack(DamageSource source) {
        if (!ModList.get().isLoaded(MAID_SPELL_MOD_ID)) {
            return false;
        }
        return isStellarWitch(source.getEntity()) || isStellarWitch(source.getDirectEntity());
    }

    /**
     * 星海锚定：判断这次虚空伤害是否来自万法皆通中处于二阶段战斗的星之魔女。
     * <p>
     * 这里通过实体注册 ID 与反射调用 {@code isPhaseTwo()} / {@code isBattleActive()} 精确识别来源，
     * 不引入编译期硬依赖；只用于是否提示「星海锚定」，不影响独立 99% 减伤的判定。
     */
    private static boolean isStellarWitchPhaseTwoAttack(DamageSource source) {
        if (!isStellarWitchAttack(source)) {
            return false;
        }
        Entity attacker = isStellarWitch(source.getEntity()) ? source.getEntity() : source.getDirectEntity();
        resolveStellarWitchApi(attacker.getClass());
        if (stellarWitchPhaseTwoMethod == null) {
            return false;
        }
        try {
            if (stellarWitchBattleActiveMethod != null
                    && !(Boolean) stellarWitchBattleActiveMethod.invoke(attacker)) {
                return false;
            }
            return (Boolean) stellarWitchPhaseTwoMethod.invoke(attacker);
        } catch (ReflectiveOperationException | ClassCastException ignored) {
            return false;
        }
    }

    private static boolean isStellarWitch(Entity entity) {
        return entity != null && STELLAR_WITCH_ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    private static void resolveStellarWitchApi(Class<?> clazz) {
        if (clazz == stellarWitchClass) {
            return;
        }
        stellarWitchClass = clazz;
        stellarWitchPhaseTwoMethod = null;
        stellarWitchBattleActiveMethod = null;
        try {
            stellarWitchPhaseTwoMethod = clazz.getMethod("isPhaseTwo");
            stellarWitchBattleActiveMethod = clazz.getMethod("isBattleActive");
        } catch (NoSuchMethodException ignored) {
            // 万法皆通调整 API 时退回原本的虚空庇护行为，不影响其他来源的虚空保护。
        }
    }

    private static void notifyStellarWitchAnchor(ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = STELLAR_ANCHOR_NOTICE_TICKS.get(player.getUUID());
        if (last != null && now - last < STELLAR_ANCHOR_NOTICE_INTERVAL) {
            return;
        }
        STELLAR_ANCHOR_NOTICE_TICKS.put(player.getUUID(), now);
        player.displayClientMessage(Component.translatable(
                        "message.endbound_ember.stardust_halo.stellar_witch_anchor")
                .withStyle(style -> style.withColor(0xD7C4FF)), true);
    }

    /** 跨维度送回最近的重生点（床/重生锚），无重生点时回到重生维度对应的世界出生点 */
    private static void returnToNearestSpawn(ServerPlayer player) {
        ResourceKey<Level> dimension = player.getRespawnDimension();
        ServerLevel target = player.server.getLevel(dimension);
        if (target == null) {
            target = player.server.overworld();
        }
        BlockPos spawn = player.getRespawnPosition();
        if (spawn == null) {
            spawn = target.getSharedSpawnPos();
        }
        player.teleportTo(target, spawn.getX() + 0.5D, spawn.getY() + 1.0D, spawn.getZ() + 0.5D,
                player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;
    }
}
