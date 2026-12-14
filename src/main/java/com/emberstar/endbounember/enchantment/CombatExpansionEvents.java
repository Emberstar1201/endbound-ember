package com.emberstar.endbounember.enchantment;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import com.emberstar.endbounember.enchantment.ProtectionExpansion.Type;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Minecraft 1.21.1 / NeoForge 21.1.262：所有伤害加成均在护甲等减伤前进入管线。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class CombatExpansionEvents {
    private static final String SWEEP_NEXT = "endbound_ember:combat_sweep_next";
    private static final String THORNS_NEXT = "endbound_ember:combat_thorns_next";
    private static final String KILL_LOOTING = "endbound_ember:combat_kill_looting";
    // 弱键保证被其他模组取消的伤害不会留下永久引用；Post前不持有实体/物品引用。
    private static final Map<DamageSource, Map<UUID, Hit>> HITS = new WeakHashMap<>();
    private static final ThreadLocal<Integer> SECONDARY = ThreadLocal.withInitial(() -> 0);

    private record Hit(int[] levels, boolean melee, boolean smash, boolean undead, boolean arthropod) {
        int level(Type type) { return levels[type.ordinal()]; }
    }

    private CombatExpansionEvents() {}

    public static int levelOf(ItemStack stack, Type type) {
        return CombatExpansionHooks.levelOf(stack, type);
    }

    private static boolean melee(DamageSource source, LivingEntity attacker) {
        return source.getDirectEntity() == attacker
                && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK));
    }

    private static Hit capture(DamageSource source, LivingEntity victim) {
        if (!(source.getEntity() instanceof LivingEntity attacker)) return null;
        boolean melee = melee(source, attacker);
        AbstractArrow arrow = source.getDirectEntity() instanceof AbstractArrow a ? a : null;
        if (!melee && arrow == null) return null;
        int[] levels = new int[Type.values().length];
        for (Type type : Type.values()) levels[type.ordinal()] = melee
                ? levelOf(CombatExpansionHooks.attackWeapon(attacker), type) : CombatExpansionHooks.projectileLevel(arrow, type);
        return new Hit(levels, melee,
                melee && CombatExpansionHooks.attackWeapon(attacker).getItem() instanceof MaceItem && CombatExpansionHooks.smashAttack(attacker),
                victim.getType().is(EntityTypeTags.SENSITIVE_TO_SMITE),
                victim.getType().is(EntityTypeTags.SENSITIVE_TO_BANE_OF_ARTHROPODS));
    }

    @SubscribeEvent
    public static void onProjectileJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof AbstractArrow arrow) {
            CombatExpansionHooks.snapshot(arrow);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void beforeDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || SECONDARY.get() > 0 || event.getAmount() <= 0) return;
        Hit hit = capture(event.getSource(), victim);
        if (hit == null) return;
        HITS.computeIfAbsent(event.getSource(), ignored -> new HashMap<>()).put(victim.getUUID(), hit);
        float extra = 0;
        if (hit.melee) {
            extra += 0.5F * hit.level(Type.SHARPNESS);
            if (hit.undead) extra += hit.level(Type.SMITE);
            if (hit.arthropod) extra += hit.level(Type.BANE);
            if (event.getSource().getEntity() instanceof LivingEntity attacker
                    && CombatExpansionHooks.attackWeapon(attacker).getItem() instanceof MaceItem) {
                if (hit.smash) extra += CombatExpansionHooks.attackFallDistance(attacker) * 0.2F * hit.level(Type.DENSITY);
                if (victim.getArmorValue() > 0) extra += 0.5F * hit.level(Type.BREACH);
            }
        } else if (event.getSource().getDirectEntity() instanceof ThrownTrident) {
            if (victim.isInWaterOrRain()) extra += hit.level(Type.IMPALING);
            if (victim.level().canSeeSky(victim.blockPosition())) extra += hit.level(Type.CHANNELING);
        } else if (event.getSource().getDirectEntity() instanceof AbstractArrow arrow) {
            extra += 0.5F * hit.level(Type.POWER);
            if (CombatExpansionHooks.crossbow(arrow)) {
                extra += 0.5F * hit.level(Type.MULTISHOT);
                if (victim.getArmorValue() > 0) extra += 0.5F * hit.level(Type.PIERCING);
            }
        }
        event.setAmount(event.getAmount() + extra);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterDamage(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || SECONDARY.get() > 0) return;
        Map<UUID, Hit> byVictim = HITS.get(event.getSource());
        Hit hit = byVictim == null ? null : byVictim.remove(victim.getUUID());
        if (byVictim != null && byVictim.isEmpty()) HITS.remove(event.getSource());
        if (event.getNewDamage() <= 0) return;
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != victim) {
            if (hit != null) applyHit(victim, attacker, event.getSource(), hit);
            int thorns = armorThorns(victim);
            long now = victim.level().getGameTime();
            if (thorns > 0 && now >= victim.getPersistentData().getLong(THORNS_NEXT)) {
                victim.getPersistentData().putLong(THORNS_NEXT, now + 10);
                secondary(() -> attacker.hurt(victim.damageSources().thorns(victim), thorns));
            }
        }
    }

    private static void applyHit(LivingEntity victim, LivingEntity attacker, DamageSource source, Hit hit) {
        if (hit.melee) {
            if (hit.undead && hit.level(Type.SMITE) > 0)
                victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0), attacker);
            if (hit.arthropod && hit.level(Type.BANE) > 0)
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3), attacker);
            push(victim, victim.position().subtract(attacker.position()), hit.level(Type.KNOCKBACK));
            int fireLevel = hit.level(Type.FIRE_ASPECT);
            if (fireLevel > 0 && !victim.fireImmune()) {
                int vanillaFire = 0;
                for (var entry : CombatExpansionHooks.attackWeapon(attacker).getEnchantments().entrySet()) {
                    if (entry.getKey().is(Enchantments.FIRE_ASPECT)) vanillaFire = entry.getIntValue();
                }
                victim.setRemainingFireTicks(Math.max(victim.getRemainingFireTicks(), vanillaFire * 80) + 40 * fireLevel);
            }
            int sweeping = hit.level(Type.SWEEPING);
            long now = attacker.level().getGameTime();
            if (sweeping > 0 && now >= attacker.getPersistentData().getLong(SWEEP_NEXT)) {
                attacker.getPersistentData().putLong(SWEEP_NEXT, now + 1);
                for (Mob mob : victim.level().getEntitiesOfClass(Mob.class, victim.getBoundingBox().inflate(3),
                        mob -> mob != victim && mob != attacker && mob instanceof Enemy && mob.isAlive()
                                && mob.distanceToSqr(victim) <= 9 && !mob.isAlliedTo(attacker) && !attacker.isAlliedTo(mob))) {
                    DamageSource sweep = attacker instanceof Player player ? attacker.damageSources().playerAttack(player)
                            : attacker.damageSources().mobAttack(attacker);
                    secondary(() -> mob.hurt(sweep, sweeping));
                }
            }
            if (hit.smash) CombatExpansionHooks.queueWind(attacker, hit.level(Type.WIND_BURST));
        } else if (source.getDirectEntity() instanceof ThrownTrident trident) {
            int channeling = hit.level(Type.CHANNELING);
            if (channeling > 0 && victim.level() instanceof ServerLevel level && level.canSeeSky(victim.blockPosition())) {
                lightningVisual(level, victim);
                // 伤害已在Incoming并入三叉戟原伤害；此处仅视觉，绝不修改无敌帧。
            }
        } else if (source.getDirectEntity() instanceof AbstractArrow arrow) {
            push(victim, arrow.getDeltaMovement(), hit.level(Type.PUNCH));
            burn(victim, hit.level(Type.FLAME));
            if (CombatExpansionHooks.crossbow(arrow) && hit.level(Type.MULTISHOT) > 0)
                victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0), attacker);
        }
    }

    private static int armorThorns(LivingEntity entity) {
        int level = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!entity.canUseSlot(slot)) continue;
            ItemStack stack = entity.getItemBySlot(slot);
            boolean matching = stack.getEnchantments().entrySet().stream().anyMatch(entry -> entry.getIntValue() > 0
                    && entry.getKey().is(Enchantments.THORNS) && entry.getKey().value().matchingSlot(slot));
            if (matching) level = Math.max(level, levelOf(stack, Type.THORNS));
        }
        return level;
    }

    private static void secondary(Runnable action) {
        int previous = SECONDARY.get();
        SECONDARY.set(previous + 1);
        try { action.run(); }
        finally {
            if (previous == 0) SECONDARY.remove();
            else SECONDARY.set(previous);
        }
    }

    private static void push(LivingEntity target, Vec3 direction, int level) {
        if (level <= 0) return;
        Vec3 horizontal = new Vec3(direction.x, 0, direction.z);
        if (horizontal.lengthSqr() < 1.0E-8) return;
        target.setDeltaMovement(target.getDeltaMovement().add(horizontal.normalize().scale(0.15 * level)));
        target.hurtMarked = true;
    }

    private static void burn(LivingEntity target, int level) {
        if (level > 0 && !target.fireImmune())
            target.setRemainingFireTicks(Math.max(0, target.getRemainingFireTicks()) + 40 * level);
    }

    private static void lightningVisual(ServerLevel level, LivingEntity target) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(target.position());
        bolt.setVisualOnly(true);
        // 不addFreshEntity：visualOnly仍会氧化铜/激活避雷针。客户端自行播放并自然删除。
        level.getChunkSource().broadcastAndSend(target, new ClientboundAddEntityPacket(bolt.getId(), bolt.getUUID(),
                bolt.getX(), bolt.getY(), bolt.getZ(), 0, 0, EntityType.LIGHTNING_BOLT, 0, Vec3.ZERO, 0));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) return;
        victim.getPersistentData().remove(KILL_LOOTING);
        Hit hit = capture(event.getSource(), victim);
        if (hit != null && event.getSource().getEntity() instanceof Player) {
            victim.getPersistentData().putInt(KILL_LOOTING, hit.level(Type.LOOTING));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void experience(LivingExperienceDropEvent event) {
        if (event.getEntity().level().isClientSide || event.getEntity() instanceof Player || event.getAttackingPlayer() == null) return;
        int level = Math.max(0, Math.min(5, event.getEntity().getPersistentData().getInt(KILL_LOOTING)));
        event.setDroppedExperience((int)Math.min(Integer.MAX_VALUE,
                Math.floor(event.getDroppedExperience() * (1.0 + 0.2 * level))));
    }

    @SubscribeEvent
    public static void playerTick(PlayerTickEvent.Post event) {
        CombatExpansionHooks.tickRiptide(event.getEntity());
    }
}
