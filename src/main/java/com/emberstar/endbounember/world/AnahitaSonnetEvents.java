package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.AnahitaSonnet;
import com.emberstar.endbounember.entity.AnahitaSonnetState;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/**
 * 十四行诗中作用在挑战者身上的防御与使用类效果。
 * <p>攻击向效果在圣女自身的伤害计算里处理，避免双份修正。</p>
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class AnahitaSonnetEvents {
    private AnahitaSonnetEvents() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncomingDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Anahita boss = AnahitaSonnet.bossOf(player);
        if (boss == null) return;
        AnahitaSonnetState sonnet = boss.sonnet();
        DamageSource source = event.getSource();
        float damage = event.getNewDamage();
        if (sonnet.has(3) && source.is(DamageTypeTags.IS_PROJECTILE)) {
            // III 及时的应答：投射物减伤，并给 2 秒移速
            damage *= 0.85F;
            sonnet.triggerAnswer();
        }
        if (sonnet.has(4) && source.is(DamageTypeTags.IS_PROJECTILE) && sonnet.consumeLayer()) {
            // IV 有主的诗行：消耗一层，单次投射物伤害减免 60%
            damage *= 0.40F;
        }
        if (sonnet.has(7) && source.is(DamageTypes.FALL)) {
            damage *= 0.60F;
        }
        if (sonnet.has(9) && sonnet.ambushDefenseTicks() > 0) {
            damage *= 0.90F;
        }
        if (sonnet.has(12) && (source.is(DamageTypes.LIGHTNING_BOLT)
                || source.is(DamageTypeTags.IS_EXPLOSION))) {
            damage *= 0.70F;
        }
        event.setNewDamage(damage);
    }

    @SubscribeEvent
    public static void onUseStart(LivingEntityUseItemEvent.Start event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Anahita boss = AnahitaSonnet.bossOf(player);
        if (boss == null || !boss.sonnet().has(6)) return;
        ItemStack stack = event.getItem();
        // 只作用于食物与药水，避免影响拉弓、举盾等动作。
        if (!stack.has(DataComponents.FOOD) && stack.getUseAnimation() != UseAnim.DRINK) return;
        // VI 不中断的句子：食物与药水使用速度 +20%
        event.setDuration(Math.max(1, Math.round(event.getDuration() / 1.2F)));
    }
}
