package com.emberstar.endbounember.world;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;
import com.emberstar.endbounember.network.LifeHaloStatePayload;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** 生命光环的两个服务端主动技能；不改写被动、无敌标记或伤害减免。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class LifeHaloSkills {
    public static final String DEW_TRANSLATION_KEY = "endbound_ember.life_halo.dew.name";
    public static final String REVIVAL_TRANSLATION_KEY = "endbound_ember.life_halo.revival.name";
    private static final String DEW_READY_MESSAGE = "endbound_ember.life_halo.dew.ready";
    private static final String REVIVAL_READY_MESSAGE = "endbound_ember.life_halo.revival.ready";
    private static final String COOLDOWN_MESSAGE = "endbound_ember.life_halo.cooldown";
    private static final String DEW_STARTED_MESSAGE = "endbound_ember.life_halo.dew.started";
    private static final String DEW_NOT_ENOUGH_MESSAGE = "endbound_ember.life_halo.dew.not_enough";
    private static final String DEW_BURST_MESSAGE = "endbound_ember.life_halo.dew.burst";
    private static final String REVIVAL_HEALTH_MESSAGE = "endbound_ember.life_halo.revival.health";
    private static final String REVIVAL_STARTED_MESSAGE = "endbound_ember.life_halo.revival.started";
    private static final String REVIVAL_CANCELLED_MESSAGE = "endbound_ember.life_halo.revival.cancelled";
    private static final String REVIVAL_FAILED_MESSAGE = "endbound_ember.life_halo.revival.failed";
    private static final String REVIVAL_SUCCESS_MESSAGE = "endbound_ember.life_halo.revival.success";
    private static final String REVIVAL_INVALID_MESSAGE = "endbound_ember.life_halo.revival.invalid";
    private static final String REVIVAL_BUSY_MESSAGE = "endbound_ember.life_halo.revival.busy";

    private static final String DEW_COOLDOWN = EndboundEmber.MODID + ":life_halo_dew_until";
    private static final String REVIVAL_COOLDOWN = EndboundEmber.MODID + ":life_halo_revival_until";
    private static final int DEW_DURATION = 200;
    private static final int DEW_COOLDOWN_TICKS = 60 * 20;
    private static final int REVIVAL_COOLDOWN_TICKS = 120 * 20;
    private static final int CHANNEL_DURATION = 100;
    private static final float REVIVAL_COST = 80.0F;
    private static final double RANGE = 16.0D;
    private static final float MAX_DEW = 500.0F;
    private static final float MANUAL_BURST_DEW = 250.0F;

    // 只持久化冷却；储量、持续状态与引导不跨死亡、退出和服务器重启保存。
    private static final Map<UUID, State> STATES = new HashMap<>();
    // 记录上一 tick 的剩余冷却（朝露、复活），仅在归零瞬间向聊天栏播报一次。
    private static final Map<UUID, int[]> COOLDOWN_TRACK = new HashMap<>();

    private static final class State {
        private int activeTicks;
        private float dew;
        private Channel channel;
    }

    private record Channel(UUID recordId, ResourceKey<Level> dimension, Vec3 origin, long startedAt) {
    }

    private LifeHaloSkills() {
    }

    /** 固定网络桥：0 朝露复苏/手动爆发，1 打开回响列表，2 选择记录开始复活。 */
    public static void handle(ServerPlayer player, int action, UUID recordId) {
        if (!canUse(player)) {
            cancel(player);
            return;
        }
        switch (action) {
            case 0 -> useDew(player);
            case 1 -> openEchoes(player);
            case 2 -> beginResurrection(player, recordId);
            default -> { }
        }
    }

    private static boolean canUse(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && StardustWitchHaloEvents.wearingLifeHalo(player);
    }

    /** 两项技能均以主世界的绝对 gameTime 记冷却，跨维度不切换时钟。 */
    private static long now(ServerPlayer player) {
        return player.serverLevel().getServer().overworld().getGameTime();
    }

    private static int cooldown(ServerPlayer player, String key) {
        long until = player.getPersistentData().getLong(key);
        long current = now(player);
        if (until <= current) return 0;
        return (int) Math.min(Integer.MAX_VALUE, until - current);
    }

    private static void useDew(ServerPlayer player) {
        State state = STATES.get(player.getUUID());
        if (state != null && state.activeTicks > 0) {
            if (state.dew >= MANUAL_BURST_DEW) {
                burst(player, state);
            } else {
                message(player, DEW_NOT_ENOUGH_MESSAGE, formatAmount(state.dew));
            }
            return;
        }
        int remaining = cooldown(player, DEW_COOLDOWN);
        if (remaining > 0) {
            showCooldown(player, DEW_TRANSLATION_KEY, remaining);
            return;
        }
        state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
        state.dew = 0.0F;
        state.activeTicks = DEW_DURATION;
        // 开启即记冷却；摘戴、死亡、重登都不能把开启次数刷回来。
        player.getPersistentData().putLong(DEW_COOLDOWN, now(player) + DEW_COOLDOWN_TICKS);
        message(player, DEW_STARTED_MESSAGE);
        sync(player);
    }

    /** 固定 Main 生命网络桥入口：列表的数据与发送方式由 PetMemory 负责。 */
    public static void openEchoes(ServerPlayer player) {
        if (!canUse(player)) {
            cancel(player);
            return;
        }
        LifeHaloPetMemory.sendList(player);
    }

    public static void beginResurrection(ServerPlayer player, UUID id) {
        if (!canUse(player)) {
            cancel(player);
            return;
        }
        State state = STATES.get(player.getUUID());
        if (state != null && state.channel != null) {
            message(player, REVIVAL_BUSY_MESSAGE);
            return;
        }
        int remaining = cooldown(player, REVIVAL_COOLDOWN);
        if (remaining > 0) {
            showCooldown(player, REVIVAL_TRANSLATION_KEY, remaining);
            return;
        }
        if (!(player.getHealth() > REVIVAL_COST)) {
            message(player, REVIVAL_HEALTH_MESSAGE, formatAmount(REVIVAL_COST));
            return;
        }
        if (id == null || !LifeHaloPetMemory.hasEcho(player, id)) {
            message(player, REVIVAL_INVALID_MESSAGE);
            return;
        }
        state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
        state.channel = new Channel(id, player.level().dimension(), player.position(), now(player));
        message(player, REVIVAL_STARTED_MESSAGE);
        sync(player);
    }

    /** 每轮上限限制的是实际未转化成生命值的部分；治疗仍涵盖敌人和满血实体。 */
    private static void healPulse(ServerPlayer player, State state) {
        float overflow = 0.0F;
        for (LivingEntity living : player.serverLevel().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(RANGE), entity -> entity.isAlive()
                        && entity.distanceToSqr(player) <= RANGE * RANGE)) {
            float amount = Math.min(25.0F, living.getMaxHealth() * 0.05F);
            if (!(amount > 0.0F) || !Float.isFinite(amount)) continue;
            float availableHealth = Math.max(0.0F, living.getMaxHealth() - living.getHealth());
            float effectiveAmount = Math.min(amount, availableHealth);
            living.heal(amount);
            // 只按生命上限的实际容量计算溢出；治疗事件取消不会变成免费朝露。
            overflow = Math.min(50.0F, overflow + Math.max(0.0F, amount - effectiveAmount));
        }
        state.dew = Math.min(MAX_DEW, state.dew + overflow);
        sync(player);
    }

    private static void burst(ServerPlayer player, State state) {
        float damage = state.dew;
        // 先消费，避免 hurt 引发的嵌套事件重复释放；无敌帧、护甲、抗性均走原版。
        state.dew = 0.0F;
        if (damage > 0.0F) {
            for (LivingEntity target : player.serverLevel().getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(RANGE), entity -> entity.isAlive()
                            && entity.distanceToSqr(player) <= RANGE * RANGE)) {
                if (!canUse(player) || STATES.get(player.getUUID()) != state) break;
                if (isBurstEnemy(player, target)) {
                    target.hurt(player.damageSources().playerAttack(player), damage);
                }
            }
            message(player, DEW_BURST_MESSAGE, formatAmount(damage));
        }
        sync(player);
    }

    private static boolean isBurstEnemy(ServerPlayer player, LivingEntity target) {
        // 少女继承 Monster，因此一定先判断 owner 和队伍，再判断敌对类型。
        if (target == player || target instanceof Player || isFriendly(player, target)) return false;
        if (target instanceof Monster) return true;
        if (!(target instanceof Mob mob)) return false;
        LivingEntity victim = mob.getTarget();
        if (victim != null && isFriendly(player, victim)) return true;
        // 部分生物仅用 Brain 的攻击记忆，不通过 Mob#getTarget。
        var brain = mob.getBrain();
        return brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                && brain.getMemory(MemoryModuleType.ATTACK_TARGET)
                        .filter(entity -> isFriendly(player, entity)).isPresent();
    }

    private static boolean isFriendly(ServerPlayer player, LivingEntity entity) {
        if (entity == player || player.isAlliedTo(entity) || entity.isAlliedTo(player)) return true;
        UUID ownerId = entity instanceof ZombieGirl girl ? girl.getOwnerUUID()
                : entity instanceof OwnableEntity ownable ? ownable.getOwnerUUID() : null;
        if (ownerId == null) return false;
        if (ownerId.equals(player.getUUID())) return true;
        // owner 跨维度时仍查全服玩家，不能只查当前 Level。
        Entity owner = player.serverLevel().getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null) owner = player.serverLevel().getEntity(ownerId);
        if (owner != null && (player.isAlliedTo(owner) || owner.isAlliedTo(player))) return true;
        // 离线 owner 的队伍按计分板存储的玩家名匹配，避免队友下线后宠物被误伤。
        if (player.getTeam() != null) {
            for (String member : player.getTeam().getPlayers()) {
                var profile = player.serverLevel().getServer().getProfileCache();
                if (profile != null && profile.get(member).filter(value -> ownerId.equals(value.getId())).isPresent()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void tickChannel(ServerPlayer player, State state) {
        Channel channel = state.channel;
        if (channel == null) return;
        if (!canUse(player) || !player.level().dimension().equals(channel.dimension())
                || player.position().distanceToSqr(channel.origin()) > 9.0D) {
            state.channel = null;
            message(player, REVIVAL_CANCELLED_MESSAGE);
            sync(player);
            return;
        }
        if (now(player) - channel.startedAt() < CHANNEL_DURATION) return;
        // 调用生成桥前移除引导，防止实体生成事件重入同一记录。
        state.channel = null;
        if (cooldown(player, REVIVAL_COOLDOWN) == 0 && player.getHealth() > REVIVAL_COST
                && LifeHaloPetMemory.hasEcho(player, channel.recordId())
                && LifeHaloPetMemory.resurrect(player, channel.recordId())) {
            // 仅安全生成成功才扣费。扣费不走伤害事件，不会被护甲减免或触发致死。
            player.setHealth(Math.max(1.0F, player.getHealth() - REVIVAL_COST));
            player.getPersistentData().putLong(REVIVAL_COOLDOWN, now(player) + REVIVAL_COOLDOWN_TICKS);
            message(player, REVIVAL_SUCCESS_MESSAGE);
        } else {
            message(player, REVIVAL_FAILED_MESSAGE);
        }
        sync(player);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        boolean syncTick = event.getServer().getTickCount() % 10 == 0;
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            State state = STATES.get(player.getUUID());
            announceReady(player);
            if (!canUse(player)) {
                if (state != null) cancel(player);
                else if (syncTick && StardustWitchHaloEvents.wearingLifeHalo(player)) sync(player);
                continue;
            }
            if (state != null) {
                if (state.activeTicks > 0) {
                    --state.activeTicks;
                    if (state.activeTicks % 20 == 0) healPulse(player, state);
                    // 正常结束先进行第十轮治疗，再自动释放不足手动阈值的全部剩余储量。
                    if (STATES.get(player.getUUID()) != state || !canUse(player)) {
                        cancel(player);
                        continue;
                    }
                    if (state.activeTicks == 0) burst(player, state);
                }
                tickChannel(player, state);
                if (state.activeTicks == 0 && state.channel == null && state.dew == 0.0F) {
                    STATES.remove(player.getUUID(), state);
                }
            }
            if (syncTick) sync(player);
        }
    }

    private static void sync(ServerPlayer player) {
        State state = STATES.get(player.getUUID());
        int channelTicks = state == null || state.channel == null ? 0
                : (int) Math.max(0L, CHANNEL_DURATION - (now(player) - state.channel.startedAt()));
        LifeHaloStatePayload.send(player, state == null ? 0 : (int) state.dew,
                state == null ? 0 : state.activeTicks, cooldown(player, DEW_COOLDOWN),
                cooldown(player, REVIVAL_COOLDOWN), channelTicks);
    }

    private static void message(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }

    private static String formatAmount(float amount) {
        return String.format(Locale.ROOT, "%.1f", amount);
    }

    /**
     * 冷却结束检测：仅当上一 tick 仍在冷却、当前已归零时播报一次。
     * 未佩戴光环期间仍照常记录数值，避免重新佩戴时误报或漏报。
     */
    private static void announceReady(ServerPlayer player) {
        int dewLeft = cooldown(player, DEW_COOLDOWN);
        int revivalLeft = cooldown(player, REVIVAL_COOLDOWN);
        int[] previous = COOLDOWN_TRACK.get(player.getUUID());
        if (previous != null) {
            if (previous[0] > 0 && dewLeft == 0) message(player, DEW_READY_MESSAGE);
            if (previous[1] > 0 && revivalLeft == 0) message(player, REVIVAL_READY_MESSAGE);
        }
        COOLDOWN_TRACK.put(player.getUUID(), new int[] { dewLeft, revivalLeft });
    }

    private static void showCooldown(ServerPlayer player, String skillKey, int ticks) {
        message(player, COOLDOWN_MESSAGE, Component.translatable(skillKey), (ticks + 19L) / 20L);
    }

    private static void cancel(ServerPlayer player) {
        // 非正常结束直接丢弃朝露，绝不在卸环/死亡时产生自动爆发。
        State previous = STATES.remove(player.getUUID());
        if (previous != null && previous.channel != null) message(player, REVIVAL_CANCELLED_MESSAGE);
        // 无光环且从未持有状态的玩家不发送空包；原状态清理时只同步一次。
        if (previous != null || StardustWitchHaloEvents.wearingLifeHalo(player)) sync(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancel(player);
    }

    @SubscribeEvent
    public static void onEquipmentChanged(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !canUse(player)
                && STATES.containsKey(player.getUUID())) cancel(player);
    }

    @SubscribeEvent
    public static void onDimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        State state = STATES.get(player.getUUID());
        if (state != null && state.channel != null) {
            state.channel = null;
            message(player, REVIVAL_CANCELLED_MESSAGE);
        }
        if (state != null || StardustWitchHaloEvents.wearingLifeHalo(player)) sync(player);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (String key : new String[] { DEW_COOLDOWN, REVIVAL_COOLDOWN }) {
            player.getPersistentData().putLong(key, event.getOriginal().getPersistentData().getLong(key));
        }
        STATES.remove(player.getUUID());
        // Clone 时连接未必已绑定新实体，首次同步交给 Respawn 事件。
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancel(player);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancel(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            STATES.remove(player.getUUID());
            COOLDOWN_TRACK.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
        COOLDOWN_TRACK.clear();
    }
}
