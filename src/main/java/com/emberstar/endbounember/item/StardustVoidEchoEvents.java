package com.emberstar.endbounember.item;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.enchantment.FreeWillEnchantments;
import com.emberstar.endbounember.mixin.LivingEntityDamageAccessor;
import com.emberstar.endbounember.world.StardustHaloSkills;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** 星尘光环的常驻输出被动：有效攻击额外追加 10% 虚空伤害。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class StardustVoidEchoEvents {
    private static final float EXTRA_DAMAGE_RATIO = 0.10F;
    private static final ThreadLocal<Boolean> APPLYING_ECHO = ThreadLocal.withInitial(() -> false);

    private StardustVoidEchoEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterEffectiveHit(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        if (target.level().isClientSide || !target.isAlive() || APPLYING_ECHO.get()
                || !(source.getEntity() instanceof LivingEntity attacker) || attacker == target
                || !StardustWitchHaloEvents.wearingStardustHalo(attacker)) return;
        if (source.is(FreeWillEnchantments.VOID_SPARK) || source.is(StardustHaloSkills.VOID_DAMAGE_TYPE)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.GENERIC_KILL)
                || source.is(DamageTypes.THORNS)) return;

        float effectiveDamage = event.getNewDamage() + event.getReduction(Reduction.ABSORPTION);
        if (!(effectiveDamage > 0.0F) || !Float.isFinite(effectiveDamage)) return;
        // 从最终有效伤害还原原版减伤前的部分，保留攻击方在伤害事件里的增伤。
        // 不加回盾牌格挡与原版受伤冷却挡下的部分，它们不属于本次有效命中。
        float baseDamage = effectiveDamage + event.getReduction(Reduction.ARMOR)
                + event.getReduction(Reduction.ENCHANTMENTS) + event.getReduction(Reduction.MOB_EFFECTS)
                + event.getReduction(Reduction.INNATE_RESISTANCE);
        float extra = baseDamage * EXTRA_DAMAGE_RATIO;
        if (!(extra > 0.0F) || !Float.isFinite(extra)) return;

        LivingEntityDamageAccessor accessor = (LivingEntityDamageAccessor) target;
        float lastHurt = accessor.endboundEmber$getLastHurt();
        int invulnerableTime = target.invulnerableTime;
        APPLYING_ECHO.set(true);
        try {
            // 现有虚空火花类型绕过护甲、保护、抗性与受伤冷却，并已被各附伤处理器排除。
            target.hurt(target.level().damageSources().source(FreeWillEnchantments.VOID_SPARK, attacker), extra);
        } finally {
            accessor.endboundEmber$setLastHurt(lastHurt);
            target.invulnerableTime = invulnerableTime;
            APPLYING_ECHO.remove();
        }
    }
}
