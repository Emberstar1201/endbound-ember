package com.emberstar.endbounember.item;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.ChurchGeneration;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 晨曦护符。
 *
 * <p>佩戴后免疫凋灵、末影龙与远古城市监守者施加的黑暗与凋零效果，
 * 攻击亡灵与 BOSS 时伤害提升。</p>
 */
public class DawnAmuletItem extends Item {
    private static final int COLOR = 0xFFD98A;

    /** 对亡灵生物的攻击伤害加成（+200%）。 */
    public static final double UNDEAD_BONUS = 3.0D;
    /** 对 BOSS 生物的攻击伤害加成（+250%）。 */
    public static final double BOSS_BONUS = 3.5D;

    /** 护符免疫的负面效果：黑暗（凋灵 / 末影龙 / 监守者）与凋零。 */
    private static final Set<Holder<MobEffect>> IMMUNE_EFFECTS =
            Set.of(MobEffects.DARKNESS, MobEffects.BLINDNESS, MobEffects.WITHER);

    /** 判定为 BOSS 的生物（原版 BOSS 全家桶）。 */
    private static final Set<EntityType<?>> BOSSES = Set.of(EntityType.WITHER, EntityType.ENDER_DRAGON,
            EntityType.ELDER_GUARDIAN, EntityType.WARDEN);

    public DawnAmuletItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack))
                .withStyle(style -> style.withColor(COLOR));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        tooltip.add(Component.translatable("item.endbound_ember.dawn_amulet.condition")
                .withStyle(style -> style.withColor(COLOR)));
        tooltip.add(Component.translatable("item.endbound_ember.dawn_amulet.immunity")
                .withStyle(style -> style.withColor(COLOR)));
        tooltip.add(Component.translatable("item.endbound_ember.dawn_amulet.undead")
                .withStyle(style -> style.withColor(COLOR)));
        tooltip.add(Component.translatable("item.endbound_ember.dawn_amulet.boss")
                .withStyle(style -> style.withColor(COLOR)));
        tooltip.add(Component.translatable("item.endbound_ember.accessory.ragnarok_protection")
                .withStyle(style -> style.withColor(COLOR)));
    }

    /** 实际持有护符时，补上创造模式拿取或已完成进度后的通知。 */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity instanceof ServerPlayer player && stack.is(EndboundEmber.DAWN_AMULET.get())
                && !Events.hasReceivedChurchLocator(player)
                && !Events.PENDING_CHURCH_LOCATORS.containsKey(player.getUUID())) {
            Events.notifyWhenChurchIsReady(player);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return super.use(level, player, hand);
        if (player instanceof ServerPlayer serverPlayer) Events.queryChurchLocator(serverPlayer);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    /** 是否佩戴护符：主手、副手或 Curios 饰品栏。 */
    public static boolean isEquipped(Player player) {
        if (player.getMainHandItem().is(EndboundEmber.DAWN_AMULET.get())
                || player.getOffhandItem().is(EndboundEmber.DAWN_AMULET.get())) {
            return true;
        }
        if (!ModList.get().isLoaded("curios")) return false;
        return com.emberstar.endbounember.compat.CuriosCompat.isEquipped(
                player, EndboundEmber.DAWN_AMULET.get());
    }

    /** 是否为亡灵生物。 */
    public static boolean isUndead(LivingEntity entity) {
        return entity.getType().is(EntityTypeTags.UNDEAD);
    }

    /** 是否为 BOSS 生物。 */
    public static boolean isBoss(LivingEntity entity) {
        return BOSSES.contains(entity.getType());
    }

    @EventBusSubscriber(modid = EndboundEmber.MODID)
    public static final class Events {
        private static final ResourceLocation DAWN_AMULET_ADVANCEMENT =
                ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "dawn_amulet");
        private static final String CHURCH_LOCATOR_SENT = "endbound_ember_church_locator_sent";
        private static final Map<UUID, ChurchLocatorStatus> PENDING_CHURCH_LOCATORS = new HashMap<>();

        private enum ChurchLocatorStatus {
            WAITING, FAILED
        }

        @SubscribeEvent
        public static void onAdvancementEarned(AdvancementEvent.AdvancementEarnEvent event) {
            if (!DAWN_AMULET_ADVANCEMENT.equals(event.getAdvancement().id())
                    || !(event.getEntity() instanceof ServerPlayer player)) return;
            notifyWhenChurchIsReady(player);
        }

        @SubscribeEvent
        public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer player && !hasReceivedChurchLocator(player)
                    && hasDawnAmuletAdvancement(player)) {
                notifyWhenChurchIsReady(player);
            }
        }

        @SubscribeEvent
        public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                PENDING_CHURCH_LOCATORS.remove(player.getUUID());
            }
        }

        @SubscribeEvent
        public static void onServerStopping(ServerStoppingEvent event) {
            PENDING_CHURCH_LOCATORS.clear();
        }

        @SubscribeEvent
        public static void onServerTick(ServerTickEvent.Post event) {
            if (PENDING_CHURCH_LOCATORS.isEmpty()) return;
            var locator = ChurchGeneration.getLocator(event.getServer());
            ChurchLocatorStatus status = ChurchGeneration.isGenerationFailed(event.getServer())
                    ? ChurchLocatorStatus.FAILED : ChurchLocatorStatus.WAITING;
            var iterator = PENDING_CHURCH_LOCATORS.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
                if (player == null || hasReceivedChurchLocator(player)) {
                    iterator.remove();
                } else if (locator.isPresent()) {
                    sendChurchLocator(player, locator.get());
                    iterator.remove();
                } else if (entry.getValue() != status) {
                    entry.setValue(status);
                    sendChurchLocatorStatus(player, status);
                }
            }
        }

        private static boolean hasDawnAmuletAdvancement(ServerPlayer player) {
            AdvancementHolder advancement = player.serverLevel().getServer().getAdvancements().get(DAWN_AMULET_ADVANCEMENT);
            return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
        }

        private static boolean hasReceivedChurchLocator(ServerPlayer player) {
            return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(CHURCH_LOCATOR_SENT);
        }

        private static void notifyWhenChurchIsReady(ServerPlayer player) {
            if (hasReceivedChurchLocator(player)) return;
            var locator = ChurchGeneration.getLocator(player.serverLevel().getServer());
            if (locator.isPresent()) {
                PENDING_CHURCH_LOCATORS.remove(player.getUUID());
                sendChurchLocator(player, locator.get());
            } else {
                ChurchLocatorStatus status = ChurchGeneration.isGenerationFailed(player.serverLevel().getServer())
                        ? ChurchLocatorStatus.FAILED : ChurchLocatorStatus.WAITING;
                if (PENDING_CHURCH_LOCATORS.put(player.getUUID(), status) != status) {
                    sendChurchLocatorStatus(player, status);
                }
            }
        }

        public static void queryChurchLocator(ServerPlayer player) {
            var server = player.serverLevel().getServer();
            var locator = ChurchGeneration.getLocator(server);
            if (locator.isPresent()) {
                if (hasReceivedChurchLocator(player)) {
                    sendChurchLocatorMessage(player, locator.get());
                } else {
                    PENDING_CHURCH_LOCATORS.remove(player.getUUID());
                    sendChurchLocator(player, locator.get());
                }
            } else if (!hasReceivedChurchLocator(player)) {
                notifyWhenChurchIsReady(player);
            } else {
                sendChurchLocatorStatus(player, ChurchGeneration.isGenerationFailed(server)
                        ? ChurchLocatorStatus.FAILED : ChurchLocatorStatus.WAITING);
            }
        }

        private static void sendChurchLocatorStatus(ServerPlayer player, ChurchLocatorStatus status) {
            player.sendSystemMessage(Component.translatable(status == ChurchLocatorStatus.FAILED
                    ? "message.endbound_ember.church_locator_failed"
                    : "message.endbound_ember.church_locator_pending"));
        }

        private static void sendChurchLocator(ServerPlayer player, ChurchGeneration.Locator locator) {
            sendChurchLocatorMessage(player, locator);
            CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            persisted.putBoolean(CHURCH_LOCATOR_SENT, true);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        }

        private static void sendChurchLocatorMessage(ServerPlayer player, ChurchGeneration.Locator locator) {
            ResourceLocation dimensionId = locator.dimension().location();
            Component dimension = Component.translatableWithFallback(
                    dimensionId.toLanguageKey("dimension.endbound_ember"), dimensionId.toString());
            BlockPos entrance = locator.entrance();
            player.sendSystemMessage(Component.translatable("message.endbound_ember.church_locator",
                    dimension, entrance.getX(), entrance.getY(), entrance.getZ()));
        }

        /** 佩戴时清除并持续压制黑暗 / 凋零效果。 */
        @SubscribeEvent
        public static void onPlayerTick(PlayerTickEvent.Post event) {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            if (!isEquipped(player)) return;

            for (Holder<MobEffect> effect : IMMUNE_EFFECTS) {
                player.removeEffect(effect);
            }
        }

        /** 攻击亡灵 / BOSS 时提升伤害；与上位护符同时佩戴时取最高倍率，不叠加。 */
        @SubscribeEvent
        public static void onIncomingDamage(LivingIncomingDamageEvent event) {
            if (event.getEntity().level().isClientSide) return;
            if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
            if (event.getSource().getDirectEntity() != player) return;

            boolean dawn = isEquipped(player);
            boolean anahita = AnahitaFirstlightLiddellItem.isEquipped(player);
            if (!dawn && !anahita) return;

            LivingEntity target = event.getEntity();
            double multiplier = 1.0D;
            if (isBoss(target)) {
                multiplier = Math.max(dawn ? BOSS_BONUS : 1.0D,
                        anahita ? AnahitaFirstlightLiddellItem.BOSS_MULTIPLIER : 1.0D);
            } else if (isUndead(target)) {
                multiplier = Math.max(dawn ? UNDEAD_BONUS : 1.0D,
                        anahita ? AnahitaFirstlightLiddellItem.UNDEAD_MULTIPLIER : 1.0D);
            }
            if (multiplier <= 1.0D) return;
            event.setAmount((float) (event.getAmount() * multiplier));
        }
    }
}
