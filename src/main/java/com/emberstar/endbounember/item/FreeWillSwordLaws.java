package com.emberstar.endbounember.item;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.enchantment.DawnEnchantment;
import com.emberstar.endbounember.enchantment.FreeWillEnchantments;
import com.emberstar.endbounember.entity.DawnSwordQiEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class FreeWillSwordLaws {
    public static final int COUNT = 14;
    private static final String SELECTION = "EndboundEmberSwordLaw";
    private static final String HEAL_BLOCK_UNTIL = "EndboundEmberSwordLawHealBlockUntil";
    private static final int[] COOLDOWN = {0, 0, 180, 160, 160, 200, 160, 160, 240, 240, 280, 200, 240, 240, 360};
    private static final WeakHashMap<ServerPlayer, State> STATES = new WeakHashMap<>();

    private static final class State {
        final long[] cooldown = new long[COUNT + 1];
        long nextCast, nextSelect, readyUntil, comboUntil, recentlyHurtUntil, freeCastUntil;
        UUID target, protectedAlly;
        int hits;
        float storedDamage, sharedDamage, armorBreakBonus;
        boolean cleansed, followUp;
        Scar scar;

        void clearStance() {
            target = protectedAlly = null;
            hits = 0;
            readyUntil = comboUntil = freeCastUntil = 0;
            armorBreakBonus = 0;
            cleansed = followUp = false;
        }
    }

    private record Scar(Vec3 start, Vec3 end, float damage, long until, Set<UUID> hit) {}

    private FreeWillSwordLaws() {}

    public static boolean wielding(Player player) {
        return player.getMainHandItem().getItem() instanceof SwordOfTheFreeWillItem sword && sword.isEnhanced();
    }

    public static boolean available(Player player) {
        return player.isAlive() && !player.isSpectator() && wielding(player);
    }

    public static int law(Player player) {
        int value = player.getPersistentData().getInt(SELECTION);
        return value >= 1 && value <= COUNT ? value : 1;
    }

    public static void select(ServerPlayer player, int value) {
        if (!available(player) || value < 1 || value > COUNT || value == law(player)) return;
        State state = state(player);
        long now = player.level().getGameTime();
        if (state.nextSelect > now) return;
        settle(player, state);
        state.clearStance();
        state.nextSelect = now + 15;
        player.getPersistentData().putInt(SELECTION, value);
        player.displayClientMessage(Component.translatable("endbound_ember.sword_law.selected", label(value)), true);
    }

    public static Component label(int law) {
        return Component.translatable("endbound_ember.sword_law." + law);
    }

    private static State state(ServerPlayer player) {
        return STATES.computeIfAbsent(player, ignored -> new State());
    }

    public static void cast(ServerPlayer player) {
        if (!available(player)) return;
        int selected = law(player);
        if (selected == 1) { feedback(player, "passive"); return; }
        State state = state(player);
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        boolean free = selected == 12 && state.freeCastUntil > now;
        // 第十二律的免费再挥是共享施放间隔的唯一例外，否则 3 秒窗口必然无法使用。
        if ((!free && state.nextCast > now) || state.nextSelect > now) return;
        if (!free && state.cooldown[selected] > now) {
            player.displayClientMessage(Component.translatable("endbound_ember.sword_law.cooldown",
                    (state.cooldown[selected] - now + 19) / 20), true);
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        float attack = attack(player);
        switch (selected) {
            case 2 -> state.readyUntil = now + 180;
            case 3 -> {
                Vec3 start = player.position().add(0, player.getBbHeight() * 0.5, 0);
                Vec3 end = start.add(dash(player, 6));
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(2),
                        e -> canHit(player, e))) {
                    boolean along = crosses(target, start, end, 0.8);
                    boolean last = target.getBoundingBox().getCenter().distanceToSqr(end) <= 4;
                    if (along || last) hit(player, target, attack * ((along ? 3 : 0) + (last ? 2 : 0)), false);
                }
                wave(player, eye, horizontal(player), Math.max(1, start.distanceTo(end)));
            }
            case 4 -> {
                List<LivingEntity> targets = cone(player, 6, 0.5);
                for (LivingEntity target : targets) hit(player, target, attack * (targets.size() >= 3 ? 4.5F : 3), false);
                for (int angle : new int[] {-60, 0, 60}) wave(player, eye, look.yRot((float) Math.toRadians(angle)), 6);
            }
            case 5 -> {
                Vec3 end = level.clip(new ClipContext(eye, eye.add(look.scale(7)), ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, player)).getLocation();
                state.scar = new Scar(eye, end, attack * 3.5F, now + 80, new HashSet<>());
                tickScar(player, state.scar, now);
                wave(player, eye, look, Math.max(0.25, eye.distanceTo(end)));
            }
            case 6 -> {
                List<LivingEntity> targets = cone(player, 6, 0.5);
                dash(player, -4);
                for (LivingEntity target : targets) hit(player, target, attack * (state.recentlyHurtUntil > now ? 6 : 4), false);
                wave(player, eye, look, 5);
            }
            case 7 -> {
                state.readyUntil = now + 20;
                level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 1, 1);
            }
            case 8 -> {
                settle(player, state);
                state.readyUntil = now + 60;
            }
            case 9, 12, 13, 14 -> {
                if (selected == 14 && (state.readyUntil <= now || state.target == null)) {
                    feedback(player, "finale_unready"); return;
                }
                LivingEntity target = aim(player, selected == 14 ? state.target : null);
                if (target == null) { feedback(player, "no_target"); return; }
                boolean execute = selected == 13 && target.getHealth() < target.getMaxHealth() * 0.2F;
                boolean killed = hit(player, target, attack * (selected == 14 ? 10 : execute ? 9 : free ? 5 : 4),
                        execute || selected == 14);
                if (selected == 14) state.clearStance();
                if (free) state.freeCastUntil = 0;
                if (killed || selected == 9) {
                    if (selected == 9 && target.isAlive()) target.getPersistentData().putLong(HEAL_BLOCK_UNTIL, now + 100);
                    if (selected == 12 && !free && target.isDeadOrDying()) {
                        state.freeCastUntil = now + 60;
                        feedback(player, "encore");
                    }
                }
                wave(player, eye, target.getBoundingBox().getCenter().subtract(eye), 6);
            }
            case 10 -> {
                state.cleansed = player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN)
                        | player.removeEffect(MobEffects.WEAKNESS) | player.removeEffect(MobEffects.BLINDNESS);
                state.readyUntil = Long.MAX_VALUE;
            }
            case 11 -> {
                LivingEntity ally = allyAim(player);
                if (ally == null) { feedback(player, "no_ally"); return; }
                state.protectedAlly = ally.getUUID();
                state.sharedDamage = 0;
                state.followUp = false;
                state.readyUntil = now + 60;
            }
            default -> { return; }
        }
        state.nextCast = now + 60;
        if (!free) state.cooldown[selected] = now + COOLDOWN[selected];
    }

    private static Vec3 horizontal(ServerPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    private static Vec3 dash(ServerPlayer player, int distance) {
        ServerLevel level = player.serverLevel();
        Vec3 start = player.position();
        Vec3 step = horizontal(player).scale(Math.signum(distance) * 0.25);
        Vec3 moved = Vec3.ZERO;
        if (player.isPassenger() || player.isSleeping()) return moved;
        for (int i = 0; i < Math.abs(distance) * 4; i++) {
            Vec3 candidate = moved.add(step);
            AABB box = player.getBoundingBox().move(candidate);
            if (!level.hasChunkAt(BlockPos.containing(start.add(candidate))) || !level.getWorldBorder().isWithinBounds(box)
                    || !level.noCollision(player, box)) break;
            moved = candidate;
        }
        if (moved.lengthSqr() > 0) {
            Vec3 pos = start.add(moved);
            player.teleportTo(pos.x, pos.y, pos.z);
        }
        return moved;
    }

    private static boolean crosses(LivingEntity target, Vec3 start, Vec3 end, double radius) {
        AABB box = target.getBoundingBox().inflate(radius);
        return box.contains(start) || box.clip(start, end).isPresent();
    }

    private static boolean canHit(ServerPlayer player, LivingEntity target) {
        return DawnEnchantment.canHit(player, target)
                && (!(target instanceof OwnableEntity pet) || !player.getUUID().equals(pet.getOwnerUUID()));
    }

    private static List<LivingEntity> cone(ServerPlayer player, double range, double cosine) {
        Vec3 eye = player.getEyePosition(), look = horizontal(player);
        return player.serverLevel().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range), target -> {
            Vec3 delta = target.getBoundingBox().getCenter().subtract(eye);
            Vec3 horizontal = new Vec3(delta.x, 0, delta.z);
            return canHit(player, target) && delta.lengthSqr() <= range * range
                    && (horizontal.lengthSqr() < 0.01 || look.dot(horizontal.normalize()) >= cosine)
                    && player.hasLineOfSight(target);
        });
    }

    private static LivingEntity aim(ServerPlayer player, UUID required) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(6));
        return player.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1),
                target -> (required == null || required.equals(target.getUUID())) && canHit(player, target)
                        && crosses(target, eye, end, 0.45) && player.hasLineOfSight(target)).stream()
                .min(Comparator.comparingDouble(target -> target.distanceToSqr(eye))).orElse(null);
    }

    private static boolean ally(ServerPlayer player, LivingEntity other) {
        return other != player && other.isAlive() && !other.isSpectator()
                && (player.isAlliedTo(other) || other.isAlliedTo(player)
                        || other instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID()));
    }

    private static LivingEntity allyAim(ServerPlayer player) {
        Vec3 eye = player.getEyePosition(), end = eye.add(player.getLookAngle().scale(8));
        return player.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1),
                target -> ally(player, target) && target.distanceToSqr(player) <= 64
                        && crosses(target, eye, end, 0.5) && player.hasLineOfSight(target)).stream()
                .min(Comparator.comparingDouble(target -> target.distanceToSqr(eye))).orElse(null);
    }

    private static float attack(ServerPlayer player) {
        return (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    private static boolean hit(ServerPlayer player, LivingEntity target, float damage, boolean bypassArmor) {
        if (!canHit(player, target) || damage <= 0) return false;
        // 不修改目标无敌帧；蓝火伤害类型由数据包标记为无视护甲。
        return target.hurt(player.damageSources().source(bypassArmor
                ? FreeWillEnchantments.BLUE_FLAME : FreeWillEnchantments.FREE_WILL_LIGHT, player), damage);
    }

    private static void feedback(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("endbound_ember.sword_law." + key), true);
    }

    private static void wave(ServerPlayer player, Vec3 start, Vec3 direction, double range) {
        if (direction.lengthSqr() < 1.e-6) return;
        DawnSwordQiEntity qi = new DawnSwordQiEntity(player.serverLevel(), player, start, direction, range);
        qi.setSoulFire(true);
        player.serverLevel().addFreshEntity(qi);
    }

    private static void tickScar(ServerPlayer player, Scar scar, long now) {
        ServerLevel level = player.serverLevel();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(scar.start, scar.end).inflate(1),
                entity -> canHit(player, entity) && crosses(entity, scar.start, scar.end, 0.65))) {
            if (scar.hit.add(target.getUUID()) && hit(player, target, scar.damage, false)) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), player);
            }
        }
        if (now % 5 == 0) {
            for (int i = 0; i <= 14; i++) {
                Vec3 pos = scar.start.lerp(scar.end, i / 14.0);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y, pos.z, 1, 0, 0, 0, 0);
            }
        }
    }

    // 暂存的代价不可因换剑、换律或过期而消失；直接扣除吸收和生命以避免无敌帧吞掉补扣。
    private static void settle(ServerPlayer player, State state) {
        float debt = state.storedDamage;
        state.storedDamage = 0;
        if (debt <= 0 || !player.isAlive()) return;
        float absorbed = Math.min(debt, player.getAbsorptionAmount());
        player.setAbsorptionAmount(player.getAbsorptionAmount() - absorbed);
        player.setHealth(player.getHealth() - (debt - absorbed));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void parry(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow) || !(event.getRayTraceResult() instanceof EntityHitResult result)
                || !(result.getEntity() instanceof ServerPlayer player) || !available(player) || law(player) != 7
                || arrow.getOwner() == player) return;
        State state = STATES.get(player);
        if (state == null || state.readyUntil <= player.level().getGameTime()) return;
        Vec3 velocity = arrow.getDeltaMovement();
        if (velocity.lengthSqr() < 1.e-6 || player.getLookAngle().dot(velocity.normalize()) >= -0.5) return;
        event.setCanceled(true);
        arrow.discard();
        state.readyUntil = 0;
        if (arrow.getOwner() instanceof LivingEntity shooter && canHit(player, shooter)
                && shooter.distanceToSqr(player) <= 24 * 24 && player.hasLineOfSight(shooter)) {
            hit(player, shooter, attack(player) * 5, false);
        }
        wave(player, player.getEyePosition(), velocity.scale(-1), 7);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1, 1.1F);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void incoming(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !isSwordMelee(event.getSource(), player)
                || !canHit(player, event.getEntity()) || player.getAttackStrengthScale(0.5F) < 0.9F) return;
        State state = state(player);
        // 第二律在护甲结算前记录目标的护甲减免，随后在 Pre 阶段附加无视护甲的蓝火伤害。
        if (law(player) == 2 && state.readyUntil > player.level().getGameTime()) {
            float raw = event.getAmount();
            float armor = event.getEntity().getArmorValue();
            float toughness = (float) event.getEntity().getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            float effective = Math.min(20, Math.max(armor / 5, armor - raw / (2 + toughness / 4)));
            state.armorBreakBonus = attack(player) * (effective / 25 >= 0.30F ? 8 : 5);
            state.readyUntil = 0;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void prepareDamage(LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0) return;
        LivingEntity victim = event.getEntity();
        long now = victim.level().getGameTime();
        if (victim instanceof ServerPlayer defender && available(defender) && law(defender) == 8
                && event.getSource().getEntity() instanceof LivingEntity enemy
                && (enemy instanceof Enemy || enemy.getType().getCategory() == MobCategory.MONSTER)
                && canHit(defender, enemy)) {
            State guard = STATES.get(defender);
            if (guard != null && guard.readyUntil > now && guard.storedDamage < 20) {
                float stored = Math.min(20 - guard.storedDamage, event.getNewDamage() * 0.75F);
                guard.storedDamage += stored;
                event.setNewDamage(event.getNewDamage() - stored);
            }
        }
        if (event.getNewDamage() <= 0) return;
        // 保护指定友军：在友军本次最终伤害中减去分担量，并由施法者承担同等伤害。
        for (var entry : STATES.entrySet()) {
            ServerPlayer protector = entry.getKey();
            State guard = entry.getValue();
            if (guard.protectedAlly == null || !guard.protectedAlly.equals(victim.getUUID())
                    || guard.readyUntil <= now || !available(protector) || law(protector) != 11
                    || protector.level() != victim.level() || !ally(protector, victim)) continue;
            float shared = Math.min(16, event.getNewDamage() * 0.70F);
            guard.protectedAlly = null;
            guard.readyUntil = 0;
            if (shared <= 0) break;
            event.setNewDamage(event.getNewDamage() - shared);
            float before = protector.getHealth() + protector.getAbsorptionAmount();
            // 只转给施法者，绝不反向伤害友军；无敌帧拒绝转伤时不得减免友军伤害。
            if (protector.hurt(protector.damageSources().magic(), shared)) {
                guard.sharedDamage = Math.min(shared, Math.max(0, before - protector.getHealth() - protector.getAbsorptionAmount()));
                event.setNewDamage(event.getNewDamage() + shared - guard.sharedDamage);
                guard.followUp = guard.sharedDamage > 0;
            } else {
                event.setNewDamage(event.getNewDamage() + shared);
            }
            break;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !isSwordMelee(event.getSource(), player)
                || !canHit(player, victim) || player.getAttackStrengthScale(0.5F) < 0.9F) return;
        State state = state(player);
        int selected = law(player);
        if (selected == 2 && state.armorBreakBonus > 0) {
            // Pre 阶段护甲已经结算，在这里附加的伤害不会再被护甲削减。
            event.setNewDamage(event.getNewDamage() + state.armorBreakBonus);
            state.armorBreakBonus = 0;
        } else if (selected == 1) {
            // 本次事件结算额外伤害，避免重新 hurt 被无敌帧吞掉。
            event.setNewDamage(event.getNewDamage() + attack(player) * (state.hits == 2 && victim.getUUID().equals(state.target)
                    && state.comboUntil > now ? 5 : 2));
        } else if (selected == 8 && state.readyUntil > now) {
            event.setNewDamage(event.getNewDamage() + attack(player) * 4 + state.storedDamage * 2.5F);
            state.storedDamage = 0;
            state.readyUntil = 0;
        } else if (selected == 10 && state.readyUntil > now) {
            event.setNewDamage(event.getNewDamage() + attack(player) * (state.cleansed ? 6 : 3));
            state.readyUntil = 0;
        } else if (selected == 11 && state.followUp) {
            event.setNewDamage(event.getNewDamage() + attack(player) * 3 + state.sharedDamage);
            state.followUp = false;
            state.sharedDamage = 0;
        }
    }

    private static boolean isSwordMelee(DamageSource source, ServerPlayer player) {
        return available(player) && source.getDirectEntity() == player && source.is(DamageTypes.PLAYER_ATTACK);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHit(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0) return;
        LivingEntity target = event.getEntity();
        if (target instanceof ServerPlayer defender && available(defender) && law(defender) == 6) {
            state(defender).recentlyHurtUntil = defender.level().getGameTime() + 20;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !isSwordMelee(event.getSource(), player)
                || !canHit(player, target) || player.getAttackStrengthScale(0.5F) < 0.9F) return;
        int selected = law(player);
        if (selected != 1 && selected != 14) return;
        State state = state(player);
        long now = player.level().getGameTime();
        if (selected == 14 && state.readyUntil > now) return;
        UUID id = target.getUUID();
        state.hits = id.equals(state.target) && state.comboUntil > now ? state.hits + 1 : 1;
        state.target = id;
        state.comboUntil = now + 120;
        if (state.hits != 3) return;
        state.hits = 0;
        if (selected == 14) {
            state.readyUntil = now + 80;
            feedback(player, "finale_ready");
        }
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide() && entity.getPersistentData().getLong(HEAL_BLOCK_UNTIL) > entity.level().getGameTime()) {
            event.setAmount(event.getAmount() * 0.2F);
        }
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        State state = STATES.get(player);
        if (state == null) return;
        long now = player.level().getGameTime();
        if (!available(player)) {
            settle(player, state);
            state.clearStance();
            state.scar = null;
            state.recentlyHurtUntil = 0;
            return;
        }
        if (law(player) == 8 && state.readyUntil <= now) settle(player, state);
        if (law(player) == 2 && state.readyUntil <= now) state.armorBreakBonus = 0;
        if (state.scar != null) {
            if (state.scar.until <= now) state.scar = null;
            else tickScar(player, state.scar, now);
        }
        if (law(player) == 7 && state.readyUntil > now && now % 4 == 0) {
            Vec3 front = player.getEyePosition().add(player.getLookAngle().scale(0.8));
            player.serverLevel().sendParticles(ParticleTypes.END_ROD, front.x, front.y, front.z, 8, 0.3, 0.4, 0.3, 0);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getOriginal() instanceof ServerPlayer previous)) return;
        player.getPersistentData().putInt(SELECTION, law(previous));
        State old = STATES.remove(previous);
        if (old != null) {
            State replacement = state(player);
            System.arraycopy(old.cooldown, 0, replacement.cooldown, 0, old.cooldown.length);
            replacement.nextCast = old.nextCast;
            replacement.nextSelect = old.nextSelect;
        }
    }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        State state = STATES.get(player);
        if (state != null) {
            settle(player, state);
            state.clearStance();
            state.scar = null;
            state.recentlyHurtUntil = 0;
        }
    }
}
