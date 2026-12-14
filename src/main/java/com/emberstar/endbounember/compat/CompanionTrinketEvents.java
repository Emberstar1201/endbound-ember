package com.emberstar.endbounember.compat;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.ZombieGirl;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 饰品对非玩家佩戴者的服务端事件接线。
 *
 * <p>少女与女仆统一在 Incoming 处理减伤/免疫，在 Pre LOWEST 判定保命，
 * 不在女仆的晚期饰品回调重复结算。攻击加成、仇恨中立覆盖两者。</p>
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class CompanionTrinketEvents {
    private CompanionTrinketEvents() {
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof ZombieGirl girl && !girl.level().isClientSide) {
            TrinketEffects.tick(girl);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) return;

        // 同伴统一结算普通减伤、类型免疫和已生效无敌。
        if (TrinketEffects.isSupportedWearer(victim)) {
            TrinketEffects.DamageResult result =
                    TrinketEffects.onIncomingDamage(victim, event.getSource(), event.getAmount());
            if (result.canceled()) {
                event.setCanceled(true);
                return;
            }
            if (result.amount() != event.getAmount()) event.setAmount(result.amount());
        }

        // 少女或女仆作为攻击方：护符对亡灵 / BOSS 的伤害加成。
        if (event.getSource().getEntity() instanceof LivingEntity attacker
                && attacker != victim
                && TrinketEffects.isSupportedWearer(attacker)) {
            float boosted = TrinketEffects.onAttack(attacker, victim, event.getAmount());
            if (boosted != event.getAmount()) event.setAmount(boosted);
        }
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onLethalDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !TrinketEffects.isSupportedWearer(victim)) return;
        if (TrinketEffects.preventLethalDamage(victim, event.getNewDamage())) {
            event.setNewDamage(0.0F);
        }
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getNewAboutToBeSetTarget() instanceof LivingEntity target)) return;
        if (!TrinketEffects.isSupportedWearer(target)) return;

        // 末影系绝对中立。
        if (TrinketEffects.isEndKin(event.getEntity()) && TrinketEffects.pacifiesEndKin(target)) {
            event.setCanceled(true);
            return;
        }
        // 守卫者中立：除非目标先动手。
        if (TrinketEffects.isGuardian(event.getEntity())
                && TrinketEffects.pacifiesGuardians(target)
                && event.getEntity() instanceof Mob mob
                && mob.getLastHurtByMob() != target) {
            event.setCanceled(true);
            return;
        }
        // 手绳：怪物不再主动锁定。
        if (event.getEntity() instanceof Enemy
                && TrinketEffects.pacifiesMonsters(target)) {
            event.setCanceled(true);
        }
    }
}
