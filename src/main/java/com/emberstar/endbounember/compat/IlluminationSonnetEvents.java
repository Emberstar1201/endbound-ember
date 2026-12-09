package com.emberstar.endbounember.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.ModAdvancements;
import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/** 启示录·十四行诗的掉落与拾取成就。事件签名不引用可选依赖的类型。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class IlluminationSonnetEvents {
    private static final String ADVANCEMENT = "illumination_sonnet";
    private static final ResourceLocation RAGNAROK = ResourceLocation.fromNamespaceAndPath("l2hostility", "ragnarok");
    private static final TagKey<EntityType<?>> NO_DROP = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath("l2hostility", "no_drop"));

    // 仅在服务端使用：死亡前暂存伤害身份，死亡后记录具体事件，不写入实体存档。
    private static final Map<LivingEntity, DeathAttempt> ATTEMPTS = new IdentityHashMap<>();

    private IlluminationSonnetEvents() {}

    private record DeathAttempt(DamageSource source, LivingDeathEvent death) {}

    static void beforeLethalTraitRemoval(LivingEntity target, DamageSource source) {
        if (EndboundEmber.ILLUMINATION_SONNET != null && playerKiller(source) != null && hasRawRagnarok(target)) {
            ATTEMPTS.put(target, new DeathAttempt(source, null));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!event.getEntity().level().isClientSide && !ATTEMPTS.isEmpty()) ATTEMPTS.remove(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTotem(LivingUseTotemEvent event) {
        if (!event.getEntity().level().isClientSide && !ATTEMPTS.isEmpty()) ATTEMPTS.remove(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel) || EndboundEmber.ILLUMINATION_SONNET == null) return;
        DeathAttempt previous = ATTEMPTS.remove(target);
        DamageSource source = event.getSource();
        if (playerKiller(source) == null) return;

        // 只接收同一个伤害对象的剥除快照；后续再次触发死亡事件时不能重用。
        boolean stripped = previous != null && previous.death() == null && previous.source() == source
                && target.isDeadOrDying();
        if (stripped || hasRawRagnarok(target)) ATTEMPTS.put(target, new DeathAttempt(source, event));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level) || ATTEMPTS.isEmpty()) return;
        DeathAttempt attempt = ATTEMPTS.remove(target);
        // 无论能否掉落都先消费。此时死亡事件已派发完，以其最终取消状态为准。
        if (attempt == null || attempt.death() == null || attempt.source() != event.getSource()
                || attempt.death().isCanceled() || event.isCanceled()
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT) || disallowsDrops(target)) return;

        DeferredItem<?> sonnet = EndboundEmber.ILLUMINATION_SONNET;
        ServerPlayer killer = playerKiller(event.getSource());
        if (sonnet == null || killer == null) return;
        // 与原版实体战利品一致：取归属玩家装备上的抢夺，而非最后接触过该怪的玩家。
        int looting = EnchantmentHelper.getEnchantmentLevel(
                level.holderLookup(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), killer);
        int chancePercent = 15 + 5 * Math.clamp(looting, 0, 3);
        if (target.getRandom().nextInt(100) >= chancePercent) return;

        ItemEntity drop = new ItemEntity(level, target.getX(), target.getY(), target.getZ(), sonnet.toStack());
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }

    @SubscribeEvent
    public static void onServerTickEnd(ServerTickEvent.Post event) {
        // 兜底清除未进入掉落流程的死亡尝试（例如取消死亡、复活或特殊实体）。
        ATTEMPTS.clear();
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        DeferredItem<?> sonnet = EndboundEmber.ILLUMINATION_SONNET;
        if (sonnet != null && event.getOriginalStack().is(sonnet.get())
                && event.getOriginalStack().getCount() > event.getCurrentStack().getCount()) {
            ModAdvancements.award(player, ADVANCEMENT);
        }
    }

    private static ServerPlayer playerKiller(DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer player) return player;
        if (source.getDirectEntity() instanceof Projectile projectile
                && (source.getEntity() == null || source.getEntity() == projectile)
                && projectile.getOwner() instanceof ServerPlayer owner) return owner;
        return null;
    }

    private static boolean hasRawRagnarok(LivingEntity target) {
        L2Access access = L2Access.INSTANCE;
        if (access == null) return false;
        try {
            Object cap = access.existingCap(target);
            if (cap == null) return false;
            // 直接读词条表，不经过可能被压制规则过滤的效果查询。
            Map<?, ?> traits = (Map<?, ?>) access.traits().get(cap);
            for (var entry : traits.entrySet()) {
                if (entry.getValue() instanceof Integer rank && rank > 0
                        && RAGNAROK.equals(access.traitId().invoke(entry.getKey()))) return true;
            }
            return false;
        } catch (ReflectiveOperationException ex) {
            disableDropAccess(ex);
            return false;
        }
    }

    private static boolean disallowsDrops(LivingEntity target) {
        L2Access access = L2Access.INSTANCE;
        if (access == null || target.getType().is(NO_DROP)) return true;
        try {
            Object cap = access.existingCap(target);
            return cap != null && access.noDrop().getBoolean(cap);
        } catch (ReflectiveOperationException ex) {
            disableDropAccess(ex);
            return true;
        }
    }

    private static void disableDropAccess(Throwable ex) {
        L2Access.INSTANCE = null;
        logAccessFailure(ex);
    }

    private static void logAccessFailure(Throwable ex) {
        LogUtils.getLogger().warn("无法读取 L2Hostility 的诸神黄昏资格或禁掉落标记；已禁用十四行诗掉落", ex);
    }

    /** 仅在确认联动物品已启用且遇到玩家击杀时，延迟解析 L2 的原始数据接口。 */
    private record L2Access(Object mobHolder, Method existing, Field traits, Field noDrop, Method traitId) {
        private static L2Access INSTANCE = resolve();

        private static L2Access resolve() {
            try {
                Class<?> misc = Class.forName("dev.xkmc.l2hostility.init.registrate.LHMiscs");
                Class<?> cap = Class.forName("dev.xkmc.l2hostility.content.capability.mob.MobTraitCap");
                Class<?> trait = Class.forName("dev.xkmc.l2hostility.content.traits.base.MobTrait");
                Object mob = misc.getField("MOB").get(null);
                Method type = Class.forName("dev.xkmc.l2core.init.reg.simple.AttVal$CapVal").getMethod("type");
                Method existing = Class.forName("dev.xkmc.l2core.capability.attachment.GeneralCapabilityHolder")
                        .getMethod("getExisting", net.neoforged.neoforge.attachment.IAttachmentHolder.class);
                return new L2Access(type.invoke(mob), existing, cap.getField("traits"), cap.getField("noDrop"),
                        trait.getMethod("getRegistryName"));
            } catch (ReflectiveOperationException | LinkageError ex) {
                logAccessFailure(ex);
                return null;
            }
        }

        private Object existingCap(LivingEntity target) throws ReflectiveOperationException {
            return ((Optional<?>) existing.invoke(mobHolder, target)).orElse(null);
        }
    }
}
