package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.ChronoAnchorSavedData;
import com.emberstar.endbounember.world.ModAdvancements;
import com.emberstar.endbounember.world.SorceressDialogue;
import com.emberstar.endbounember.world.TimeTurbulenceLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** 星尘女巫的服务端生成、生命周期、粒子和奖励逻辑。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class EmberStarSorceressEvents {
    private static final int CHECK_INTERVAL = 20;
    private static final TicketType<ChunkPos> TOWER_RESIDENT_TICKET = TicketType.create(
            "endbound_ember_tower_resident", Comparator.comparingLong(ChunkPos::toLong), 3 * CHECK_INTERVAL);
    private static final double MIN_DISTANCE = 3.0D;
    private static final double MAX_DISTANCE = 10.0D;
    /** 同一玩家的刷新冷却：5 分钟，避免跑图时星尘魔女连续出现。 */
    private static final long SPAWN_COOLDOWN_TICKS = 5L * 60L * 20L;
    /** 冷却数据的存档名，写入主世界 SavedData，服务器重启后依然生效。 */
    private static final String DATA_NAME = "endbound_ember_sorceress_cooldowns";
    /** 触发“短暂指引”事件的概率。 */
    private static final float GUIDANCE_CHANCE = 0.25F;
    /** 触发“神秘试炼”事件的概率。 */
    private static final float TRIAL_CHANCE = 0.35F;

    /** 进行中的神秘试炼：玩家 UUID → 试炼状态。 */
    private static final Map<UUID, Trial> ACTIVE_TRIALS = new ConcurrentHashMap<>();

    /** 试炼种类，每次开启时随机抽取，避免内容单一。 */
    private enum TrialType {
        /** 击败若干敌对生物。 */
        KILL,
        /** 在规定时间内不受到任何伤害。 */
        SURVIVE,
        /** 累计移动足够的距离。 */
        TRAVEL,
        /** 挖掘若干个方块。 */
        MINE
    }

    /** 一次试炼的运行时状态。 */
    private static final class Trial {
        private final TrialType type;
        private final int seconds;
        private final int target;
        private final long startTick;
        private final long endTick;
        private int progress;
        private Vec3 lastPos;

        private Trial(TrialType type, int seconds, int target, long startTick, long endTick, Vec3 lastPos) {
            this.type = type;
            this.seconds = seconds;
            this.target = target;
            this.startTick = startTick;
            this.endTick = endTick;
            this.lastPos = lastPos;
        }
    }

    /** 赠礼权重池的一项：抽取权重与掉落物生成逻辑。 */
    private record GiftEntry(int weight, Function<ServerLevel, ItemStack> item) {
    }

    /**
     * 星尘魔女消失时掉落的赠礼权重池（总权重 120）。
     * 附魔书权重最高，并在原版与模组附魔中随机抽取；下界合金锭、不死图腾、虚无星尘为稀有档。
     */
    private static final List<GiftEntry> GIFT_POOL = List.of(
            new GiftEntry(24, EmberStarSorceressEvents::randomEnchantedBook),
            new GiftEntry(12, level -> new ItemStack(Items.DIAMOND, 2 + level.random.nextInt(3))),
            new GiftEntry(12, level -> randomStardust(level, 1 + level.random.nextInt(2))),
            new GiftEntry(12, level -> new ItemStack(Items.IRON_INGOT, 8 + level.random.nextInt(9))),
            new GiftEntry(10, level -> new ItemStack(Items.GOLD_INGOT, 4 + level.random.nextInt(5))),
            new GiftEntry(10, level -> new ItemStack(Items.EMERALD, 4 + level.random.nextInt(5))),
            new GiftEntry(10, level -> new ItemStack(Items.LAPIS_LAZULI, 4 + level.random.nextInt(7))),
            new GiftEntry(6, level -> new ItemStack(EndboundEmber.UNOWNED_STARDUST.get())),
            new GiftEntry(6, level -> new ItemStack(Items.NETHERITE_SCRAP, 1 + level.random.nextInt(2))),
            new GiftEntry(6, level -> new ItemStack(EndboundEmber.STARLIGHT_STAR.get())),
            new GiftEntry(4, level -> new ItemStack(Items.ANCIENT_DEBRIS, 1 + level.random.nextInt(2))),
            new GiftEntry(3, level -> new ItemStack(Items.NETHERITE_INGOT)),
            new GiftEntry(3, level -> new ItemStack(Items.TOTEM_OF_UNDYING)),
            new GiftEntry(2, level -> new ItemStack(EndboundEmber.VOID_EMBERSTAR.get())));

    private EmberStarSorceressEvents() {
    }

    /** 玩家 UUID → 最近一次刷新游戏刻，持久化保存以保证冷却跨重启有效。 */
    private static final class CooldownData extends SavedData {
        private final Map<UUID, Long> lastSpawnTicks = new HashMap<>();

        private static CooldownData load(CompoundTag tag, HolderLookup.Provider provider) {
            CooldownData data = new CooldownData();
            ListTag list = tag.getList("Players", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                data.lastSpawnTicks.put(entry.getUUID("Id"), entry.getLong("Tick"));
            }
            return data;
        }

        /** 该玩家是否仍处于刷新冷却中。 */
        private boolean isOnCooldown(UUID player, long gameTime) {
            Long lastSpawn = lastSpawnTicks.get(player);
            return lastSpawn != null && gameTime - lastSpawn < SPAWN_COOLDOWN_TICKS;
        }

        /** 记录一次成功刷新，冷却从该时刻重新计时。 */
        private void markSpawned(UUID player, long gameTime) {
            lastSpawnTicks.put(player, gameTime);
            setDirty();
        }

        /** 清理已过期的记录，避免存档无限增长。 */
        private void prune(long gameTime) {
            if (lastSpawnTicks.values().removeIf(tick -> gameTime - tick >= SPAWN_COOLDOWN_TICKS)) {
                setDirty();
            }
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            for (Map.Entry<UUID, Long> entry : lastSpawnTicks.entrySet()) {
                CompoundTag item = new CompoundTag();
                item.putUUID("Id", entry.getKey());
                item.putLong("Tick", entry.getValue());
                list.add(item);
            }
            tag.put("Players", list);
            return tag;
        }
    }

    private static CooldownData cooldowns(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(CooldownData::new, CooldownData::load, null), DATA_NAME);
    }

    @SubscribeEvent
    public static void onAttributeCreation(EntityAttributeCreationEvent event) {
        // Mob 构造时会创建寻路组件并读取 FOLLOW_RANGE，属性表必须包含它，否则创建实体直接崩溃。
        event.put(ModEntities.EMBERSTAR_SORCERESS.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.ATTACK_DAMAGE, 0.0D)
                .build());
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof EmberStarSorceress sorceress) {
            UUID owner = sorceress.towerOwner();
            ServerPlayer ownerPlayer = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
            if (ownerPlayer != null && !SorceressDialogue.canRemain(ownerPlayer)) {
                // 磁盘恢复的旧个体也不能在告别期或祝福完成前重新入场。
                event.setCanceled(true);
                return;
            }
            if (owner != null && !event.loadedFromDisk()) {
                // 旧入口也必须等磁盘实体入场，避免它抢在每秒检查之前生成第二只。
                ChronoAnchorSavedData anchor = ChronoAnchorSavedData.get(level);
                BlockPos feet = anchor.residentPos();
                if (!TimeTurbulenceLevels.ownerOf(level).filter(owner::equals).isPresent()
                        || feet == null || !feet.equals(sorceress.blockPosition())
                        || !isResidentChunkReady(level, new ChunkPos(feet))
                        || (anchor.residentId() != null && !anchor.residentId().equals(sorceress.getUUID()))
                        || !findTowerResidents(level, feet, owner).isEmpty()) {
                    event.setCanceled(true);
                    return;
                }
            }
            sorceress.setInvulnerable(true);
            sorceress.setNoAi(true);
            sorceress.setNoGravity(true);
            sorceress.noPhysics = true;
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % CHECK_INTERVAL != 0) {
            return;
        }

        long gameTime = event.getServer().overworld().getGameTime();
        CooldownData cooldowns = cooldowns(event.getServer());
        cooldowns.prune(gameTime);
        tickTrials(event.getServer(), gameTime);

        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (!isAllowedDimension(level)) {
                continue;
            }
            maintainTowerResident(level);
            tickSorceresses(level);
            for (ServerPlayer player : level.players()) {
                if (!player.isSpectator() && level.random.nextFloat() < 0.10F) {
                    trySpawn(level, player, cooldowns, gameTime);
                }
            }
        }
    }

    private static void maintainTowerResident(ServerLevel level) {
        UUID owner = TimeTurbulenceLevels.ownerOf(level).orElse(null);
        if (owner == null) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || player.serverLevel() != level || !SorceressDialogue.canRemain(player)) {
            return;
        }
        var dawnStar = level.getServer().getAdvancements().get(EndboundEmber.id("dawn_star"));
        if (dawnStar == null || !player.getAdvancements().getOrStartProgress(dawnStar).isDone()) {
            return;
        }

        ChronoAnchorSavedData anchor = ChronoAnchorSavedData.get(level);
        BlockPos feet = anchor.residentPos();
        if (feet == null) {
            if (anchor.isPlaced()) {
                TimeTurbulenceLevels.ensureChronoAnchor(level);
                feet = anchor.residentPos();
            }
            if (feet == null) {
                return;
            }
        }

        ChunkPos chunk = new ChunkPos(feet);
        // 半径 0 请求 FULL，主人离开后停止续票，由区块系统自动过期。
        level.getChunkSource().addRegionTicket(TOWER_RESIDENT_TICKET, chunk, 0, chunk);
        if (!isResidentChunkReady(level, chunk)) {
            return;
        }

        UUID residentId = anchor.residentId();
        List<EmberStarSorceress> existing = findTowerResidents(level, feet, owner);
        if (residentId == null && !existing.isEmpty()) {
            residentId = existing.getFirst().getUUID();
            anchor.recordResident(residentId);
        }
        for (EmberStarSorceress entity : existing) {
            if (!entity.getUUID().equals(residentId)) {
                entity.discard();
            }
        }
        if (residentId != null && level.getEntity(residentId) != null) {
            return;
        }
        if (!TimeTurbulenceLevels.isSafeResidentSpot(level, feet)) {
            return;
        }
        EmberStarSorceress resident = ModEntities.EMBERSTAR_SORCERESS.get().create(level);
        if (resident == null) {
            return;
        }
        if (residentId != null) {
            resident.setUUID(residentId);
        }
        resident.markTowerResident(owner);
        resident.moveTo(feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D, 90.0F, 0.0F);
        if (level.noCollision(resident, resident.getBoundingBox()) && level.addFreshEntity(resident)) {
            anchor.recordResident(resident.getUUID());
        }
    }

    private static boolean isResidentChunkReady(ServerLevel level, ChunkPos chunk) {
        var loaded = level.getChunkSource().getChunkNow(chunk.x, chunk.z);
        return loaded != null && loaded.getFullStatus().isOrAfter(FullChunkStatus.FULL)
                && level.areEntitiesLoaded(chunk.toLong());
    }

    private static List<EmberStarSorceress> findTowerResidents(ServerLevel level, BlockPos feet, UUID owner) {
        return level.getEntitiesOfClass(EmberStarSorceress.class, new AABB(feet),
                entity -> owner.equals(entity.towerOwner()) && feet.equals(entity.blockPosition()));
    }

    private static void tickSorceresses(ServerLevel level) {
        // 必须覆盖整个世界范围：早期使用以原点为中心、半径 320 的包围盒，
        // 玩家在远离原点处生成的星尘魔女永远不会被检索到，导致既不会消失也不会掉落奖励。
        AABB worldBounds = new AABB(-30000000.0D, level.getMinBuildHeight(), -30000000.0D,
                30000000.0D, level.getMaxBuildHeight(), 30000000.0D);
        for (EmberStarSorceress sorceress : level.getEntitiesOfClass(EmberStarSorceress.class, worldBounds)) {
            UUID owner = sorceress.towerOwner();
            if (owner != null) {
                ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
                if (player != null && !SorceressDialogue.canRemain(player)) {
                    sorceress.discard();
                }
                // 包括旧档未恢复锚点 UUID 的个体；移除不得触发自然消失奖励。
                continue;
            }
            if (sorceress.tickCount < EmberStarSorceress.LIFETIME_TICKS) {
                continue;
            }
            Vec3 pos = sorceress.position().add(0.0D, 0.9D, 0.0D);
            level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 32, 0.55D, 0.9D, 0.55D, 0.08D);
            level.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y, pos.z, 48, 0.7D, 1.0D, 0.7D, 0.3D);
            dropReward(level, sorceress);
            sorceress.discard();
        }
    }

    /** 注视判定范围（格） */
    private static final double GAZE_RANGE = 32.0D;
    /** 视线与目标方向的夹角阈值：约 20° */
    private static final double GAZE_MIN_DOT = 0.94D;
    /** 连续注视所需 tick 数（0.5 秒） */
    private static final int GAZE_REQUIRED_TICKS = 10;
    /** 玩家 UUID → 当前连续注视的 tick 数 */
    private static final Map<UUID, Integer> GAZE_TICKS = new ConcurrentHashMap<>();

    /**
     * 「不被世界承认的少女」：持续注视一只自然刷新的星尘魔女约半秒即可弹出。
     * 指令召唤的个体没有自然刷新标记，因此不会触发。
     */
    @SubscribeEvent
    public static void onGazeTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                checkGaze(player);
            }
        }
    }

    private static void checkGaze(ServerPlayer player) {
        UUID id = player.getUUID();
        if (ModAdvancements.hasDone(player, ModAdvancements.UNRECOGNIZED_GIRL)) {
            GAZE_TICKS.remove(id);
            return;
        }
        Vec3 look = player.getViewVector(1.0F);
        Vec3 eye = player.getEyePosition();
        boolean gazing = false;
        for (EmberStarSorceress sorceress : player.level().getEntitiesOfClass(EmberStarSorceress.class,
                player.getBoundingBox().inflate(GAZE_RANGE), EmberStarSorceress::isNaturalSpawn)) {
            if (!player.hasLineOfSight(sorceress)) {
                continue;
            }
            Vec3 direction = sorceress.getEyePosition().subtract(eye);
            if (direction.lengthSqr() < 1.0E-4D) {
                continue;
            }
            if (look.dot(direction.normalize()) >= GAZE_MIN_DOT) {
                gazing = true;
                break;
            }
        }
        if (!gazing) {
            GAZE_TICKS.remove(id);
            return;
        }
        int ticks = GAZE_TICKS.merge(id, 1, Integer::sum);
        if (ticks >= GAZE_REQUIRED_TICKS) {
            GAZE_TICKS.remove(id);
            ModAdvancements.award(player, ModAdvancements.UNRECOGNIZED_GIRL);
        }
    }

    private static void trySpawn(ServerLevel level, ServerPlayer player, CooldownData cooldowns, long gameTime) {
        if (cooldowns.isOnCooldown(player.getUUID(), gameTime)) {
            return;
        }
        if (!level.getEntitiesOfClass(EmberStarSorceress.class, player.getBoundingBox().inflate(16.0D),
                sorceress -> sorceress.towerOwner() == null).isEmpty()) {
            return;
        }

        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0D;
            double distance = MIN_DISTANCE + level.random.nextDouble() * (MAX_DISTANCE - MIN_DISTANCE);
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);
            BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (!isSafePosition(level, surface)) {
                continue;
            }

            EmberStarSorceress entity = ModEntities.EMBERSTAR_SORCERESS.get().create(level);
            if (entity == null) {
                return;
            }
            entity.moveTo(surface.getX() + 0.5D, surface.getY(), surface.getZ() + 0.5D, level.random.nextFloat() * 360.0F, 0.0F);
            if (!level.noCollision(entity, entity.getBoundingBox())) {
                continue;
            }
            level.addFreshEntity(entity);
            entity.markNaturalSpawn();
            cooldowns.markSpawned(player.getUUID(), gameTime);
            rollSorceressEvent(level, player, entity);
            return;
        }
    }

    /** 魔女生成后随机触发一次事件：神秘试炼、短暂指引，也可能什么都不发生。 */
    private static void rollSorceressEvent(ServerLevel level, ServerPlayer player, EmberStarSorceress sorceress) {
        if (level.random.nextFloat() < TRIAL_CHANCE) {
            startMysteriousTrial(level, player, sorceress);
            return;
        }
        if (level.random.nextFloat() < GUIDANCE_CHANCE) {
            grantBriefGuidance(level, player, sorceress);
        }
    }

    /** 短暂指引：给予短时夜视与速度，附上一句星尘提示，并用粒子把魔女的星光引向玩家。 */
    private static void grantBriefGuidance(ServerLevel level, ServerPlayer player, EmberStarSorceress sorceress) {
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 60 * 20, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60 * 20, 0, false, false));
        Component tip = Component.translatable("endbound_ember.sorceress.guidance." + level.random.nextInt(3));
        player.sendSystemMessage(Component.translatable("endbound_ember.sorceress.guidance", tip));

        Vec3 from = sorceress.position().add(0.0D, 1.2D, 0.0D);
        Vec3 to = player.position().add(0.0D, 1.0D, 0.0D);
        for (int i = 1; i <= 8; i++) {
            Vec3 point = from.lerp(to, i / 8.0D);
            level.sendParticles(ParticleTypes.END_ROD, point.x, point.y, point.z, 2, 0.05D, 0.05D, 0.05D, 0.01D);
        }
    }

    /** 开启一场神秘试炼：先弹出挑战内容，完成后在玩家眼前凝成奖励箱。 */
    private static void startMysteriousTrial(ServerLevel level, ServerPlayer player, EmberStarSorceress sorceress) {
        if (ACTIVE_TRIALS.containsKey(player.getUUID())) {
            return;
        }
        TrialType type = TrialType.values()[level.random.nextInt(TrialType.values().length)];
        int seconds = 60 + level.random.nextInt(3) * 15;
        int target = switch (type) {
            case KILL -> 3 + level.random.nextInt(3);
            case SURVIVE -> seconds;
            case TRAVEL -> 200 + level.random.nextInt(9) * 20;
            case MINE -> 12 + level.random.nextInt(9);
        };
        long now = level.getGameTime();
        Trial trial = new Trial(type, seconds, target, now, now + seconds * 20L, player.position());
        ACTIVE_TRIALS.put(player.getUUID(), trial);
        announceTrial(player, trial);

        if (type == TrialType.KILL) {
            // 击杀试炼的敌人由女巫在原地召来，数量与试炼目标严格一致。
            Vec3 spawnPos = sorceress.position();
            for (int i = 0; i < target; i++) {
                Husk husk = net.minecraft.world.entity.EntityType.HUSK.create(level);
                if (husk == null) {
                    continue;
                }
                husk.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, level.random.nextFloat() * 360.0F, 0.0F);
                husk.finalizeSpawn(level, level.getCurrentDifficultyAt(sorceress.blockPosition()), MobSpawnType.EVENT, null);
                husk.setTarget(player);
                level.addFreshEntity(husk);
            }
        }

        Vec3 pos = player.position();
        level.sendParticles(ParticleTypes.WITCH, pos.x, pos.y + 1.0D, pos.z, 24, 0.6D, 1.0D, 0.6D, 0.1D);
    }

    /** 用标题 + 聊天栏把挑战内容完整告诉玩家。 */
    private static void announceTrial(ServerPlayer player, Trial trial) {
        Component challenge = switch (trial.type) {
            case SURVIVE -> Component.translatable("endbound_ember.sorceress.trial.survive", trial.seconds);
            default -> Component.translatable(trialKey(trial.type), trial.seconds, trial.target);
        };
        player.sendSystemMessage(Component.translatable("endbound_ember.sorceress.trial.start", challenge));
        if (player.connection != null) {
            player.connection.send(new ClientboundSetTitleTextPacket(
                    Component.translatable("endbound_ember.sorceress.trial.title")));
            player.connection.send(new ClientboundSetSubtitleTextPacket(challenge));
        }
    }

    private static String trialKey(TrialType type) {
        return switch (type) {
            case KILL -> "endbound_ember.sorceress.trial.kill";
            case SURVIVE -> "endbound_ember.sorceress.trial.survive";
            case TRAVEL -> "endbound_ember.sorceress.trial.travel";
            case MINE -> "endbound_ember.sorceress.trial.mine";
        };
    }

    private static void tickTrials(MinecraftServer server, long gameTime) {
        for (Map.Entry<UUID, Trial> entry : ACTIVE_TRIALS.entrySet()) {
            Trial trial = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                ACTIVE_TRIALS.remove(entry.getKey());
                continue;
            }
            if (!player.isAlive()) {
                failTrial(player, "endbound_ember.sorceress.trial.fail_death");
                continue;
            }

            // 生存试炼：期间未受伤即可，计时结束就是成功，不能按其他试炼的超时规则判负。
            if (trial.type == TrialType.SURVIVE) {
                if (gameTime >= trial.endTick) {
                    completeTrial((ServerLevel) player.level(), player);
                } else {
                    trial.progress = (int) Math.min(trial.target, (gameTime - trial.startTick) / 20L);
                    showProgress(player, trial);
                }
                continue;
            }

            if (gameTime >= trial.endTick) {
                failTrial(player, "endbound_ember.sorceress.trial.fail_time");
                continue;
            }
            if (trial.type == TrialType.TRAVEL) {
                Vec3 now = player.position();
                double dx = now.x - trial.lastPos.x;
                double dz = now.z - trial.lastPos.z;
                trial.progress += (int) Math.round(Math.sqrt(dx * dx + dz * dz));
                trial.lastPos = now;
            }
            // 击杀、挖掘的进度在对应事件里累加，这里统一判定是否达成
            if (trial.progress >= trial.target) {
                completeTrial((ServerLevel) player.level(), player);
            } else if (trial.type == TrialType.TRAVEL) {
                showProgress(player, trial);
            }
        }
    }

    /** 通过动作栏反馈当前进度，避免刷屏聊天栏。 */
    private static void showProgress(ServerPlayer player, Trial trial) {
        player.displayClientMessage(Component.translatable("endbound_ember.sorceress.trial.progress",
                Math.min(trial.progress, trial.target), trial.target), true);
    }

    private static void failTrial(ServerPlayer player, String reasonKey) {
        if (ACTIVE_TRIALS.remove(player.getUUID()) != null) {
            player.sendSystemMessage(Component.translatable(reasonKey));
        }
    }

    /** 完成试炼：在玩家正前方两格处生成一只装满奖励的箱子。 */
    private static void completeTrial(ServerLevel level, ServerPlayer player) {
        ACTIVE_TRIALS.remove(player.getUUID());
        BlockPos pos = findChestPos(level, player);
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            List<ItemStack> loot = buildTrialLoot(level);
            List<Integer> slots = new ArrayList<>();
            for (int slot = 0; slot < 27; slot++) {
                slots.add(slot);
            }
            Collections.shuffle(slots, new Random(level.random.nextLong()));
            for (int i = 0; i < loot.size() && i < slots.size(); i++) {
                chest.setItem(slots.get(i), loot.get(i));
            }
        }
        player.sendSystemMessage(Component.translatable("endbound_ember.sorceress.trial.success"));
        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D,
                40, 0.5D, 0.6D, 0.5D, 0.06D);
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.0F);
    }

    /** 在玩家视线方向两格处寻找一个能放下箱子的位置。 */
    private static BlockPos findChestPos(ServerLevel level, ServerPlayer player) {
        Vec3 look = player.getViewVector(1.0F);
        BlockPos base = BlockPos.containing(player.getX() + look.x * 2.0D, player.getY(), player.getZ() + look.z * 2.0D);
        for (int dy = 1; dy >= -3; dy--) {
            BlockPos candidate = base.offset(0, dy, 0);
            BlockState state = level.getBlockState(candidate);
            if ((state.isAir() || state.canBeReplaced()) && isSafePosition(level, candidate)) {
                return candidate;
            }
        }
        // 兜底仍然放在玩家正前方，避免箱子直接生成在玩家脚下把人顶起来
        return base;
    }

    /** 试炼奖励：一份核心奖励、2~3 种不同材料和一本附魔书。 */
    private static List<ItemStack> buildTrialLoot(ServerLevel level) {
        List<ItemStack> loot = new ArrayList<>();
        loot.add(coreReward(level));
        List<ItemStack> materials = new ArrayList<>(List.of(
                new ItemStack(Items.GOLD_INGOT, 3 + level.random.nextInt(4)),
                new ItemStack(Items.EXPERIENCE_BOTTLE, 4 + level.random.nextInt(5)),
                new ItemStack(Items.LAPIS_LAZULI, 4 + level.random.nextInt(5)),
                new ItemStack(Items.ENDER_PEARL, 1 + level.random.nextInt(2)),
                new ItemStack(Items.AMETHYST_SHARD, 4 + level.random.nextInt(5)),
                new ItemStack(Items.BLAZE_POWDER, 2 + level.random.nextInt(3)),
                new ItemStack(Items.ECHO_SHARD)));
        int bonus = 2 + level.random.nextInt(2);
        for (int i = 0; i < bonus; i++) {
            loot.add(materials.remove(level.random.nextInt(materials.size())));
        }
        loot.add(randomEnchantedBook(level));
        return loot;
    }

    private static ItemStack coreReward(ServerLevel level) {
        int roll = level.random.nextInt(100);
        if (roll < 35) return new ItemStack(Items.DIAMOND, 2 + level.random.nextInt(3));
        if (roll < 65) return randomStardust(level, 1 + level.random.nextInt(2));
        if (roll < 80) return new ItemStack(EndboundEmber.STARLIGHT_STAR.get());
        if (roll < 90) return new ItemStack(EndboundEmber.UNOWNED_STARDUST.get());
        if (roll < 95) return new ItemStack(Items.NETHERITE_INGOT);
        return new ItemStack(EndboundEmber.VOID_EMBERSTAR.get());
    }

    private static ItemStack randomStardust(ServerLevel level, int count) {
        return new ItemStack(switch (level.random.nextInt(4)) {
            case 0 -> EndboundEmber.EMBERSTAR.get();
            case 1 -> EndboundEmber.EMBERSTAR_1.get();
            case 2 -> EndboundEmber.EMBERSTAR_2.get();
            default -> EndboundEmber.EMBERSTAR_3.get();
        }, count);
    }

    /** 击杀试炼：击败敌对生物时累计进度；玩家驯服的生物（含少女与女仆）击杀也归属主人。 */
    @SubscribeEvent
    public static void onTrialKill(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Monster)) {
            return;
        }
        ServerPlayer player = resolveTrialKillOwner(event.getSource().getEntity());
        if (player == null) {
            return;
        }
        Trial trial = ACTIVE_TRIALS.get(player.getUUID());
        if (trial != null && trial.type == TrialType.KILL) {
            trial.progress++;
            showProgress(player, trial);
        }
    }

    /**
     * 解析试炼击杀归属：玩家本人、其驯服生物（含本模组少女与车万女仆），
     * 以及它们发射的弹射物，伤害来源都定位为主人玩家。
     */
    private static ServerPlayer resolveTrialKillOwner(Entity attacker) {
        if (attacker == null) {
            return null;
        }
        if (attacker instanceof ServerPlayer player) {
            return player;
        }
        // 弓箭等弹射物的直接来源不是射手，先追溯到真正的攻击者再判定归属。
        if (attacker instanceof Projectile projectile && projectile.getOwner() != null) {
            attacker = projectile.getOwner();
            if (attacker instanceof ServerPlayer player) {
                return player;
            }
        }
        UUID ownerId = tamedOwnerUuid(attacker);
        if (ownerId == null) {
            return null;
        }
        return attacker.level().getPlayerByUUID(ownerId) instanceof ServerPlayer owner ? owner : null;
    }

    /** 取驯服生物的主人 UUID：少女用自身 owner 记录，原版宠物与女仆走 OwnableEntity。 */
    private static UUID tamedOwnerUuid(Entity entity) {
        if (entity instanceof ZombieGirl girl) {
            return girl.getOwnerUUID();
        }
        if (entity instanceof TamableAnimal animal) {
            return animal.isTame() ? animal.getOwnerUUID() : null;
        }
        if (entity instanceof OwnableEntity ownable) {
            return ownable.getOwnerUUID();
        }
        return null;
    }

    /** 生存试炼：一旦受伤即失败。 */
    @SubscribeEvent
    public static void onTrialIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Trial trial = ACTIVE_TRIALS.get(player.getUUID());
        if (trial != null && trial.type == TrialType.SURVIVE) {
            failTrial(player, "endbound_ember.sorceress.trial.fail_hurt");
        }
    }

    /** 挖掘试炼：累计实际破坏的方块数，供原版事件与连锁挖掘共用。 */
    public static void addMinedBlocks(ServerPlayer player, int count) {
        if (count <= 0) return;
        Trial trial = ACTIVE_TRIALS.get(player.getUUID());
        if (trial != null && trial.type == TrialType.MINE) {
            trial.progress += count;
            showProgress(player, trial);
        }
    }

    @SubscribeEvent
    public static void onTrialMine(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) {
            addMinedBlocks(player, 1);
        }
    }

    /** 玩家死亡时立即判负，避免死亡界面里还在计时。 */
    @SubscribeEvent
    public static void onTrialPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            failTrial(player, "endbound_ember.sorceress.trial.fail_death");
        }
    }

    private static boolean isSafePosition(ServerLevel level, BlockPos feet) {
        BlockState below = level.getBlockState(feet.below());
        BlockState body = level.getBlockState(feet);
        BlockState head = level.getBlockState(feet.above());
        return !below.getCollisionShape(level, feet.below()).isEmpty()
                && body.getFluidState().isEmpty() && head.getFluidState().isEmpty()
                && body.getCollisionShape(level, feet).isEmpty()
                && head.getCollisionShape(level, feet.above()).isEmpty();
    }

    private static void dropReward(ServerLevel level, Entity entity) {
        ItemStack reward = rollGift(level);
        level.addFreshEntity(new ItemEntity(level, entity.getX(), entity.getY() + 0.5D, entity.getZ(), reward));
    }

    /** 按权重从赠礼池中抽取一件掉落物。 */
    private static ItemStack rollGift(ServerLevel level) {
        int totalWeight = GIFT_POOL.stream().mapToInt(GiftEntry::weight).sum();
        int roll = level.random.nextInt(totalWeight);
        for (GiftEntry entry : GIFT_POOL) {
            if (roll < entry.weight()) {
                return entry.item().apply(level);
            }
            roll -= entry.weight();
        }
        // 理论上不可达：权重总和始终大于 0。
        return randomStardust(level, 1);
    }

    /**
     * 随机抽取一本附魔书，候选范围覆盖全部原版非诅咒附魔与全部模组附魔。
     * 拂晓需要玩家专属成长数据，不能走通用附魔书路径，故排除。
     */
    private static ItemStack randomEnchantedBook(ServerLevel level) {
        List<Holder<Enchantment>> candidates = new ArrayList<>();
        level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders().forEach(holder -> {
            if (isGiftBookEnchantment(holder.key().location())) {
                candidates.add(holder);
            }
        });
        if (candidates.isEmpty()) {
            return new ItemStack(Items.ENCHANTED_BOOK);
        }
        Holder<Enchantment> enchantment = candidates.get(level.random.nextInt(candidates.size()));
        int enchantLevel = 1 + level.random.nextInt(Math.max(1, enchantment.value().getMaxLevel()));
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.enchant(enchantment, enchantLevel);
        return book;
    }

    /** 判断某附魔是否可放入赠礼附魔书候选池。 */
    private static boolean isGiftBookEnchantment(ResourceLocation id) {
        if ("minecraft".equals(id.getNamespace())) {
            // 排除绑定诅咒与消失诅咒，避免赠礼开出负面附魔书。
            return !id.getPath().equals("binding_curse") && !id.getPath().equals("vanishing_curse");
        }
        return EndboundEmber.MODID.equals(id.getNamespace()) && !id.getPath().equals("dawn");
    }

    private static boolean isAllowedDimension(ServerLevel level) {
        // 时间乱流维度同样开放：星尘魔女会照常出现并触发指引
        return level.dimension() == Level.OVERWORLD
                || level.dimension() == Level.NETHER
                || level.dimension() == Level.END
                || TimeTurbulenceLevels.isTimeTurbulence(level);
    }
}
