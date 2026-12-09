package com.emberstar.endbounember.item;

import java.util.ArrayList;
import java.util.Set;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.TrinketEffects;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 三枚光环与两枚护符共同提供的负面状态免疫。
 * 普通效果在 Applicable 阶段直接判为无效；L2 以 ForceEffect 施加的效果由 Mixin 拦截。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class AccessoryDebuffImmunity {
    private static final int PURGE_INTERVAL = 20;

    /** 这些效果不属于 HARMFUL 分类，却是莱特朗恶意按负面效果强制施加的。 */
    private static final Set<ResourceLocation> EXTRA_DEBUFFS = Set.of(
            id("l2hostility", "antibuild"),
            id("l2hostility", "gravity"),
            id("l2hostility", "moonwalk"),
            id("l2complements", "armor_corrosion"),
            id("l2complements", "bleed"),
            id("l2complements", "curse"),
            id("l2complements", "frost"),
            id("l2complements", "incarceration"),
            id("l2complements", "soul_burning"));

    private AccessoryDebuffImmunity() {
    }

    private static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    /** 是否佩戴任意一件提供免疫的饰品。 */
    public static boolean wears(LivingEntity entity) {
        if (entity == null) return false;
        if (StardustWitchHaloEvents.wearingStardustHalo(entity)
                || StardustWitchHaloEvents.wearingLifeHalo(entity)
                || StardustWitchHaloEvents.wearingTimeHalo(entity)) {
            return true;
        }
        if (entity instanceof Player player) {
            return DawnAmuletItem.isEquipped(player) || AnahitaFirstlightLiddellItem.isEquipped(player);
        }
        return TrinketEffects.isSupportedWearer(entity)
                && (TrinketEffects.wears(entity, EndboundEmber.DAWN_AMULET.get())
                        || TrinketEffects.wears(entity, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get()));
    }

    /** 是否为应被拦截的负面状态。 */
    public static boolean isDebuff(MobEffect effect) {
        if (effect.getCategory() == MobEffectCategory.HARMFUL) return true;
        ResourceLocation key = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        return key != null && EXTRA_DEBUFFS.contains(key);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        MobEffectInstance instance = event.getEffectInstance();
        if (instance != null && isDebuff(instance.getEffect().value()) && wears(event.getEntity())) {
            // 1.21.1 的 Applicable 使用自己的 Result 枚举，不是取消事件。
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide && player.tickCount % PURGE_INTERVAL == 0) purge(player);
    }

    @SubscribeEvent
    public static void onLivingTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof LivingEntity wearer && !(wearer instanceof Player)
                && wearer.tickCount % PURGE_INTERVAL == 0 && TrinketEffects.isSupportedWearer(wearer)) {
            purge(wearer);
        }
    }

    /** 清理佩戴前已存在、或从强制路径残留的负面状态。 */
    public static void purge(LivingEntity wearer) {
        if (wearer.level().isClientSide || !wears(wearer)) return;
        for (MobEffectInstance instance : new ArrayList<>(wearer.getActiveEffects())) {
            if (isDebuff(instance.getEffect().value())) wearer.removeEffect(instance.getEffect());
        }
    }
}
