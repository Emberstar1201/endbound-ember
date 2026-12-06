package com.emberstar.endbounember.item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.FriendlyMobs;
import com.emberstar.endbounember.compat.TrinketEffects;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.ZombieGirl;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class AnahitaDisciplineEvents {
    private static final String TIMERS = "EndboundEmberAnahitaDisciplineTimers";
    private static final String EXTRA_ARROW = "EndboundEmberAnahitaDisciplineArrow";
    private static final String ABSORPTION = "Absorption";
    private static final float ABSORPTION_CAPACITY = 4.0F;
    private static final int ABSORPTION_RECOVERY = 200;
    private static final int COMBAT_DURATION = 100;
    private static final double COMBAT_RANGE = 24.0D;
    private static final double COUNTER_RANGE = 3.5D;
    private static final double MARK_RADIUS = 2.0D;
    private static final ResourceLocation MOVE_ID = id("anahita_discipline_move");
    private static final ResourceLocation ATTACK_SPEED_ID = id("anahita_discipline_attack_speed");
    private static final String COMPANION_EQUIPMENT = "EndboundEmberAnahitaCompanionEquipment";
    private static final Map<LivingEntity, Combat> COMBAT = new WeakHashMap<>();

    private AnahitaDisciplineEvents() {
    }

    private static final class Combat {
        final ServerLevel level;
        final ItemStack amulet;
        final int companionMask;
        final Map<UUID, Repetition> repetitions = new HashMap<>();
        UUID focus;
        long combatUntil;
        long saintUntil;
        long bowRelease = -1;
        UUID bowTarget;
        Vec3 arrowOrigin;
        Vec3 arrowVelocity;
        Arrow extraArrow;
        UUID dodgeEnemy;
        long dodgeUntil;
        long dodgeSpeedUntil;
        Vec3 lastPosition;
        Vec3 markOrigin;
        DelayedHit counter;
        DelayedHit mark;
        LivingEntity slowed;
        long slowUntil;

        Combat(LivingEntity wearer, ItemStack amulet, int companionMask) {
            level = (ServerLevel) wearer.level();
            this.amulet = amulet;
            this.companionMask = companionMask;
            lastPosition = wearer.position();
        }
    }

    private record DelayedHit(UUID target, long due) {
    }

    private record Repetition(Holder<DamageType> type, int count, long expires) {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Combat combat = currentCombat(player);
        if (combat == null) return;
        if (event.getTarget() instanceof Anahita) {
            excludeSaint(player, combat, clock(player));
        } else if (event.getTarget() instanceof LivingEntity target && isEnemy(player, target)
                && engaged(player, combat, clock(player))) {
            applyAttackSpeed(player, mask(player));
        } else {
            setModifier(player.getAttribute(Attributes.ATTACK_SPEED), ATTACK_SPEED_ID, 0.0D);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        DamageSource source = event.getSource();
        if (source.getDirectEntity() instanceof Arrow arrow && arrow.getPersistentData().hasUUID(EXTRA_ARROW)) {
            if (extraArrowOwner(level, arrow, event.getEntity()) == null) {
                event.setCanceled(true);
                return;
            }
        }
        LivingEntity wearer = event.getEntity();
        if (event.getAmount() <= 0.0F) return;
        if (wearer instanceof ServerPlayer && (source.getEntity() instanceof Anahita
                || source.getDirectEntity() instanceof Anahita
                || (source.getDirectEntity() instanceof Projectile projectile && projectile.getOwner() instanceof Anahita))) {
            Combat combat = currentCombat(wearer);
            if (combat != null) excludeSaint(wearer, combat, clock(wearer));
            return;
        }
        if (protectedSource(source) || !(source.getEntity() instanceof LivingEntity attacker)
                || !isEnemy(wearer, attacker) || !enabled(mask(wearer), 5)) return;
        long now = clock(wearer);
        if (!allowsCombat(wearer, now)) return;
        engage(state(wearer), attacker, now);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity player = event.getEntity();
        if (!(player.level() instanceof ServerLevel) || event.getNewDamage() <= 0.0F
                || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || !allowsDamageFrom(player, event.getSource()) || !isEnemy(player, attacker)) return;
        int mask = mask(player);
        if (mask == 0) return;
        float damage = event.getNewDamage();
        DamageSource source = event.getSource();
        long now = clock(player);
        if (!allowsCombat(player, now)) return;
        if (enabled(mask, 3) && source.is(DamageTypeTags.IS_PROJECTILE)) damage *= 0.8F;
        Combat combat = currentCombat(player);
        if (enabled(mask, 8) && combat != null) {
            Repetition last = combat.repetitions.get(attacker.getUUID());
            if (last != null && last.count() >= 2 && last.expires() >= now && last.type().equals(source.typeHolder())) {
                damage *= 0.8F;
            }
        }
        if (enabled(mask, 11) && damage > 6.0F) damage = 6.0F + (damage - 6.0F) * 0.7F;
        if (enabled(mask, 13)) {
            // Keep a separate pool; it never grants or removes vanilla absorption hearts.
            CompoundTag timers = timers(player);
            if (timers.getLong("AbsorptionRecoverAt") <= now) timers.putFloat(ABSORPTION, ABSORPTION_CAPACITY);
            float absorbed = Math.min(damage, timers.getFloat(ABSORPTION));
            if (absorbed > 0.0F) {
                damage -= absorbed;
                timers.putFloat(ABSORPTION, timers.getFloat(ABSORPTION) - absorbed);
                timers.putLong("AbsorptionRecoverAt", now + ABSORPTION_RECOVERY);
            }
        }
        if (damage != event.getNewDamage()) event.setNewDamage(damage);
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0.0F && event.getReduction(DamageContainer.Reduction.ABSORPTION) <= 0.0F) return;
        DamageSource source = event.getSource();
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel) || !(source.getEntity() instanceof LivingEntity attacker)) return;
        if (isEnemy(victim, attacker) && allowsDamageFrom(victim, source)) onEffectiveIncoming(victim, attacker, source);
        if (isEnemy(attacker, victim) && allowsDamageFrom(attacker, source)) onEffectiveOutgoing(attacker, victim, source);
    }

    private static void onEffectiveIncoming(LivingEntity player, LivingEntity attacker, DamageSource source) {
        int mask = mask(player);
        if (mask == 0) return;
        long now = clock(player);
        if (!allowsCombat(player, now)) return;
        Combat combat = state(player);
        engage(combat, attacker, now);
        if (enabled(mask, 8)) {
            UUID id = attacker.getUUID();
            Repetition last = combat.repetitions.get(id);
            int count = last != null && last.expires() >= now && last.type().equals(source.typeHolder())
                    ? Math.min(2, last.count() + 1) : 1;
            combat.repetitions.put(id, new Repetition(source.typeHolder(), count, now + 60));
        }
        if (enabled(mask, 9) && combat.dodgeEnemy == null && ready(player, 9, now)) {
            combat.dodgeEnemy = attacker.getUUID();
            combat.dodgeUntil = now + 26;
        }
        if (enabled(mask, 10) && directMobAttack(source) && ready(player, 10, now)) {
            combat.counter = new DelayedHit(attacker.getUUID(), now + 18);
            startCooldown(player, 10, now, 85);
            warn(combat.level, player, attacker.position(), 0.85D, ParticleTypes.CRIT);
        }
    }

    private static void onEffectiveOutgoing(LivingEntity player, LivingEntity target, DamageSource source) {
        int mask = mask(player);
        if (mask == 0 || !target.isAlive()) return;
        long now = clock(player);
        if (!allowsCombat(player, now)) return;
        Combat combat = state(player);
        engage(combat, target, now);
        if (source.getDirectEntity() == player
                && (player instanceof ServerPlayer ? source.is(DamageTypes.PLAYER_ATTACK) : directMobAttack(source))) {
            if (enabled(mask, 6) && target.isUsingItem() && !target.isBlocking()
                    && target.getUseItem().getUseAnimation() != net.minecraft.world.item.UseAnim.BLOCK
                    && ready(player, 6, now)) {
                target.stopUsingItem();
                startCooldown(player, 6, now, 100);
            }
            if (enabled(mask, 7) && ready(player, 7, now)) {
                clearSlow(player, combat);
                AttributeInstance movement = target.getAttribute(Attributes.MOVEMENT_SPEED);
                if (movement != null) {
                    setModifier(movement, slowId(player), -0.18D);
                    combat.slowed = target;
                    combat.slowUntil = now + 28;
                    startCooldown(player, 7, now, 65);
                }
            }
        }
        if (enabled(mask, 12) && (source.getDirectEntity() == player || source.is(DamageTypeTags.IS_PROJECTILE))
                && ready(player, 12, now)) {
            combat.mark = new DelayedHit(target.getUUID(), now + 24);
            combat.markOrigin = target.position();
            startCooldown(player, 12, now, 90);
            warn(combat.level, player, combat.markOrigin, MARK_RADIUS, ParticleTypes.END_ROD);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBowRelease(ArrowLooseEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getBow().getItem() instanceof BowItem)
                || !enabled(mask(player), 4) || !event.hasAmmo() || BowItem.getPowerForTime(event.getCharge()) < 0.1F
                || event.getCharge() < 0) return;
        long now = clock(player);
        Combat combat = currentCombat(player);
        if (combat != null && engaged(player, combat, now) && ready(player, 4, now)) combat.bowRelease = now;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onArrowJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel) || !(event.getEntity() instanceof AbstractArrow arrow)) return;
        if (arrow.getPersistentData().hasUUID(EXTRA_ARROW)) {
            if (event.loadedFromDisk()) event.setCanceled(true);
            return;
        }
        if (event.loadedFromDisk() || !(arrow.getOwner() instanceof LivingEntity player)
                || arrow.getWeaponItem() == null || !(arrow.getWeaponItem().getItem() instanceof BowItem)) return;
        long now = clock(player);
        Combat combat;
        if (player instanceof ServerPlayer) {
            combat = currentCombat(player);
            if (combat == null || combat.bowRelease != now) return;
            combat.bowRelease = -1;
            if (!enabled(mask(player), 4) || !engaged(player, combat, now)) return;
        } else {
            if (!(player instanceof Mob mob)) return;
            LivingEntity target = mob.getTarget();
            if (!isEnemy(mob, target)) return;
            combat = companionCombat(mob);
            if (combat == null || !enabled(combat.companionMask, 4) || !allowsCombat(mob, now)
                    || !ready(mob, 4, now)) return;
            engage(combat, target, now);
            combat.bowTarget = target.getUUID();
        }
        combat.arrowOrigin = arrow.position();
        combat.arrowVelocity = arrow.getDeltaMovement();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExtraArrowImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof Arrow arrow) || !(arrow.level() instanceof ServerLevel level)
                || !arrow.getPersistentData().hasUUID(EXTRA_ARROW)) return;
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity living)
                || extraArrowOwner(level, arrow, living) == null) {
            event.setCanceled(true);
            arrow.discard();
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tickCombat(player, currentCombat(player));
    }

    @SubscribeEvent
    public static void onCompanionPreTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel)) return;
        Combat combat = companionCombat(mob);
        if (combat == null) return;
        long now = clock(mob);
        if (protectedTarget(mob.getTarget())) {
            excludeSaint(mob, combat, now);
        } else {
            applyCombatModifiers(mob, combat, combat.companionMask, now);
        }
    }

    @SubscribeEvent
    public static void onCompanionTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel) {
            tickCombat(mob, companionCombat(mob));
        }
    }

    @SubscribeEvent
    public static void onCompanionLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof Mob mob && event.getLevel() instanceof ServerLevel) {
            Combat combat = COMBAT.get(mob);
            if (combat != null) clear(mob, combat);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onProtectedCombat(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel)) return;
        DamageSource source = event.getSource();
        if (protectedTarget(victim) && source.getEntity() instanceof Mob mob) {
            suspendCompanionCombat(mob);
        } else if (victim instanceof Mob mob && protectedSource(source)) {
            suspendCompanionCombat(mob);
        }
    }

    private static void tickCombat(LivingEntity player, Combat combat) {
        if (combat == null) return;
        int mask = mask(player);
        if (mask == 0 || player.level() != combat.level) {
            clear(player, combat);
            return;
        }
        prune(player, combat, mask);
        long now = clock(player);
        combat.repetitions.values().removeIf(last -> last.expires() < now);
        if (player instanceof ServerPlayer serverPlayer ? isSaintChallenge(serverPlayer) : protectedTarget(((Mob) player).getTarget())) {
            excludeSaint(player, combat, now);
            combat.lastPosition = player.position();
            return;
        }
        updateDodge(player, combat, mask, now);
        boolean engaged = applyCombatModifiers(player, combat, mask, now);
        resolveDelayedHits(player, combat, now);
        if (combat.arrowOrigin != null) {
            if (engaged && ready(player, 4, now)) fireExtraArrow(player, combat, now);
            combat.bowTarget = null;
            combat.arrowOrigin = null;
            combat.arrowVelocity = null;
        }
    }

    private static boolean applyCombatModifiers(LivingEntity wearer, Combat combat, int mask, long now) {
        boolean engaged = engaged(wearer, combat, now);
        double speed = engaged && enabled(mask, 1) ? 0.08D : 0.0D;
        if (engaged && enabled(mask, 14) && wearer.getHealth() <= wearer.getMaxHealth() * 0.35F) speed = 0.16D;
        if (engaged && now < combat.dodgeSpeedUntil) speed = Math.max(speed, 0.20D);
        setModifier(wearer.getAttribute(Attributes.MOVEMENT_SPEED), MOVE_ID, speed);
        applyAttackSpeed(wearer, engaged ? mask : 0);
        return engaged;
    }

    /** Called after an equipped mask changes if the caller needs cleanup before the next player tick. */
    public static void refresh(ServerPlayer player) {
        Combat combat = currentCombat(player);
        if (combat == null) return;
        int mask = mask(player);
        if (mask == 0) clear(player, combat);
        else prune(player, combat, mask);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Combat combat = currentCombat(player);
            if (combat != null) clear(player, combat);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Combat combat = currentCombat(player);
            if (combat != null) clear(player, combat);
        }
    }

    private static void updateDodge(LivingEntity player, Combat combat, int mask, long now) {
        Vec3 motion = player.position().subtract(combat.lastPosition);
        combat.lastPosition = player.position();
        if (combat.dodgeEnemy == null) return;
        LivingEntity enemy = resolveEnemy(player, combat.dodgeEnemy);
        if (now > combat.dodgeUntil || enemy == null) {
            combat.dodgeEnemy = null;
            return;
        }
        if (!allowsCombat(player, now) || !enabled(mask, 9) || player.hurtTime > 0 || !player.onGround() || player.isPassenger()
                || motion.horizontalDistanceSqr() > 1.0D) return;
        double yaw = Math.toRadians(player.getYRot());
        double lateral = Math.abs(motion.x * Math.cos(yaw) + motion.z * Math.sin(yaw));
        double forward = Math.abs(-motion.x * Math.sin(yaw) + motion.z * Math.cos(yaw));
        if (lateral >= 0.10D && lateral >= forward * 1.5D) {
            combat.dodgeEnemy = null;
            combat.dodgeSpeedUntil = now + 22;
            startCooldown(player, 9, now, 90);
        }
    }

    private static void resolveDelayedHits(LivingEntity player, Combat combat, long now) {
        if (!allowsCombat(player, now)) return;
        if (combat.counter != null) {
            LivingEntity target = resolveEnemy(player, combat.counter.target());
            if (target == null) {
                combat.counter = null;
            } else if (now >= combat.counter.due()) {
                combat.counter = null;
                if (player.distanceToSqr(target) <= COUNTER_RANGE * COUNTER_RANGE && player.hasLineOfSight(target)) {
                    target.hurt(combat.level.damageSources().magic(), 3.0F);
                }
            }
        }
        if (combat.mark != null && allowsCombat(player, now)) {
            LivingEntity target = resolveEnemy(player, combat.mark.target());
            if (target == null) {
                combat.mark = null;
            } else if (now >= combat.mark.due()) {
                combat.mark = null;
                if (target.position().distanceToSqr(combat.markOrigin) <= MARK_RADIUS * MARK_RADIUS) {
                    target.hurt(combat.level.damageSources().magic(), 3.0F);
                }
            } else if (now % 6 == 0) {
                ring(combat.level, combat.markOrigin, MARK_RADIUS, ParticleTypes.END_ROD);
            }
        }
    }

    private static void fireExtraArrow(LivingEntity player, Combat combat, long now) {
        LivingEntity bowTarget = combat.bowTarget == null ? null : resolveEnemy(player, combat.bowTarget);
        if (player instanceof Mob mob && (bowTarget == null || mob.getTarget() != bowTarget)) return;
        Vec3 direction = (bowTarget == null ? combat.arrowVelocity
                : bowTarget.getBoundingBox().getCenter().subtract(combat.arrowOrigin)).normalize();
        if (direction.lengthSqr() < 0.5D) return;
        Vec3 origin = combat.arrowOrigin;
        Vec3 end = combat.level.clip(new ClipContext(origin, origin.add(direction.scale(COMBAT_RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        LivingEntity target = aimedEnemy(player, combat.level, origin, end);
        if (target == null || (bowTarget != null && target != bowTarget)) return;
        // No owner or weapon on the vanilla arrow: existing bow enchantments cannot copy or boost it.
        discardExtraArrow(combat);
        Arrow arrow = new Arrow(combat.level, origin.x, origin.y, origin.z, new ItemStack(Items.ARROW), null);
        arrow.getPersistentData().putUUID(EXTRA_ARROW, player.getUUID());
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        arrow.setBaseDamage(0.75D);
        arrow.shoot(direction.x, direction.y, direction.z, 2.0F, 0.0F);
        if (combat.level.addFreshEntity(arrow)) {
            combat.extraArrow = arrow;
            startCooldown(player, 4, now, 50);
        }
    }

    private static LivingEntity aimedEnemy(LivingEntity player, ServerLevel level, Vec3 origin, Vec3 end) {
        Entity closest = null;
        double best = origin.distanceToSqr(end);
        for (Entity candidate : level.getEntities(player, new AABB(origin, end).inflate(1.0D), Entity::isPickable)) {
            Vec3 hit = candidate.getBoundingBox().inflate(0.15D).clip(origin, end).orElse(null);
            if (hit == null) continue;
            double distance = origin.distanceToSqr(hit);
            if (distance < best) {
                best = distance;
                closest = candidate;
            }
        }
        return closest instanceof LivingEntity living && isEnemy(player, living) ? living : null;
    }

    private static LivingEntity extraArrowOwner(ServerLevel level, Arrow arrow, LivingEntity target) {
        if (protectedTarget(target)) return null;
        Entity owner = level.getEntity(arrow.getPersistentData().getUUID(EXTRA_ARROW));
        if (!(owner instanceof LivingEntity player) || !isEnemy(player, target)) return null;
        Combat combat = currentCombat(player);
        return combat != null && combat.extraArrow == arrow && player.level() == level && enabled(mask(player), 4)
                && (player instanceof ServerPlayer serverPlayer
                        ? combat.saintUntil <= clock(player) && !isSaintChallenge(serverPlayer)
                        : allowsCombat(player, clock(player))) ? player : null;
    }

    private static boolean isEnemy(LivingEntity player, LivingEntity target) {
        return target != null && target != player && target.isAlive() && !target.isRemoved() && target.level() == player.level() && !protectedTarget(target)
                && !FriendlyMobs.isProtected(target) && !player.isAlliedTo(target) && !target.isAlliedTo(player)
                && !(target instanceof AbstractHorse horse && horse.isTamed())
                && (target instanceof Enemy || (target instanceof Mob mob && mob.getTarget() == player)
                        || (player instanceof Mob mob && mob.getTarget() == target));
    }

    private static boolean protectedTarget(Entity target) {
        return target instanceof Player || target instanceof Anahita;
    }

    private static boolean protectedSource(DamageSource source) {
        Entity direct = source.getDirectEntity();
        return protectedTarget(source.getEntity()) || protectedTarget(direct)
                || (direct instanceof Projectile projectile && protectedTarget(projectile.getOwner()));
    }

    private static boolean allowsDamageFrom(LivingEntity wearer, DamageSource source) {
        return wearer instanceof ServerPlayer || !protectedSource(source);
    }

    private static boolean allowsCombat(LivingEntity wearer, long now) {
        if (wearer instanceof ServerPlayer) return true;
        Combat combat = COMBAT.get(wearer);
        return wearer instanceof Mob mob && !protectedTarget(mob.getTarget()) && combat != null && combat.saintUntil <= now;
    }

    private static boolean directMobAttack(DamageSource source) {
        return source.getDirectEntity() == source.getEntity()
                && (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
    }

    private static boolean isSaintChallenge(ServerPlayer player) {
        return !player.serverLevel().getEntitiesOfClass(Anahita.class, player.getBoundingBox().inflate(64.0D),
                saint -> saint.isActiveChallenger(player)).isEmpty();
    }

    private static LivingEntity resolveEnemy(LivingEntity player, UUID id) {
        if (id == null) return null;
        Entity entity = ((ServerLevel) player.level()).getEntity(id);
        return entity instanceof LivingEntity living && isEnemy(player, living) ? living : null;
    }

    private static void engage(Combat combat, LivingEntity enemy, long now) {
        combat.focus = enemy.getUUID();
        combat.combatUntil = now + COMBAT_DURATION;
    }

    private static boolean engaged(LivingEntity player, Combat combat, long now) {
        if (combat.level != player.level() || combat.saintUntil > now) return false;
        LivingEntity target;
        if (player instanceof Mob mob && mob.getTarget() != null) {
            target = mob.getTarget();
            if (!isEnemy(mob, target)) return false;
        } else {
            if (combat.combatUntil < now) return false;
            target = resolveEnemy(player, combat.focus);
        }
        return target != null && player.distanceToSqr(target) <= COMBAT_RANGE * COMBAT_RANGE
                && (!(player instanceof ServerPlayer serverPlayer) || !isSaintChallenge(serverPlayer));
    }

    private static void suspendCompanionCombat(Mob mob) {
        Combat combat = companionCombat(mob);
        if (combat != null) excludeSaint(mob, combat, clock(mob));
    }

    private static void excludeSaint(LivingEntity player, Combat combat, long now) {
        combat.saintUntil = now + 2;
        combat.focus = null;
        combat.dodgeEnemy = null;
        combat.dodgeSpeedUntil = 0;
        combat.bowRelease = -1;
        combat.bowTarget = null;
        combat.arrowOrigin = null;
        combat.arrowVelocity = null;
        combat.counter = null;
        combat.mark = null;
        clearSlow(player, combat);
        discardExtraArrow(combat);
        applyAttackSpeed(player, 0);
        setModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), MOVE_ID, 0.0D);
    }

    private static void prune(LivingEntity player, Combat combat, int mask) {
        if (!enabled(mask, 4)) {
            combat.bowRelease = -1;
            combat.bowTarget = null;
            combat.arrowOrigin = null;
            combat.arrowVelocity = null;
            discardExtraArrow(combat);
        }
        if (!enabled(mask, 7) || (combat.slowed != null && (clock(player) >= combat.slowUntil
                || !isEnemy(player, combat.slowed)))) clearSlow(player, combat);
        if (!enabled(mask, 8)) combat.repetitions.clear();
        if (!enabled(mask, 9)) {
            combat.dodgeEnemy = null;
            combat.dodgeSpeedUntil = 0;
        }
        if (!enabled(mask, 10)) combat.counter = null;
        if (!enabled(mask, 12)) combat.mark = null;
        if (!enabled(mask, 2)) applyAttackSpeed(player, 0);
        if (!enabled(mask, 1) && !enabled(mask, 9) && !enabled(mask, 14)) {
            setModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), MOVE_ID, 0.0D);
        }
    }

    private static void discardExtraArrow(Combat combat) {
        if (combat.extraArrow != null) {
            if (!combat.extraArrow.isRemoved()) combat.extraArrow.discard();
            combat.extraArrow = null;
        }
    }

    private static void clearSlow(LivingEntity player, Combat combat) {
        if (combat.slowed != null) {
            setModifier(combat.slowed.getAttribute(Attributes.MOVEMENT_SPEED), slowId(player), 0.0D);
            combat.slowed = null;
        }
    }

    private static void clear(LivingEntity player, Combat combat) {
        prune(player, combat, 0);
        COMBAT.remove(player);
    }

    private static Combat currentCombat(LivingEntity wearer) {
        if (!(wearer instanceof ServerPlayer player)) return companionCombat(wearer);
        Combat combat = COMBAT.get(player);
        if (combat != null && (combat.level != player.serverLevel()
                || combat.amulet != AnahitaFirstlightLiddellItem.disciplineAmulet(player))) {
            clear(player, combat);
            return null;
        }
        return combat;
    }

    private static Combat state(LivingEntity wearer) {
        Combat combat = currentCombat(wearer);
        if (combat == null && wearer instanceof ServerPlayer player) {
            combat = new Combat(player, AnahitaFirstlightLiddellItem.disciplineAmulet(player), 0);
            COMBAT.put(player, combat);
        }
        return combat;
    }

    private static Combat companionCombat(LivingEntity wearer) {
        if (!(wearer instanceof Mob) || !(wearer.level() instanceof ServerLevel)
                || !TrinketEffects.isSupportedWearer(wearer)) return null;
        Combat combat = COMBAT.get(wearer);
        CompoundTag data = wearer.getPersistentData();
        ItemStack amulet = wearer.isAlive()
                ? TrinketEffects.wornStack(wearer, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get()) : ItemStack.EMPTY;
        if (amulet.isEmpty()) {
            if (combat != null) clear(wearer, combat);
            data.remove(COMPANION_EQUIPMENT);
            return null;
        }
        if (combat != null && combat.level == wearer.level() && combat.amulet == amulet) return combat;

        CompoundTag equipped = data.getCompound(COMPANION_EQUIPMENT);
        CustomData customData = amulet.get(DataComponents.CUSTOM_DATA);
        CompoundTag stackTag = customData == null ? new CompoundTag() : customData.copyTag();
        int mask = equipped.getInt("Mask") & AnahitaFirstlightLiddellItem.ALL_DISCIPLINES;
        // The token survives unloading; replacing the live stack starts a new equip session.
        boolean restored = (combat == null || combat.amulet == amulet) && mask != 0
                && equipped.hasUUID("Token") && stackTag.hasUUID(COMPANION_EQUIPMENT)
                && equipped.getUUID("Token").equals(stackTag.getUUID(COMPANION_EQUIPMENT));
        if (combat != null) clear(wearer, combat);
        if (!restored) {
            UUID token = UUID.randomUUID();
            CustomData.update(DataComponents.CUSTOM_DATA, amulet, tag -> tag.putUUID(COMPANION_EQUIPMENT, token));
            mask = rollCompanionDisciplines(wearer);
            equipped.putUUID("Token", token);
            equipped.putInt("Mask", mask);
            data.put(COMPANION_EQUIPMENT, equipped);
        }
        combat = new Combat(wearer, amulet, mask);
        COMBAT.put(wearer, combat);
        return combat;
    }

    private static int rollCompanionDisciplines(LivingEntity wearer) {
        var random = wearer.getRandom();
        if (random.nextInt(10) == 0) return AnahitaFirstlightLiddellItem.ALL_DISCIPLINES;
        int count = 1 + random.nextInt(3);
        int mask = 0;
        while (Integer.bitCount(mask) < count) mask |= 1 << random.nextInt(14);
        return mask;
    }

    public static int companionMeleeInterval(ZombieGirl girl, int baseInterval) {
        if (girl.level() instanceof ServerLevel && enabled(mask(girl), 2)) {
            Combat combat = currentCombat(girl);
            if (combat != null && engaged(girl, combat, clock(girl))) {
                return Math.max(1, (int) Math.round(baseInterval / 1.12D));
            }
        }
        return baseInterval;
    }

    private static void applyAttackSpeed(LivingEntity player, int mask) {
        setModifier(player.getAttribute(Attributes.ATTACK_SPEED), ATTACK_SPEED_ID, enabled(mask, 2) ? 0.12D : 0.0D);
    }

    private static void setModifier(AttributeInstance attribute, ResourceLocation id, double amount) {
        if (attribute == null) return;
        AttributeModifier existing = attribute.getModifier(id);
        if (existing != null && existing.amount() == amount) return;
        if (existing != null) attribute.removeModifier(id);
        if (amount != 0.0D) attribute.addTransientModifier(new AttributeModifier(id, amount,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, path);
    }

    private static ResourceLocation slowId(LivingEntity player) {
        return id("anahita_discipline_slow/" + player.getUUID());
    }

    private static void warn(ServerLevel level, LivingEntity player, Vec3 center, double radius, ParticleOptions particle) {
        level.playSound(null, player, SoundEvents.AMETHYST_BLOCK_CHIME, player.getSoundSource(), 0.7F, 1.4F);
        ring(level, center, radius, particle);
    }

    private static void ring(ServerLevel level, Vec3 center, double radius, ParticleOptions particle) {
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2.0D * i / 16;
            level.sendParticles(particle, center.x + Math.cos(angle) * radius, center.y + 0.12D,
                    center.z + Math.sin(angle) * radius, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private static int mask(LivingEntity player) {
        if (player instanceof ServerPlayer serverPlayer) {
            return serverPlayer.isAlive() && !serverPlayer.isSpectator()
                    ? AnahitaFirstlightLiddellItem.activeDisciplineMask(serverPlayer) : 0;
        }
        Combat combat = companionCombat(player);
        return combat == null ? 0 : combat.companionMask;
    }

    private static boolean enabled(int mask, int discipline) {
        return (mask & (1 << (discipline - 1))) != 0;
    }

    private static long clock(LivingEntity player) {
        return ((ServerLevel) player.level()).getServer().overworld().getGameTime();
    }

    private static CompoundTag timers(LivingEntity player) {
        CompoundTag data = player.getPersistentData();
        if (player instanceof ServerPlayer) {
            if (!data.contains(ServerPlayer.PERSISTED_NBT_TAG)) data.put(ServerPlayer.PERSISTED_NBT_TAG, new CompoundTag());
            data = data.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        }
        if (!data.contains(TIMERS)) data.put(TIMERS, new CompoundTag());
        return data.getCompound(TIMERS);
    }

    private static boolean ready(LivingEntity player, int discipline, long now) {
        return timers(player).getLong("Cooldown" + discipline) <= now;
    }

    private static void startCooldown(LivingEntity player, int discipline, long now, int ticks) {
        timers(player).putLong("Cooldown" + discipline, now + ticks);
    }
}
