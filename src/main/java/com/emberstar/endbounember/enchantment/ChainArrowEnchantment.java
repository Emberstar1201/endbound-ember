package com.emberstar.endbounember.enchantment;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Optional;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.FriendlyMobs;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * 贯穿链条：弓 / 弩专属，最高 III 级。
 * 首击正常结算后弹射不同敌人，每跳造成首击伤害的 60% / 70% / 80%；
 * 与爆破箭矢互斥。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class ChainArrowEnchantment {
    public static final ResourceKey<Enchantment> KEY = ResourceKey.create(Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "chain_arrow"));

    /** 旧版 ChainArrowConfig.bounceCountLevel1 / 2 / 3 默认值（1 / 2 / 3 次弹射）。 */
    private static final int[] BOUNCE_COUNT = { 1, 2, 3 };
    private static final float[] DAMAGE_RATIO = { 0.6F, 0.7F, 0.8F };
    /** 旧版 ChainArrowConfig.searchRange 默认值：寻找下一目标的搜索半径（格）。 */
    private static final double SEARCH_RANGE = 10.0D;

    /** 旧版 ChainArrowHandler.TAG_CHAIN_LEVEL：记录箭上的附魔等级。 */
    private static final String TAG_LEVEL = "EndboundEmberChainArrowLevel";
    private static final String TAG_TRIGGERED = "EndboundEmberChainArrowTriggered";

    private ChainArrowEnchantment() {
    }

    /** 旧版 ChainArrowHandler.getChainLevel：取主副手弓 / 弩上的较大等级。 */
    private static int levelOfHands(LivingEntity shooter) {
        return Math.max(levelOf(shooter.getMainHandItem()), levelOf(shooter.getOffhandItem()));
    }

    /** 读取物品上的贯穿链条附魔等级，附魔书存放在 STORED_ENCHANTMENTS 中。 */
    public static int levelOf(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        if (!(stack.getItem() instanceof BowItem) && !(stack.getItem() instanceof CrossbowItem)) return 0;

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

    /** 箭矢生成：把射手弓 / 弩上的附魔等级写入箭，避免箭飞行期间切换武器丢失效果。 */
    @SubscribeEvent
    public static void onArrowJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof AbstractArrow arrow)) return;

        CompoundTag tag = arrow.getPersistentData();
        if (tag.contains(TAG_LEVEL)) return;
        if (!(arrow.getOwner() instanceof LivingEntity shooter)) return;

        int level = levelOfHands(shooter);
        if (level <= 0) return;

        tag.putInt(TAG_LEVEL, level);
    }

    /** 首击正常结算后再弹射；提前标记，避免附加伤害递归触发。 */
    @SubscribeEvent
    public static void onDamageApplied(LivingDamageEvent.Post event) {
        if (!event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) return;
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)) return;
        Level level = arrow.level();
        if (level.isClientSide() || event.getNewDamage() <= 0.0F) return;
        CompoundTag tag = arrow.getPersistentData();
        int enchantLevel = tag.getInt(TAG_LEVEL);
        if (enchantLevel <= 0 || tag.getBoolean(TAG_TRIGGERED)) return;
        tag.putBoolean(TAG_TRIGGERED, true);

        int index = Math.min(enchantLevel, BOUNCE_COUNT.length) - 1;
        float bounceDamage = event.getNewDamage() * DAMAGE_RATIO[index];
        Entity owner = arrow.getOwner();
        LivingEntity current = event.getEntity();
        Set<LivingEntity> visited = new HashSet<>();
        visited.add(current);
        for (int i = 0; i < BOUNCE_COUNT[index]; i++) {
            LivingEntity next = findNextTarget(level, current, owner, visited);
            if (next == null) break;
            visited.add(next);
            next.hurt(level.damageSources().arrow(arrow, owner), bounceDamage);
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        next.getX(), next.getY() + next.getBbHeight() * 0.5D, next.getZ(),
                        3, 0.2D, 0.2D, 0.2D, 0.02D);
            }
            current = next;
        }
    }

    /** 在搜索半径内寻找距当前目标最近的下一目标，排除友方。 */
    private static LivingEntity findNextTarget(Level level, LivingEntity current, Entity owner,
            Set<LivingEntity> visited) {
        AABB area = current.getBoundingBox().inflate(SEARCH_RANGE);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && !visited.contains(e) && e != owner && !e.isSpectator()
                        && e.distanceToSqr(current) <= SEARCH_RANGE * SEARCH_RANGE
                        && !FriendlyMobs.isProtected(e));
        return candidates.stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(current)))
                .orElse(null);
    }
}
