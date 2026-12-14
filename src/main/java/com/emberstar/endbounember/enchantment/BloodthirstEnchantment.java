package com.emberstar.endbounember.enchantment;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.WeakHashMap;
import java.util.UUID;
import java.util.Optional;

import com.emberstar.endbounember.EndboundEmber;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 嗜血：武器附魔，最高 I 级。
 * 每次有效近战命中回复实际造成伤害的 10%，无冷却。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class BloodthirstEnchantment {
    public static final ResourceKey<Enchantment> KEY = ResourceKey.create(Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "bloodthirst"));

    private static final float HEAL_RATIO = 0.10F;
    private static final Map<DamageSource, Map<UUID, Float>> TARGET_HEALTH = new WeakHashMap<>();

    private static final int TOOLTIP_COLOR = 0xB03A2E;

    private BloodthirstEnchantment() {
    }

    /** 读取物品上的嗜血附魔等级，附魔书存放在 STORED_ENCHANTMENTS 中。 */
    public static int levelOf(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        int level = levelOf(stack, DataComponents.ENCHANTMENTS);
        if (level > 0) return level;
        return levelOf(stack, DataComponents.STORED_ENCHANTMENTS);
    }

    private static int levelOf(ItemStack stack, DataComponentType<ItemEnchantments> type) {
        ItemEnchantments enchantments = stack.getOrDefault(type, ItemEnchantments.EMPTY);
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            Optional<ResourceKey<Enchantment>> key = entry.getKey().unwrapKey();
            if (key.isPresent() && key.get().equals(KEY)) return entry.getIntValue();
        }
        return 0;
    }

    @SubscribeEvent
    public static void beforeDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!event.getSource().is(DamageTypes.PLAYER_ATTACK)) return;
        if (!(event.getSource().getDirectEntity() instanceof ServerPlayer player)) return;
        if (event.getEntity() == player || levelOf(player.getMainHandItem()) <= 0) return;
        TARGET_HEALTH.computeIfAbsent(event.getSource(), source -> new HashMap<>())
                .put(event.getEntity().getUUID(), event.getEntity().getHealth());
    }

    @SubscribeEvent
    public static void afterDamage(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide()) return;
        Map<UUID, Float> targets = TARGET_HEALTH.get(event.getSource());
        if (targets == null) return;
        Float healthBefore = targets.remove(event.getEntity().getUUID());
        if (targets.isEmpty()) TARGET_HEALTH.remove(event.getSource());
        if (healthBefore == null || event.getNewDamage() <= 0.0F) return;
        if (!(event.getSource().getDirectEntity() instanceof ServerPlayer player)) return;
        float actualDamage = Math.min(event.getNewDamage(),
                Math.max(0.0F, healthBefore - event.getEntity().getHealth()));
        player.heal(actualDamage * HEAL_RATIO);
    }

    /** 物品提示：在附魔名称之后追加效果说明。 */
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (levelOf(stack) <= 0) return;

        List<Component> tooltip = event.getToolTip();
        String enchantName = Component.translatable("enchantment.endbound_ember.bloodthirst").getString();
        int insertAt = tooltip.size();
        for (int i = 0; i < tooltip.size(); i++) {
            if (tooltip.get(i).getString().startsWith(enchantName)) {
                insertAt = i + 1;
                break;
            }
        }
        tooltip.add(insertAt, Component.translatable("endbound_ember.bloodthirst.desc")
                .withStyle(style -> style.withColor(TOOLTIP_COLOR)));
    }
}
