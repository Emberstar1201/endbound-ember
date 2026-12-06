package com.emberstar.endbounember.item;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.FriendlyMobs;
import com.emberstar.endbounember.compat.TrinketEffects;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.DawnArrowEntity;
import com.emberstar.endbounember.entity.DawnJudgementThunder;
import com.emberstar.endbounember.entity.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Shared server-side discipline rounds. Equipment sessions never own the round ledger. */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class AnahitaDisciplineEvents {
    private static final String LEDGER = "EndboundEmberAnahitaRound";
    private static final String EQUIPMENT = "EndboundEmberAnahitaCompanionEquipment";
    private static final int[] MIN = {0,100,80,80,120,60,100,80,80,100,100,100,120,60,100};
    private static final int[] MAX = {0,100,120,120,120,60,100,80,120,100,100,100,120,120,100};
    private static final Map<LivingEntity, Combat> COMBAT = new WeakHashMap<>();

    private AnahitaDisciplineEvents() { }

    private static final class Combat {
        ServerLevel level;
        final CompoundTag ledger;
        UUID focus;
        long combatUntil;
        long suspendedUntil;
        LivingEntity controlled;
        UUID observed;
        ItemStack useStack;
        InteractionHand useHand;
        int useTicks = -1, continuousUse, lateralTicks, lateralDirection;
        Vec3 previous, sidestep, mark;
        UUID sidestepTarget, markTarget, counterTarget, bowTarget;
        long sidestepDue, markDue, counterDue, bowDue;
        int arrowsRemaining;
        final ArrayList<DawnArrowEntity> arrows = new ArrayList<>();
        // Exact event identity prevents canceled/pre-only attempts from spending the XIII budget.
        final Map<DamageSource, Float> absorption = new java.util.IdentityHashMap<>();

        Combat(LivingEntity wearer) {
            level = (ServerLevel) wearer.level();
            CompoundTag root = wearer.getPersistentData();
            if (!root.contains(LEDGER)) root.put(LEDGER, new CompoundTag());
            ledger = root.getCompound(LEDGER);
        }
    }

    private static Combat state(LivingEntity wearer) {
        Combat c = COMBAT.computeIfAbsent(wearer, Combat::new);
        if (c.level != wearer.level()) {
            cleanup(wearer, c);
            c.level = (ServerLevel) wearer.level();
        }
        return c;
    }

    private static long clock(LivingEntity wearer) {
        return ((ServerLevel) wearer.level()).getServer().overworld().getGameTime();
    }

    private static int mask(LivingEntity wearer) {
        if (!wearer.isAlive() || wearer.isRemoved()) return 0;
        if (wearer instanceof ServerPlayer player) {
            return player.isSpectator() ? 0 : AnahitaFirstlightLiddellItem.activeDisciplineMask(player);
        }
        if (!TrinketEffects.isSupportedWearer(wearer)) return 0;
        ItemStack stack = TrinketEffects.wornStack(wearer, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get());
        CompoundTag data = wearer.getPersistentData();
        if (stack.isEmpty()) {
            data.remove(EQUIPMENT);
            return 0;
        }
        CompoundTag session = data.getCompound(EQUIPMENT);
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!session.hasUUID("Token") || !tag.hasUUID(EQUIPMENT)
                || !session.getUUID("Token").equals(tag.getUUID(EQUIPMENT))) {
            UUID token = UUID.randomUUID();
            CustomData.update(DataComponents.CUSTOM_DATA, stack, nbt -> nbt.putUUID(EQUIPMENT, token));
            int selected = 0;
            if (wearer.getRandom().nextInt(10) == 0) selected = AnahitaFirstlightLiddellItem.ALL_DISCIPLINES;
            else {
                int count = 1 + wearer.getRandom().nextInt(3);
                while (Integer.bitCount(selected) < count) selected |= 1 << wearer.getRandom().nextInt(14);
            }
            session.putUUID("Token", token);
            session.putInt("Mask", selected);
            data.put(EQUIPMENT, session);
        }
        return session.getInt("Mask") & AnahitaFirstlightLiddellItem.ALL_DISCIPLINES;
    }

    private static boolean has(int mask, int number) { return (mask & (1 << (number - 1))) != 0; }

    private static boolean protectedTarget(Entity target) {
        return target instanceof Player || target instanceof Anahita
                || target instanceof TamableAnimal animal && animal.isTame()
                || target instanceof AbstractHorse horse && horse.isTamed();
    }

    private static boolean enemy(LivingEntity wearer, LivingEntity target) {
        return target != null && target != wearer && target.isAlive() && !target.isRemoved()
                && target.level() == wearer.level() && !protectedTarget(target) && !FriendlyMobs.isProtected(target)
                && !wearer.isAlliedTo(target) && !target.isAlliedTo(wearer)
                && (target instanceof Enemy || target instanceof Mob mob && mob.getTarget() == wearer
                    || wearer instanceof Mob mob && mob.getTarget() == target);
    }

    private static LivingEntity resolve(LivingEntity wearer, UUID id) {
        if (id == null) return null;
        Entity entity = ((ServerLevel) wearer.level()).getEntity(id);
        return entity instanceof LivingEntity living && enemy(wearer, living) ? living : null;
    }

    private static boolean allowed(LivingEntity wearer, Combat c) {
        if (!wearer.isAlive() || wearer.isRemoved() || mask(wearer) == 0 || c.level != wearer.level()
                || c.suspendedUntil > clock(wearer)) return false;
        if (wearer instanceof ServerPlayer player) {
            return player.serverLevel().getEntitiesOfClass(Anahita.class, player.getBoundingBox().inflate(64),
                    saint -> saint.isActiveChallenger(player)).isEmpty();
        }
        return !(wearer instanceof Mob mob) || !protectedTarget(mob.getTarget());
    }

    private static void engage(LivingEntity wearer, Combat c, LivingEntity target) {
        if (!enemy(wearer, target)) return;
        c.focus = target.getUUID();
        c.combatUntil = clock(wearer) + 100;
        ensureRound(wearer, c);
    }

    private static void ensureRound(LivingEntity wearer, Combat c) {
        long now = clock(wearer);
        if (c.ledger.getLong("End") > now) return;
        cleanup(wearer, c);
        CompoundTag n = c.ledger;
        n.getAllKeys().stream().toList().forEach(n::remove);
        int duration = 0, selected = mask(wearer);
        for (int i = 1; i <= 14; i++) {
            if (has(selected, i)) duration = Math.max(duration, MIN[i] + wearer.getRandom().nextInt(MAX[i] - MIN[i] + 1));
        }
        n.putLong("Start", now);
        n.putLong("End", now + Math.max(1, duration));
        n.putInt("RoundMask", selected);
        n.putFloat("Budget", 60.0F);
        n.putLong("LastMelee", now - 20);
        n.putLong("CounterReady", now + 60);
        n.putLong("BowReady", now + 8 + wearer.getRandom().nextInt(9));
        n.putLong("SidestepReady", now + 15 + wearer.getRandom().nextInt(21));
        n.putLong("MarkReady", now + 6 + wearer.getRandom().nextInt(13));
    }

    private static boolean early(Combat c, int selected, long now) {
        // Remember every entry enabled this round, so disabling an entry cannot force an early reset.
        int roundMask = c.ledger.getInt("RoundMask") | selected;
        c.ledger.putInt("RoundMask", roundMask);
        long elapsed = now - c.ledger.getLong("Start");
        for (int i = 1; i <= 14; i++) {
            if (!has(roundMask, i)) continue;
            boolean done = switch (i) {
                case 2 -> elapsed >= 80 && c.ledger.getInt("MeleeHits") >= 2;
                case 3 -> elapsed >= 80 && c.ledger.getInt("NonProjectileHits") >= 2;
                case 8 -> elapsed >= 80 && c.ledger.getInt("AlternateHits") >= 2;
                case 13 -> elapsed >= 60 && c.ledger.getFloat("Budget") <= 0;
                default -> false;
            };
            if (!done) return false;
        }
        return roundMask != 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Combat c = state(player);
        if (event.getTarget() instanceof Anahita) {
            c.suspendedUntil = clock(player) + 100;
            cleanup(player, c);
        } else if (mask(player) != 0 && event.getTarget() instanceof LivingEntity target && allowed(player, c)) {
            engage(player, c, target);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity wearer = event.getEntity();
        if (!(wearer.level() instanceof ServerLevel)) return;
        DamageSource source = event.getSource();
        if (source.getDirectEntity() instanceof DawnArrowEntity arrow && arrow.isDisciplineShot()
                && !canDisciplineArrowHit(arrow, wearer)) {
            event.setCanceled(true);
            return;
        }
        Combat c = state(wearer);
        Entity attacker = source.getEntity();
        if (attacker instanceof Anahita || source.getDirectEntity() instanceof Anahita
                || source.getDirectEntity() instanceof Projectile p && p.getOwner() instanceof Anahita) {
            c.suspendedUntil = clock(wearer) + 100;
            cleanup(wearer, c);
            return;
        }
        if (event.getAmount() <= 0 || !(attacker instanceof LivingEntity living)
                || !enemy(wearer, living) || !allowed(wearer, c)) return;
        engage(wearer, c, living);
        int selected = mask(wearer);
        if (has(selected, 5)) { event.setCanceled(true); return; }
        if (has(selected, 3) && source.is(DamageTypeTags.IS_PROJECTILE)) event.setAmount(event.getAmount() * 0.7F);
    }

    /** XI and VIII run after vanilla mitigation, before the existing amulet defense. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity wearer = event.getEntity();
        if (!(wearer.level() instanceof ServerLevel) || !(event.getSource().getEntity() instanceof LivingEntity attacker)) return;
        Combat c = state(wearer);
        if (!enemy(wearer, attacker) || !allowed(wearer, c)) return;
        engage(wearer, c, attacker);
        int selected = mask(wearer);
        float damage = event.getNewDamage();
        String type = event.getSource().typeHolder().unwrapKey().map(k -> k.location().toString()).orElse("");
        if (has(selected, 8) && !type.isEmpty() && type.equals(c.ledger.getString("AdaptedType"))) damage *= 0.65F;
        if (has(selected, 11) && damage > 35) damage = 35 + (damage - 35) * 0.5F;
        event.setNewDamage(damage);
    }

    /** Runs after the ordinary amulet defense. Only Post commits the reservation. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAbsorptionPre(LivingDamageEvent.Pre event) {
        LivingEntity wearer = event.getEntity();
        if (!(wearer.level() instanceof ServerLevel) || !(event.getSource().getEntity() instanceof LivingEntity attacker)) return;
        Combat c = state(wearer);
        if (!has(mask(wearer), 13) || !enemy(wearer, attacker) || !allowed(wearer, c)) return;
        float reserved = (float) c.absorption.values().stream().mapToDouble(Float::doubleValue).sum();
        float absorbed = Math.min(Math.max(0, event.getNewDamage()) * 0.25F,
                Math.max(0, c.ledger.getFloat("Budget") - reserved));
        c.absorption.put(event.getSource(), absorbed);
        event.setNewDamage(event.getNewDamage() - absorbed);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamagePost(LivingDamageEvent.Post event) {
        LivingEntity wearer = event.getEntity();
        if (!(wearer.level() instanceof ServerLevel)) return;
        Combat c = COMBAT.get(wearer);
        Float absorbed = c == null ? null : c.absorption.remove(event.getSource());
        if (absorbed != null) c.ledger.putFloat("Budget", Math.max(0, c.ledger.getFloat("Budget") - absorbed));
        if (event.getNewDamage() > 0 && event.getSource().getEntity() instanceof LivingEntity outgoing
                && mask(outgoing) != 0 && enemy(outgoing, wearer)) {
            Combat attacking = state(outgoing);
            if (allowed(outgoing, attacking)) engage(outgoing, attacking, wearer);
        }
        if (event.getNewDamage() <= 0 || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || c == null || !enemy(wearer, attacker) || !allowed(wearer, c)) return;
        engage(wearer, c, attacker);
        int selected = mask(wearer);
        long now = clock(wearer);
        CompoundTag n = c.ledger;
        DamageSource source = event.getSource();
        boolean projectile = source.is(DamageTypeTags.IS_PROJECTILE);
        boolean melee = !projectile && source.getDirectEntity() == attacker
                && (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
        if (has(selected, 2) && melee && now - n.getLong("LastMelee") >= 20) {
            n.putInt("MeleeHits", n.getInt("MeleeHits") + 1);
            n.putLong("LastMelee", now);
        }
        if (has(selected, 3) && !projectile) n.putInt("NonProjectileHits", n.getInt("NonProjectileHits") + 1);
        if (has(selected, 8)) {
            String type = source.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse("");
            int repeated = type.equals(n.getString("LastType")) ? n.getInt("Repeated") + 1 : 1;
            n.putString("LastType", type);
            n.putInt("Repeated", repeated);
            if (n.getString("AdaptedType").isEmpty() && repeated >= 3) n.putString("AdaptedType", type);
            else if (!n.getString("AdaptedType").isEmpty() && !type.equals(n.getString("AdaptedType")))
                n.putInt("AlternateHits", n.getInt("AlternateHits") + 1);
        }
        if (has(selected, 9)) { c.previous = null; c.lateralTicks = 0; c.lateralDirection = 0; }
        if (has(selected, 10) && melee && c.counterTarget == null && now >= n.getLong("CounterReady")) {
            c.counterTarget = attacker.getUUID(); c.counterDue = now + 30;
            n.putLong("CounterReady", now + 60);
            ring(c.level, attacker.position(), 1);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player);
    }

    @SubscribeEvent
    public static void onCompanionTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof LivingEntity living && !(living instanceof Player)
                && living.level() instanceof ServerLevel && TrinketEffects.isSupportedWearer(living)) tick(living);
    }

    private static void tick(LivingEntity wearer) {
        Combat c = state(wearer);
        int selected = mask(wearer);
        if (!allowed(wearer, c)) { cleanup(wearer, c); return; }
        LivingEntity target = wearer instanceof Mob mob && mob.getTarget() != null
                ? (enemy(wearer, mob.getTarget()) ? mob.getTarget() : null)
                : clock(wearer) <= c.combatUntil ? resolve(wearer, c.focus) : null;
        if (target == null || wearer.distanceToSqr(target) > 576) {
            cleanup(wearer, c);
            modifier(wearer.getAttribute(Attributes.MOVEMENT_SPEED), id(wearer, 14), 0);
            return;
        }
        ensureRound(wearer, c);
        long now = clock(wearer);
        if (early(c, selected, now)) { c.ledger.putLong("End", now); ensureRound(wearer, c); }
        prune(wearer, c, selected);
        controls(wearer, c, target, selected);
        if (!target.getUUID().equals(c.observed)) {
            c.observed = target.getUUID(); c.previous = null; c.lateralTicks = 0; resetUse(c);
        }
        c.arrows.removeIf(Entity::isRemoved);
        if (has(selected, 6)) interruptUse(c, target);
        if (has(selected, 9)) sidestep(wearer, c, target, now);
        if (has(selected, 10) && c.counterTarget != null && now >= c.counterDue) {
            LivingEntity counter = resolve(wearer, c.counterTarget);
            c.counterTarget = null;
            if (counter != null && wearer.distanceToSqr(counter) <= 16 && wearer.hasLineOfSight(counter)) hurt(wearer, counter);
        }
        if (has(selected, 4)) bow(wearer, c, target, now);
        if (has(selected, 12)) mark(wearer, c, target, now);
        // A Pre event which never reaches Post must not consume this or a future round.
        c.absorption.clear();
    }

    private static void bow(LivingEntity wearer, Combat c, LivingEntity target, long now) {
        if (c.bowTarget != null) {
            LivingEntity aimed = resolve(wearer, c.bowTarget);
            if (aimed == null || wearer.distanceToSqr(aimed) > 576 || wearer.distanceToSqr(aimed) <= 100
                    || !wearer.hasLineOfSight(aimed)) { c.bowTarget = null; c.arrowsRemaining = 0; return; }
            if (now >= c.bowDue) {
                DawnArrowEntity arrow = DawnBreakBowItem.shootFromDiscipline(c.level, wearer, aimed.getBoundingBox().getCenter(), 10);
                c.arrows.add(arrow);
                if (--c.arrowsRemaining == 0) {
                    c.bowTarget = null;
                    c.ledger.putLong("RangedReady", now + 50);
                } else c.bowDue = now + 8;
            }
            return;
        }
        if (c.ledger.getLong("End") - now <= 66 || now < c.ledger.getLong("BowReady")
                || now < c.ledger.getLong("RangedReady") || wearer.distanceToSqr(target) <= 100
                || wearer.distanceToSqr(target) > 576 || !wearer.hasLineOfSight(target)) return;
        c.bowTarget = target.getUUID(); c.bowDue = now + 30; c.arrowsRemaining = 3;
        c.ledger.putLong("BowReady", now + 60 + wearer.getRandom().nextInt(21));
        ring(c.level, target.position(), 1);
    }

    private static void interruptUse(Combat c, LivingEntity target) {
        ItemStack stack = target.getUseItem();
        if (!target.isUsingItem() || target.isBlocking() || stack.getItem() instanceof ShieldItem
                || stack.getUseAnimation() == UseAnim.BLOCK) { resetUse(c); return; }
        int used = target.getTicksUsingItem();
        if (c.useTicks >= 0 && used == c.useTicks + 1 && c.useStack == stack && c.useHand == target.getUsedItemHand())
            c.continuousUse++;
        else c.continuousUse = 0;
        c.useTicks = used; c.useStack = stack; c.useHand = target.getUsedItemHand();
        if (c.continuousUse >= 10) { target.stopUsingItem(); resetUse(c); }
    }

    private static void resetUse(Combat c) {
        c.useTicks = -1; c.continuousUse = 0; c.useStack = null; c.useHand = null;
    }

    private static void sidestep(LivingEntity wearer, Combat c, LivingEntity target, long now) {
        if (c.sidestep != null) {
            LivingEntity markedTarget = resolve(wearer, c.sidestepTarget);
            if (markedTarget == null) { c.sidestep = null; return; }
            if (now < c.sidestepDue) { if (now % 2 == 0) ring(c.level, c.sidestep, 2); return; }
            Vec3 marked = c.sidestep; c.sidestep = null;
            if (!wearer.hasLineOfSight(markedTarget)) return;
            Vec3 forward = marked.subtract(wearer.position()).multiply(1, 0, 1).normalize();
            if (forward.lengthSqr() == 0) return;
            Vec3 side = new Vec3(-forward.z, 0, forward.x);
            for (int sign : new int[] {1, -1}) for (int distance = 2; distance <= 5; distance++) {
                Vec3 pos = marked.add(side.scale(sign * distance));
                BlockPos block = BlockPos.containing(pos);
                if (!c.level.hasChunkAt(block) || !c.level.getWorldBorder().isWithinBounds(block)
                        || !walkable(wearer, c.level, block)
                        || !c.level.noCollision(wearer, wearer.getBoundingBox().move(pos.subtract(wearer.position())))) continue;
                if (wearer instanceof Mob mob) mob.getNavigation().stop();
                if (wearer instanceof ServerPlayer player) player.connection.teleport(pos.x, pos.y, pos.z, player.getYRot(), player.getXRot());
                else wearer.teleportTo(pos.x, pos.y, pos.z);
                return;
            }
            return;
        }
        if (c.ledger.getBoolean("SidestepUsed") || now < c.ledger.getLong("SidestepReady")
                || c.ledger.getLong("End") - now < 30 || !wearer.hasLineOfSight(target)) {
            c.previous = null; c.lateralTicks = 0; c.lateralDirection = 0; return;
        }
        Vec3 previous = c.previous; c.previous = target.position();
        if (previous == null) return;
        Vec3 horizontal = target.position().subtract(previous).multiply(1, 0, 1);
        Vec3 forward = target.position().subtract(wearer.position()).multiply(1, 0, 1).normalize();
        double side = forward.x * horizontal.z - forward.z * horizontal.x;
        int direction = horizontal.lengthSqr() < 0.0004 || Math.abs(side) < horizontal.length() * 0.55 ? 0 : side > 0 ? 1 : -1;
        if (direction != 0 && direction == c.lateralDirection) c.lateralTicks++;
        else { c.lateralDirection = direction; c.lateralTicks = direction == 0 ? 0 : 1; }
        if (c.lateralTicks >= 20) {
            c.sidestep = target.position(); c.sidestepTarget = target.getUUID(); c.sidestepDue = now + 30;
            c.ledger.putBoolean("SidestepUsed", true); c.previous = null; c.lateralTicks = 0;
            ring(c.level, c.sidestep, 1);
        }
    }

    private static boolean walkable(LivingEntity wearer, ServerLevel level, BlockPos pos) {
        if (wearer instanceof Mob mob) return WalkNodeEvaluator.getPathTypeStatic(mob, pos) == PathType.WALKABLE;
        // Players have no PathfindingContext in 1.21.1; require dry, unobstructed feet/head and a solid floor.
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                && level.getFluidState(pos).isEmpty() && level.getFluidState(pos.above()).isEmpty()
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
    }

    private static void mark(LivingEntity wearer, Combat c, LivingEntity target, long now) {
        if (c.mark != null) {
            LivingEntity markedTarget = resolve(wearer, c.markTarget);
            if (markedTarget == null) { c.mark = null; return; }
            if (now < c.markDue) { if (now % 5 == 0) ring(c.level, c.mark, 2); return; }
            Vec3 mark = c.mark; c.mark = null;
            c.ledger.putLong("MarkReady", now + 8 + wearer.getRandom().nextInt(9));
            DawnJudgementThunder thunder = ModEntities.DAWN_JUDGEMENT_THUNDER.get().create(c.level);
            if (thunder != null) { thunder.setPos(mark); c.level.addFreshEntity(thunder); }
            var box = markedTarget.getBoundingBox();
            double dx = Math.max(0, Math.max(box.minX - mark.x, mark.x - box.maxX));
            double dz = Math.max(0, Math.max(box.minZ - mark.z, mark.z - box.maxZ));
            double dy = Math.max(0, Math.max(box.minY - mark.y, mark.y - box.maxY));
            if (dx * dx + dz * dz <= 4 && dy <= 2) hurt(wearer, markedTarget);
            return;
        }
        if (c.ledger.getInt("Marks") >= 2 || now < c.ledger.getLong("MarkReady")
                || c.ledger.getLong("End") - now < 30 || wearer.distanceToSqr(target) > 144) return;
        Vec3 feet = target.position().add(0, 0.05, 0);
        var ground = c.level.clip(new ClipContext(feet, new Vec3(feet.x, c.level.getMinBuildHeight(), feet.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
        if (ground.getType() != HitResult.Type.BLOCK) { c.ledger.putLong("MarkReady", now + 10); return; }
        c.mark = ground.getLocation(); c.markTarget = target.getUUID(); c.markDue = now + 30;
        c.ledger.putInt("Marks", c.ledger.getInt("Marks") + 1);
        ring(c.level, c.mark, 2);
    }

    private static void hurt(LivingEntity wearer, LivingEntity target) {
        Combat c = state(wearer);
        if (allowed(wearer, c) && enemy(wearer, target)) {
            DamageSource source = wearer instanceof Player player ? wearer.damageSources().playerAttack(player)
                    : wearer.damageSources().mobAttack(wearer);
            target.hurt(source, 12);
        }
    }

    public static boolean canDisciplineArrowHit(DawnArrowEntity arrow, LivingEntity target) {
        return arrow.getOwner() instanceof LivingEntity wearer && enemy(wearer, target) && validDisciplineArrow(arrow);
    }

    public static boolean validDisciplineArrow(DawnArrowEntity arrow) {
        if (!(arrow.getOwner() instanceof LivingEntity wearer) || !(wearer.level() instanceof ServerLevel)) return false;
        Combat c = COMBAT.get(wearer);
        return c != null && c.level == arrow.level() && c.arrows.contains(arrow) && allowed(wearer, c)
                && has(mask(wearer), 4) && c.ledger.getLong("End") > clock(wearer);
    }

    private static ResourceLocation id(LivingEntity wearer, int number) {
        return EndboundEmber.id("anahita_amulet_control/" + wearer.getUUID() + "/" + number);
    }

    private static void modifier(AttributeInstance attribute, ResourceLocation id, double amount) {
        if (attribute == null) return;
        var current = attribute.getModifier(id);
        if (current != null && current.amount() == amount) return;
        if (current != null) attribute.removeModifier(id);
        if (amount != 0) attribute.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void clearControls(LivingEntity wearer, Combat c) {
        modifier(wearer.getAttribute(Attributes.MOVEMENT_SPEED), id(wearer, 14), 0);
        if (c.controlled == null) return;
        modifier(c.controlled.getAttribute(Attributes.MOVEMENT_SPEED), id(wearer, 1), 0);
        modifier(c.controlled.getAttribute(Attributes.MOVEMENT_SPEED), id(wearer, 7), 0);
        modifier(c.controlled.getAttribute(Attributes.ATTACK_SPEED), id(wearer, 2), 0);
        modifier(c.controlled.getAttribute(Attributes.JUMP_STRENGTH), id(wearer, 7), 0);
        c.controlled = null;
    }

    private static void controls(LivingEntity wearer, Combat c, LivingEntity target, int selected) {
        if (c.controlled != target) clearControls(wearer, c);
        c.controlled = target;
        modifier(target.getAttribute(Attributes.MOVEMENT_SPEED), id(wearer, 1), has(selected, 1) ? -0.20 : 0);
        modifier(target.getAttribute(Attributes.ATTACK_SPEED), id(wearer, 2), has(selected, 2) ? -0.35 : 0);
        modifier(target.getAttribute(Attributes.MOVEMENT_SPEED), id(wearer, 7), has(selected, 7) ? -0.25 : 0);
        modifier(target.getAttribute(Attributes.JUMP_STRENGTH), id(wearer, 7), has(selected, 7) ? -1 : 0);
        modifier(wearer.getAttribute(Attributes.MOVEMENT_SPEED), id(wearer, 14),
                has(selected, 14) ? wearer.getHealth() <= wearer.getMaxHealth() * 0.25F ? 0.35 : 0.20 : 0);
    }

    private static void prune(LivingEntity wearer, Combat c, int selected) {
        clearControls(wearer, c);
        if (!has(selected, 14)) modifier(wearer.getAttribute(Attributes.MOVEMENT_SPEED), id(wearer, 14), 0);
        if (!has(selected, 4)) {
            c.bowTarget = null; c.arrowsRemaining = 0;
            c.arrows.forEach(Entity::discard); c.arrows.clear();
        }
        if (!has(selected, 6)) resetUse(c);
        if (!has(selected, 9)) { c.sidestep = null; c.previous = null; c.lateralTicks = 0; c.lateralDirection = 0; }
        if (!has(selected, 10)) c.counterTarget = null;
        if (!has(selected, 12)) c.mark = null;
    }

    /** Cleanup deliberately leaves End, Budget, counts and schedules in the ledger. */
    private static void cleanup(LivingEntity wearer, Combat c) {
        prune(wearer, c, 0);
        c.observed = null;
        c.absorption.clear();
    }

    public static void refresh(ServerPlayer player) {
        Combat c = state(player);
        if (!allowed(player, c)) cleanup(player, c);
        else {
            int selected = mask(player);
            c.ledger.putInt("RoundMask", c.ledger.getInt("RoundMask") | selected);
            prune(player, c, selected);
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity living) {
            Combat c = COMBAT.remove(living);
            if (c != null) cleanup(living, c);
            for (var entry : new ArrayList<>(COMBAT.entrySet())) {
                if (entry.getValue().controlled == living) clearControls(entry.getKey(), entry.getValue());
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Combat c = COMBAT.remove(event.getEntity());
        if (c != null) cleanup(event.getEntity(), c);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        Combat c = COMBAT.remove(event.getEntity());
        if (c != null) cleanup(event.getEntity(), c);
    }

    private static void ring(ServerLevel level, Vec3 center, double radius) {
        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2 * i / 24;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x + Math.cos(angle) * radius,
                    center.y + 0.08, center.z + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
        }
    }
}
