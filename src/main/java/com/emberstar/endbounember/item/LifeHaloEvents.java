package com.emberstar.endbounember.item;

import java.util.ArrayList;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.TrinketEffects;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 生命光环仅实现当前被动；技能、星尘减伤与免死均不从这里授予。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class LifeHaloEvents {
    private static final ResourceLocation HALO_HEALTH_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "life_halo_health");
    private static final ResourceLocation PLAYER_STAR_HEALTH_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "life_star_health");
    private static final ResourceLocation COMPANION_STAR_HEALTH_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "trinket_life_health");

    private LifeHaloEvents() {
    }

    /** 供 Herobrine 等独立范围伤害、夺装入口过滤主动敌意；被实际打伤后允许报复。 */
    public static boolean isNeutralTo(Mob mob, LivingEntity target) {
        return StardustWitchHaloEvents.wearingLifeHalo(target)
                && StardustWitchHaloEvents.isLifeHaloNeutralTo(mob, target);
    }

    /** FoodData 混入实现此接口，直接绑定所属玩家，不建立会泄漏玩家的全局映射。 */
    public interface PlayerFoodData {
        void endboundEmber$setPlayer(Player player);
    }

    /** FoodData 的玩家关联拦截统一调用；只冻结服务端消耗，不阻断客户端同步或补满数值。 */
    public static boolean preventsHungerConsumption(Player player) {
        return !player.level().isClientSide && StardustWitchHaloEvents.wearingLifeHalo(player);
    }

    @SubscribeEvent
    public static void onPlayerPreTick(PlayerTickEvent.Pre event) {
        updatePassives(event.getEntity(), false);
    }

    @SubscribeEvent
    public static void onPlayerPostTick(PlayerTickEvent.Post event) {
        updatePassives(event.getEntity(), true);
    }

    @SubscribeEvent
    public static void onLivingPreTick(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof LivingEntity wearer && !(wearer instanceof Player)
                && TrinketEffects.isSupportedWearer(wearer)) {
            updatePassives(wearer, false);
        }
    }

    @SubscribeEvent
    public static void onLivingPostTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof LivingEntity wearer && !(wearer instanceof Player)
                && TrinketEffects.isSupportedWearer(wearer)) {
            updatePassives(wearer, true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect().value().getCategory() == MobEffectCategory.HARMFUL
                && StardustWitchHaloEvents.wearingLifeHalo(event.getEntity())) {
            // 1.21.1 的 Applicable 使用自己的 Result 枚举，不是取消事件。
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    private static void updatePassives(LivingEntity wearer, boolean heal) {
        if (wearer.level().isClientSide) return;
        boolean halo = wearer.isAlive() && StardustWitchHaloEvents.wearingLifeHalo(wearer);
        boolean star = wearer instanceof Player player ? LifeStarItem.isEquipped(player)
                : TrinketEffects.wears(wearer, EndboundEmber.LIFE_STAR.get());
        updateHealthBonuses(wearer, star && wearer.isAlive());
        if (!halo) return;
        // 先清存量有害效果；前后各维护一次，覆盖刚戴上光环和强行写入效果的模组。
        for (var effect : new ArrayList<>(wearer.getActiveEffects())) {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                wearer.removeEffect(effect.getEffect());
            }
        }
        if (wearer instanceof Player player) player.getFoodData().setExhaustion(0.0F);
        if (heal && wearer.tickCount % 8 == 0 && wearer.isAlive()
                && wearer.getHealth() < wearer.getMaxHealth()) {
            wearer.heal(1.0F);
        }
    }

    /**
     * 原子切换生命星 / 生命环的生命加成，避免先拆 +180 再补 +80 导致当前生命被中间值截断。
     * 只处理本模组自己的三个 ID，其他装备、基础生命与乘算加成全部保留。
     */
    public static void updateHealthBonuses(LivingEntity wearer, boolean lifeStar) {
        if (wearer.level().isClientSide) return;
        AttributeInstance health = wearer.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        boolean halo = wearer.isAlive() && StardustWitchHaloEvents.wearingLifeHalo(wearer);
        ResourceLocation starId = wearer instanceof Player ? PLAYER_STAR_HEALTH_ID : COMPANION_STAR_HEALTH_ID;
        ResourceLocation oldStarId = wearer instanceof Player ? COMPANION_STAR_HEALTH_ID : PLAYER_STAR_HEALTH_ID;
        // 保存生命环加成，避免重登读取当前生命时先被基础上限截断；玩家生命星沿用原有持久方式。
        updateBonus(health, HALO_HEALTH_ID, halo, 180.0D, true);
        updateBonus(health, starId, lifeStar && !halo, 80.0D, wearer instanceof Player);
        if (health.getModifier(oldStarId) != null) health.removeModifier(oldStarId);
        if (wearer.getHealth() > wearer.getMaxHealth()) wearer.setHealth(wearer.getMaxHealth());
    }

    private static void updateBonus(AttributeInstance health, ResourceLocation id, boolean active,
            double amount, boolean persistent) {
        AttributeModifier current = health.getModifier(id);
        if (!active) {
            if (current != null) health.removeModifier(id);
        } else if (current == null || current.amount() != amount
                || current.operation() != AttributeModifier.Operation.ADD_VALUE) {
            if (current != null) health.removeModifier(id);
            AttributeModifier modifier = new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE);
            if (persistent) health.addPermanentModifier(modifier);
            else health.addTransientModifier(modifier);
        }
    }
}
