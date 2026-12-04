package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.tlm.LifeHaloMaidCompat;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;
import com.emberstar.endbounember.network.LifeHaloStatePayload;
import com.mojang.logging.LogUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import org.slf4j.Logger;

/** 生命琼露只保存宠物记忆；读取存档、服务器启动和打开列表均不会生成实体。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class LifeHaloPetMemory extends SavedData {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String NAME = "endbound_ember_life_halo_pet_memory";
    private static final int DISPLAY_LIMIT = 100;
    private static final boolean MAID_LOADED = ModList.get().isLoaded("touhou_little_maid");
    private static final Map<LivingEntity, PendingDeath> PENDING = new HashMap<>();

    static {
        // 所有女仆类型签名留在独立兼容类；没有软依赖时不解析女仆事件类。
        if (MAID_LOADED) LifeHaloMaidCompat.register();
    }

    private final Map<UUID, Echo> echoes = new HashMap<>();
    private final Set<UUID> resurrecting = new HashSet<>();
    private long nextOrder;

    public record EchoInfo(UUID id, String name, String dimension, int x, int y, int z) {
    }

    private record Echo(UUID id, UUID owner, String name, String dimension, BlockPos pos,
            long order, CompoundTag entityTag) {
        EchoInfo info() {
            return new EchoInfo(id, name, dimension, pos.getX(), pos.getY(), pos.getZ());
        }
    }

    private static final class PendingDeath {
        private final UUID owner;
        private final CompoundTag beforeDrops;
        private final long tick;
        private CompoundTag afterDrops;
        private Echo committed;

        private PendingDeath(UUID owner, CompoundTag beforeDrops, long tick) {
            this.owner = owner;
            this.beforeDrops = beforeDrops;
            this.tick = tick;
        }
    }

    private static LifeHaloPetMemory get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(LifeHaloPetMemory::new, LifeHaloPetMemory::load, null), NAME);
    }

    private static LifeHaloPetMemory load(CompoundTag tag, HolderLookup.Provider provider) {
        LifeHaloPetMemory data = new LifeHaloPetMemory();
        data.nextOrder = tag.getLong("NextOrder");
        ListTag list = tag.getList("Echoes", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (!entry.hasUUID("Id") || !entry.hasUUID("Owner")
                    || !entry.contains("Entity", Tag.TAG_COMPOUND)) continue;
            UUID id = entry.getUUID("Id");
            long order = entry.getLong("Order");
            data.echoes.put(id, new Echo(id, entry.getUUID("Owner"), entry.getString("Name"),
                    entry.getString("Dimension"), BlockPos.of(entry.getLong("Pos")), order,
                    entry.getCompound("Entity").copy()));
            data.nextOrder = Math.max(data.nextOrder, order);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        echoes.values().stream().sorted(Comparator.comparing(Echo::id)).forEach(echo -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", echo.id());
            entry.putUUID("Owner", echo.owner());
            entry.putString("Name", echo.name());
            entry.putString("Dimension", echo.dimension());
            entry.putLong("Pos", echo.pos().asLong());
            entry.putLong("Order", echo.order());
            entry.put("Entity", echo.entityTag().copy());
            list.add(entry);
        });
        tag.put("Echoes", list);
        tag.putLong("NextOrder", nextOrder);
        return tag;
    }

    @Nullable
    private static UUID ownerOf(LivingEntity entity) {
        if (entity instanceof ZombieGirl girl) return girl.getOwnerUUID();
        if (entity instanceof TamableAnimal animal) return animal.isTame() ? animal.getOwnerUUID() : null;
        if (entity instanceof OwnableEntity ownable) return ownable.getOwnerUUID();
        return null;
    }

    private static CompoundTag snapshot(LivingEntity entity) {
        CompoundTag tag = entity.saveWithoutId(new CompoundTag());
        tag.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
        // 乘客是独立实体，不能连同宠物一起额外复制。
        tag.remove("Passengers");
        return tag;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (event.isCanceled() || !(entity.level() instanceof ServerLevel level)) return;
        UUID owner = ownerOf(entity);
        if (owner == null) return;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || !StardustWitchHaloEvents.wearingLifeHalo(player)) return;
        try {
            // LOWEST 仍不是不可取消的 MONITOR；此时只暂存，正常死亡落物后才有资格提交。
            PENDING.put(entity, new PendingDeath(owner, snapshot(entity), level.getServer().getTickCount()));
        } catch (RuntimeException exception) {
            LOGGER.warn("Cannot snapshot life halo pet {}", entity.getUUID(), exception);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        PendingDeath pending = PENDING.get(entity);
        if (pending == null) return;
        try {
            // 使用正常掉落后的容器状态；马仍引用掉落物，稍后仅清副本，少女未掉落背包保留。
            pending.afterDrops = snapshot(entity);
        } catch (RuntimeException exception) {
            LOGGER.warn("Cannot snapshot life halo pet after drops {}", entity.getUUID(), exception);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        var iterator = PENDING.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            LivingEntity entity = entry.getKey();
            PendingDeath pending = entry.getValue();
            if (entity.getServer() != server || server.getTickCount() <= pending.tick) continue;
            boolean died = !entity.isAlive() && (entity.getPose() == Pose.DYING || entity.deathTime > 0
                    || entity.getRemovalReason() == Entity.RemovalReason.KILLED);
            // 女仆可能直到死亡动画结束、remove(KILLED) 时才生成墓碑；保留快照等墓碑事件去重。
            if (died && pending.committed == null && !entity.isRemoved()
                    && MAID_LOADED && LifeHaloMaidCompat.isMaid(entity)) continue;
            iterator.remove();
            if (!died || liveOriginal(server, entity.getUUID())) {
                if (pending.committed != null) {
                    LifeHaloPetMemory data = get(server);
                    if (data.echoes.remove(entity.getUUID(), pending.committed)) data.setDirty();
                }
                continue;
            }
            // 女仆必须由墓碑事件成功去掉本次胶片后提交，禁止通用分支绕过去重。
            if (pending.committed == null && pending.afterDrops != null
                    && !(MAID_LOADED && LifeHaloMaidCompat.isMaid(entity))) {
                commit(entity, pending, pending.afterDrops, false);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING.keySet().removeIf(entity -> entity.getServer() == event.getServer());
    }

    /** 女仆墓碑事件已经位于不可取消死亡之后；成功写入记忆才允许兼容层删相关胶片。 */
    public static boolean recordMaidTombstone(LivingEntity maid) {
        if (!MAID_LOADED || !(maid.level() instanceof ServerLevel)) return false;
        PendingDeath pending = PENDING.get(maid);
        if (pending == null || !pending.owner.equals(ownerOf(maid))) return false;
        return pending.committed != null || commit(maid, pending, pending.beforeDrops, true);
    }

    private static boolean commit(LivingEntity entity, PendingDeath pending, CompoundTag tag, boolean maid) {
        if (!(entity.level() instanceof ServerLevel level) || !pending.owner.equals(ownerOf(entity))) return false;
        LifeHaloPetMemory data = get(level.getServer());
        Echo previous = data.echoes.get(entity.getUUID());
        if (previous != null && !previous.owner().equals(pending.owner)) return false;
        try {
            CompoundTag clean = withoutDroppedItems(entity, tag, maid);
            if (clean == null) return false;
            Echo echo = new Echo(entity.getUUID(), pending.owner, entity.getName().getString(),
                    level.dimension().location().toString(), entity.blockPosition().immutable(),
                    ++data.nextOrder, clean);
            data.echoes.put(echo.id(), echo);
            pending.committed = echo;
            data.setDirty();
            return true;
        } catch (RuntimeException exception) {
            LOGGER.warn("Cannot record life halo pet {}", entity.getUUID(), exception);
            return false;
        }
    }

    @Nullable
    private static CompoundTag withoutDroppedItems(LivingEntity source, CompoundTag tag, boolean maid) {
        Entity loaded = EntityType.create(tag.copy(), source.level()).orElse(null);
        if (!(loaded instanceof LivingEntity copy)) return null;
        boolean vanilla = BuiltInRegistries.ENTITY_TYPE.getKey(source.getType()).getNamespace().equals("minecraft");
        boolean knownDrops = maid || source instanceof ZombieGirl || vanilla;
        // 未知模组没有统一死亡落物约定；有装备/未清空容器时不冒险记录，避免吞物或复制。
        if (!knownDrops) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (!copy.getItemBySlot(slot).isEmpty()) return null;
            }
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) copy.setItemSlot(slot, ItemStack.EMPTY);
        if (maid) {
            if (!LifeHaloMaidCompat.clearStoredItems(copy)) return null;
        } else if (!(source instanceof ZombieGirl)) {
            // 原版马只生成掉落实体而不清原容器；鞍、箱子及货物只在离线副本上清除。
            if (vanilla && copy instanceof AbstractHorse horse) horse.getInventory().clearContent();
            if (vanilla && copy instanceof AbstractChestedHorse horse) horse.setChest(false);
            // 未知模组仍有物品的存储拒绝记录，而不是直接删掉。
            if (copy instanceof Container container && !container.isEmpty()) return null;
            if (copy instanceof InventoryCarrier carrier && !carrier.getInventory().isEmpty()) return null;
            IItemHandler handler = copy.getCapability(Capabilities.ItemHandler.ENTITY);
            if (handler != null) {
                for (int slot = 0; slot < handler.getSlots(); slot++) {
                    if (!handler.getStackInSlot(slot).isEmpty()) return null;
                    if (handler instanceof IItemHandlerModifiable modifiable) {
                        modifiable.setStackInSlot(slot, ItemStack.EMPTY);
                    }
                }
            }
        }
        // 少女的 CompanionInventory 从不死亡掉落，必须原样保留；这里只清已掉落的实际装备。
        return snapshot(copy);
    }

    private static boolean liveOriginal(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(id);
            if (entity != null && entity.isAlive()) return true;
        }
        return false;
    }

    public static boolean hasEcho(ServerPlayer player, UUID id) {
        LifeHaloPetMemory data = get(player.server);
        Echo echo = data.echoes.get(id);
        return echo != null && echo.owner().equals(player.getUUID()) && !data.resurrecting.contains(id)
                && !liveOriginal(player.server, id);
    }

    public static void sendList(ServerPlayer player) {
        List<EchoInfo> list = get(player.server).echoes.values().stream()
                .filter(echo -> echo.owner().equals(player.getUUID()))
                .sorted(Comparator.comparingLong(Echo::order).reversed().thenComparing(Echo::id))
                .limit(DISPLAY_LIMIT).map(Echo::info).toList();
        LifeHaloStatePayload.sendEchoes(player, list);
    }

    public static boolean resurrect(ServerPlayer player, UUID id) {
        if (!player.isAlive() || !StardustWitchHaloEvents.wearingLifeHalo(player) || !hasEcho(player, id)) return false;
        LifeHaloPetMemory data = get(player.server);
        Echo echo = data.echoes.get(id);
        if (!data.resurrecting.add(id)) return false;
        try {
            CompoundTag tag = echo.entityTag().copy();
            // 旧 UUID 留给死亡实体/女仆墓碑；新身体必须使用构造器生成的新 UUID。
            tag.remove("UUID");
            tag.remove("Passengers");
            tag.remove("Leash");
            tag.remove("active_effects");
            tag.remove("SleepingX");
            tag.remove("SleepingY");
            tag.remove("SleepingZ");
            tag.putShort("DeathTime", (short) 0);
            tag.putShort("HurtTime", (short) 0);
            tag.putInt("HurtByTimestamp", 0);
            tag.putShort("Fire", (short) 0);
            tag.putInt("TicksFrozen", 0);
            tag.putBoolean("HasVisualFire", false);
            tag.putBoolean("Invulnerable", false);
            Entity loaded = EntityType.create(tag, player.serverLevel()).orElse(null);
            if (!(loaded instanceof LivingEntity pet) || !player.getUUID().equals(ownerOf(pet))) return false;
            pet.setHealth(pet.getMaxHealth());
            pet.deathTime = 0;
            pet.hurtTime = 0;
            pet.hurtDuration = 0;
            pet.invulnerableTime = 0;
            pet.clearFire();
            pet.setTicksFrozen(0);
            pet.setAirSupply(pet.getMaxAirSupply());
            pet.setInvulnerable(false);
            pet.fallDistance = 0.0F;
            pet.setDeltaMovement(Vec3.ZERO);
            // Sitting / NoAI 属于主人的原始设定，不擅自重置。
            if (MAID_LOADED) LifeHaloMaidCompat.resetDeathState(pet);
            if (!placeSafely(player, pet) || liveOriginal(player.server, id)) return false;
            if (!player.serverLevel().addFreshEntity(pet)) return false;
            // 同一条只能成功一次；生成失败、无安全落点、所有权不符均保留原记录。
            data.echoes.remove(id, echo);
            data.setDirty();
            return true;
        } catch (RuntimeException exception) {
            LOGGER.warn("Cannot resurrect life halo pet {}", id, exception);
            return false;
        } finally {
            data.resurrecting.remove(id);
        }
    }

    private static boolean placeSafely(ServerPlayer player, LivingEntity pet) {
        ServerLevel level = player.serverLevel();
        List<BlockPos> positions = new ArrayList<>();
        BlockPos center = player.blockPosition();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -4; dy <= 4; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    if (Vec3.atBottomCenterOf(pos).distanceToSqr(player.position()) <= 16.0D) positions.add(pos);
                }
            }
        }
        positions.sort(Comparator.comparingDouble(pos -> Vec3.atBottomCenterOf(pos).distanceToSqr(player.position())));
        for (BlockPos pos : positions) {
            if (pos.getY() < level.getMinBuildHeight() || !level.hasChunkAt(pos)
                    || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                    || !ZombieGirl.isSafeGroundDestination(pos, level)) continue;
            pet.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, player.getYRot(), 0.0F);
            AABB box = pet.getBoundingBox();
            if (box.maxY > level.getMaxBuildHeight() || !level.getWorldBorder().isWithinBounds(box)) continue;
            boolean dryAndLoaded = true;
            for (BlockPos occupied : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX - 1.0E-7D, box.maxY - 1.0E-7D, box.maxZ - 1.0E-7D))) {
                if (!level.hasChunkAt(occupied) || !level.getFluidState(occupied).isEmpty()) {
                    dryAndLoaded = false;
                    break;
                }
            }
            if (dryAndLoaded && level.noCollision(pet, box)) return true;
        }
        return false;
    }
}
