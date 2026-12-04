package com.emberstar.endbounember.compat;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.tlm.TouhouMaidCompat;
import com.emberstar.endbounember.entity.ZombieGirl;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 饰品对非玩家佩戴者的服务端事件接线。
 *
 * <p>少女保持完整的受击结算；女仆在此提前处理普通饰品减伤，
 * 保命和免疫仍由 {@code IMaidBauble.onInjured} 逐件回调处理。攻击加成、仇恨中立覆盖两者。</p>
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

        // 少女作为受击方：完整结算其背包里的全部饰品。
        if (victim instanceof ZombieGirl girl) {
            TrinketEffects.DamageResult result =
                    TrinketEffects.onIncomingDamage(girl, event.getSource(), event.getAmount());
            if (result.canceled()) {
                event.setCanceled(true);
                return;
            }
            if (result.amount() != event.getAmount()) event.setAmount(result.amount());
        } else if (ModList.get().isLoaded("touhou_little_maid") && TouhouMaidCompat.isMaid(victim)) {
            // 普通减伤先于原版护甲，晚期 onInjured 回调不再重复应用倍率。
            event.setAmount(TouhouMaidCompat.reduceDamageBeforeArmor(
                    victim, event.getSource(), event.getAmount()));
        }

        // 少女或女仆作为攻击方：护符对亡灵 / BOSS 的伤害加成。
        if (event.getSource().getEntity() instanceof LivingEntity attacker
                && attacker != victim
                && TrinketEffects.isSupportedWearer(attacker)) {
            float boosted = TrinketEffects.onAttack(attacker, victim, event.getAmount());
            if (boosted != event.getAmount()) event.setAmount(boosted);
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
