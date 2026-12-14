package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.DamageNumberPayload;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 服务端监听伤害事件，最终生效后广播给附近客户端用于飘字显示。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class HurtNumberEvents {
    private HurtNumberEvents() {
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        float damage = event.getNewDamage();
        if (damage <= 0F) return;

        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;

        int flags = classify(target, damage, event.getSource());

        PacketDistributor.sendToPlayersTrackingEntity(target,
                new DamageNumberPayload(target.getId(), damage, flags));
    }

    private static int classify(LivingEntity target, float damage, DamageSource source) {
        // 自然掉血类：窒息 / 火焰 / 跌落 / 中毒 / 雷击 / 饿死 / 墙撞 / 魔法
        if (source.is(DamageTypes.FALL)
                || source.is(DamageTypes.DROWN)
                || source.is(DamageTypes.IN_FIRE)
                || source.is(DamageTypes.ON_FIRE)
                || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.HOT_FLOOR)
                || source.is(DamageTypes.LIGHTNING_BOLT)
                || source.is(DamageTypes.FREEZE)
                || source.is(DamageTypes.SWEET_BERRY_BUSH)
                || source.is(DamageTypes.WITHER)
                || source.is(DamageTypes.STARVE)
                || source.is(DamageTypes.FLY_INTO_WALL)
                || source.is(DamageTypes.MAGIC)) {
            return DamageNumberPayload.FLAG_ENVIRONMENT;
        }

        // 箭矢暴击检测（只有 AbstractArrow 才有 isCritArrow）
        if (source.getEntity() instanceof Projectile projectile) {
            if (projectile instanceof AbstractArrow arrow && arrow.isCritArrow()) {
                return DamageNumberPayload.FLAG_CRIT;
            }
        }

        // 实体攻击：通过最终伤害 vs 基础攻击强度粗估暴击
        if (source.getEntity() instanceof LivingEntity attacker) {
            var attackAttr = attacker.getAttribute(Attributes.ATTACK_DAMAGE);
            if (attackAttr != null && damage > attackAttr.getValue() * 1.6F) {
                return DamageNumberPayload.FLAG_CRIT;
            }
        }

        return 0;
    }
}
