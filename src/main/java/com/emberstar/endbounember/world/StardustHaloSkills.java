package com.emberstar.endbounember.world;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;
import com.emberstar.endbounember.network.StardustVoidZoneStatePayload;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class StardustHaloSkills {
    public static final ResourceKey<DamageType> VOID_DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "void_disintegration"));
    /** 每个 tick 朝中心牵引的速度增量；引力黑洞为 0.25，领域明显更强。 */
    private static final double PULL_PER_TICK = 0.55D;
    private static final Map<UUID, VoidZone> ACTIVE_ZONES = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN_UNTIL = new HashMap<>();

    private StardustHaloSkills() {
    }

    public static void cast(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        if (!StardustWitchHaloEvents.wearingStardustHalo(player)) {
            player.displayClientMessage(Component.translatable("message.endbound_ember.void_erasure.requires_halo"), true);
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) return;
        long now = server.getTickCount();
        Long until = COOLDOWN_UNTIL.get(player.getUUID());
        if (until != null && until > now) {
            player.displayClientMessage(Component.translatable("message.endbound_ember.void_erasure.cooldown",
                    (until - now + 19L) / 20L), true);
            return;
        }

        VoidZone previous = ACTIVE_ZONES.remove(player.getUUID());
        if (previous != null) finalizeZone(server, previous);
        Vec3 center = findTarget(player);
        ACTIVE_ZONES.put(player.getUUID(), new VoidZone(player.getUUID(), player.level().dimension(), center,
                Config.STARDUST_HALO_VOID_RADIUS.get(), player.level().getGameTime(),
                Config.STARDUST_HALO_VOID_DURATION.get()));
        COOLDOWN_UNTIL.put(player.getUUID(), now + Config.STARDUST_HALO_VOID_COOLDOWN.get());
        broadcastZones(server);
        player.displayClientMessage(Component.translatable("message.endbound_ember.void_erasure.cast"), true);
    }

    private static Vec3 findTarget(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 direction = player.getLookAngle().scale(32.0D);
        HitResult blockHit = player.level().clip(new ClipContext(
                eye, eye.add(direction), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player.level(), player, eye, blockHit.getLocation(),
                player.getBoundingBox().expandTowards(direction).inflate(1.0D),
                entity -> !entity.isSpectator() && entity.isPickable());
        return entityHit != null ? entityHit.getLocation() : blockHit.getLocation();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long now = server.getTickCount();
        Set<UUID> finished = new HashSet<>();
        for (Map.Entry<UUID, VoidZone> entry : ACTIVE_ZONES.entrySet()) {
            VoidZone zone = entry.getValue();
            ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
            if (owner == null || !owner.isAlive() || !StardustWitchHaloEvents.wearingStardustHalo(owner)) {
                finalizeZone(server, zone);
                finished.add(entry.getKey());
                continue;
            }
            zone.remainingTicks--;
            if (owner.level() instanceof ServerLevel level && level.dimension().equals(zone.dimension)) {
                applyErosion(level, zone, owner);
            }
            if (zone.remainingTicks <= 0) {
                finalizeZone(server, zone);
                finished.add(entry.getKey());
            }
        }
        for (UUID id : finished) ACTIVE_ZONES.remove(id);
        if (!finished.isEmpty() || (now % 20 == 0 && !ACTIVE_ZONES.isEmpty())) broadcastZones(server);
        COOLDOWN_UNTIL.entrySet().removeIf(e -> e.getValue() <= now);
    }

    private static void applyErosion(ServerLevel level, VoidZone zone, ServerPlayer owner) {
        float damage = Config.STARDUST_HALO_VOID_DPS.get().floatValue();
        double accumulatedCap = owner.getMaxHealth() * 5.0D;
        for (Entity entity : level.getEntities(owner, zone.boundingBox())) {
            if (!zone.contains(entity)) continue;
            if (entity instanceof Projectile projectile) {
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        projectile.getX(), projectile.getY(), projectile.getZ(),
                        4, 0.05D, 0.05D, 0.05D, 0.01D);
                projectile.discard();
                continue;
            }
            if (!(entity instanceof LivingEntity living) || isExempt(living, zone.owner)) continue;
            pullTowardsCenter(living, zone);
            float before = living.getHealth() + living.getAbsorptionAmount();
            living.hurt(level.damageSources().source(VOID_DAMAGE_TYPE, owner), damage);
            // 无敌、事件取消和减伤均不得凭空增加终结结算量。
            float dealt = Math.max(0.0F, before - living.getHealth() - living.getAbsorptionAmount());
            if (dealt > 0.0F) {
                double accumulated = zone.accumulatedDamage.getOrDefault(living.getUUID(), 0.0D);
                zone.accumulatedDamage.put(living.getUUID(), Math.min(accumulatedCap, accumulated + dealt));
            }
        }
    }

    /** 类似引力黑洞但更强的向心牵引，只作用于领域内的合法目标。 */
    private static void pullTowardsCenter(LivingEntity living, VoidZone zone) {
        Vec3 offset = zone.pullPoint().subtract(living.position());
        double distance = offset.length();
        if (distance <= 0.75D) return;
        double step = Math.min(PULL_PER_TICK, distance - 0.75D);
        living.setDeltaMovement(living.getDeltaMovement().add(offset.scale(step / distance)));
        living.hurtMarked = true;
    }

    private static boolean isExempt(LivingEntity living, UUID owner) {
        return !living.isAlive() || living.getUUID().equals(owner)
                || living instanceof ZombieGirl || living instanceof Anahita
                // 车万女仆（野生与驯服）是友方单位，不能被领域侵蚀或终结。
                || ZombieGirl.isProtectedMaid(living.getType())
                || living instanceof Player player && (player.isCreative() || player.isSpectator());
    }

    private static void finalizeZone(MinecraftServer server, VoidZone zone) {
        ServerLevel level = server.getLevel(zone.dimension);
        if (level == null) return;
        double multiplier = Config.STARDUST_HALO_VOID_FINAL_MULTIPLIER.get();
        if (multiplier <= 0.0D) return;
        Player rawOwner = level.getPlayerByUUID(zone.owner);
        ServerPlayer owner = rawOwner instanceof ServerPlayer sp ? sp : null;
        double baseCap = owner != null ? owner.getMaxHealth() * 5.0D : 100.0D;
        for (Entity entity : level.getEntities(null, zone.boundingBox())) {
            if (!zone.contains(entity)) continue;
            if (!(entity instanceof LivingEntity living) || isExempt(living, zone.owner)) continue;
            Double accumulated = zone.accumulatedDamage.get(living.getUUID());
            if (accumulated == null || accumulated <= 0.0D) continue;
            float finalDamage = (float) Math.min(baseCap, accumulated * multiplier);
            finalDamage = Math.min(finalDamage, living.getMaxHealth() * 0.8F);
            living.hurt(level.damageSources().source(VOID_DAMAGE_TYPE, owner), finalDamage);
        }
    }

    private static void sendZones(ServerPlayer player) {
        var dimension = player.level().dimension();
        var zones = ACTIVE_ZONES.values().stream()
                .filter(zone -> zone.dimension.equals(dimension))
                .map(zone -> new StardustVoidZoneStatePayload.Zone(zone.owner, zone.center, zone.radius,
                        zone.startedAt, zone.duration))
                .toList();
        PacketDistributor.sendToPlayer(player, new StardustVoidZoneStatePayload(dimension.location(), zones));
    }

    private static void broadcastZones(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) sendZones(player);
    }

    private static void removeZone(Player player) {
        if (ACTIVE_ZONES.remove(player.getUUID()) != null && player.getServer() != null) {
            broadcastZones(player.getServer());
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        removeZone(event.getEntity());
        COOLDOWN_UNTIL.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player) sendZones(player);
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        removeZone(event.getEntity());
        if (event.getEntity() instanceof ServerPlayer player) sendZones(player);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered()) {
            removeZone(event.getEntity());
            COOLDOWN_UNTIL.remove(event.getEntity().getUUID());
        }
        if (event.getEntity() instanceof ServerPlayer player) sendZones(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        removeZone(event.getEntity());
        COOLDOWN_UNTIL.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE_ZONES.clear();
        COOLDOWN_UNTIL.clear();
    }

    private static final class VoidZone {
        final UUID owner;
        final ResourceKey<Level> dimension;
        final Vec3 center;
        final int radius;
        final long startedAt;
        final int duration;
        int remainingTicks;
        final Map<UUID, Double> accumulatedDamage = new HashMap<>();

        VoidZone(UUID owner, ResourceKey<Level> dimension, Vec3 center, int radius, long startedAt, int duration) {
            this.owner = owner;
            this.dimension = dimension;
            this.center = center;
            this.radius = radius;
            this.startedAt = startedAt;
            this.duration = duration;
            this.remainingTicks = duration;
        }

        AABB boundingBox() {
            return new AABB(center.x - radius, center.y - radius, center.z - radius,
                    center.x + radius, center.y + radius, center.z + radius);
        }

        /** 领域范围是以中心为球心、radius 为半径的球体，而非立方体。 */
        boolean contains(Entity entity) {
            AABB box = entity.getBoundingBox();
            double dx = Math.max(Math.max(box.minX - center.x, 0.0D), center.x - box.maxX);
            double dy = Math.max(Math.max(box.minY - center.y, 0.0D), center.y - box.maxY);
            double dz = Math.max(Math.max(box.minZ - center.z, 0.0D), center.z - box.maxZ);
            return dx * dx + dy * dy + dz * dz <= (double) radius * radius;
        }

        Vec3 pullPoint() {
            return center.add(0.0D, 0.5D, 0.0D);
        }
    }
}
