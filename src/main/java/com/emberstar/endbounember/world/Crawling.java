package com.emberstar.endbounember.world;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.CrawlPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class Crawling {
    private static final Set<UUID> ACTIVE = new HashSet<>();

    private Crawling() {
    }

    public static boolean canCrawl(Player player) {
        return player.isAlive() && !player.isRemoved() && !player.isSleeping()
                && !player.isPassenger() && !player.isSpectator() && !player.getAbilities().flying
                && !player.isFallFlying() && !player.isAutoSpinAttack();
    }

    public static void forceCrawl(Player player) {
        player.setForcedPose(Pose.SWIMMING);
        // setForcedPose 本身不刷新碰撞箱；立即应用，避免客户端视角与碰撞滞后一刻。
        player.setPose(Pose.SWIMMING);
    }

    public static void releasePose(Player player) {
        // 仅释放仍属于爬行的姿态；不覆盖其他模组后来设置的不同强制姿态。
        if (player.getForcedPose() == Pose.SWIMMING) player.setForcedPose(null);
        // 不强设 STANDING：由原版 updatePlayerPose 按空间决定是否继续爬行。
    }

    public static void request(ServerPlayer player, boolean enabled) {
        boolean owned = ACTIVE.contains(player.getUUID());
        if (enabled && canCrawl(player)
                && (player.getForcedPose() == null || (owned && player.getForcedPose() == Pose.SWIMMING))) {
            ACTIVE.add(player.getUUID());
            forceCrawl(player);
        } else {
            clear(player, false);
        }
        sync(player);
    }

    private static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new CrawlPayload(ACTIVE.contains(player.getUUID())));
    }

    private static void clear(Player player, boolean notify) {
        if (ACTIVE.remove(player.getUUID())) {
            releasePose(player);
            if (notify && player instanceof ServerPlayer serverPlayer) sync(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player && ACTIVE.contains(player.getUUID())
                && (!canCrawl(player) || player.getForcedPose() != Pose.SWIMMING)) {
            clear(player, true);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player, true);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer) clear(event.getOriginal(), false);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clear(player, false);
            sync(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clear(player, false);
            sync(player);
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player, false);
    }
}
