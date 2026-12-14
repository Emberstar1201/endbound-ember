package com.emberstar.endbounember.item;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.FriendlyMobs;
import com.emberstar.endbounember.enchantment.DawnEnchantment;
import com.emberstar.endbounember.enchantment.FreeWillEnchantments;
import com.emberstar.endbounember.entity.DawnSwordQiEntity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import org.joml.Vector3f;

/**
 * 普通人权剑的格挡反击「人的尊严」。
 *
 * <p>举剑格挡成功时积累「意志」，每层提升近战伤害，五秒后衰减；在完美格挡窗口内挡下攻击会立刻
 * 向正前方挥出扇形白火剑气，伤害按被挡下的伤害放大，并直接叠满层数。</p>
 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class FreeWillParry {
    /** 意志最大层数。 */
    public static final int MAX_STACKS = 3;
    /** 层数保持时间：5 秒。 */
    private static final int STACK_TICKS = 100;
    /** 每层提升的近战伤害比例。 */
    private static final double DAMAGE_PER_STACK = 0.15D;
    /** 反击扇形的半径（格）。 */
    private static final double COUNTER_RANGE = 6.0D;
    /** 扇形为左右各 60°，即 120° 张角。 */
    private static final double COUNTER_HALF_ANGLE_COS = 0.5D;
    /** 反击伤害相对于被格挡伤害的倍率。 */
    private static final double COUNTER_MULTIPLIER = 2.5D;
    private static final int COUNTER_CRESCENTS = 3;

    private static final String STACK_TAG = "EndboundEmberPoiseStacks";
    private static final String UNTIL_TAG = "EndboundEmberPoiseUntil";
    private static final Vector3f QI_COLOR = new Vector3f(0.988F, 0.965F, 0.973F);

    private FreeWillParry() {
    }

    /** 只有主手握着未强化的普通人权剑时才启用这套机制。 */
    private static boolean wielding(Player player) {
        ItemStack stack = player.getMainHandItem();
        return stack.getItem() instanceof SwordOfTheFreeWillItem sword && !sword.isEnhanced();
    }

    /** 读取当前有效层数，过期即清零。 */
    private static int stacks(ServerPlayer player) {
        var data = player.getPersistentData();
        if (data.getLong(UNTIL_TAG) <= player.level().getGameTime()) {
            data.remove(STACK_TAG);
            data.remove(UNTIL_TAG);
            return 0;
        }
        return data.getInt(STACK_TAG);
    }

    /**
     * 由剑格挡在成功减伤后调用。
     *
     * @param blockedDamage 本次被挡下的伤害量
     * @param perfect       是否处于完美格挡窗口内
     */
    public static void onBlocked(ServerPlayer player, float blockedDamage, boolean perfect) {
        if (!wielding(player)) return;
        var data = player.getPersistentData();
        int next = perfect ? MAX_STACKS : Math.min(MAX_STACKS, stacks(player) + 1);
        data.putInt(STACK_TAG, next);
        data.putLong(UNTIL_TAG, player.level().getGameTime() + STACK_TICKS);
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    player.getX(), player.getY() + 1.0D, player.getZ(),
                    4 + next * 2, 0.35D, 0.6D, 0.35D, 0.01D);
        }
        player.displayClientMessage(
                Component.translatable("endbound_ember.free_will.poise", next, MAX_STACKS), true);
        if (perfect && blockedDamage > 0.0F) counter(player, blockedDamage);
    }

    /** 完美格挡反击：正前方 120° 扇形内全部命中，并挥出三道白火剑气。 */
    private static void counter(ServerPlayer player, float blockedDamage) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        float damage = (float) (blockedDamage * COUNTER_MULTIPLIER);
        DamageSource source = level.damageSources().source(FreeWillEnchantments.FREE_WILL_LIGHT, player);

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(COUNTER_RANGE),
                candidate -> candidate != player && candidate.isAlive()
                        && !FriendlyMobs.isProtected(candidate) && DawnEnchantment.canHit(player, candidate))) {
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(eye);
            double distance = toTarget.length();
            if (distance > COUNTER_RANGE) continue;
            if (distance > 1.0E-3D && look.dot(toTarget.normalize()) < COUNTER_HALF_ANGLE_COS) continue;
            target.invulnerableTime = 0;
            target.hurt(source, damage);
        }

        // 三道月牙剑气贴合扇形张角，作为反击的视觉轮廓
        double step = 120.0D / (COUNTER_CRESCENTS + 1);
        for (int i = 0; i < COUNTER_CRESCENTS; i++) {
            double degrees = -60.0D + step * (i + 1);
            Vec3 direction = look.yRot((float) Math.toRadians(degrees));
            DawnSwordQiEntity qi = new DawnSwordQiEntity(level, player, eye, direction, COUNTER_RANGE);
            qi.setSoulFire(true);
            level.addFreshEntity(qi);
        }

        level.sendParticles(new DustParticleOptions(QI_COLOR, 1.2F),
                eye.x + look.x, eye.y + look.y, eye.z + look.z, 24, 0.6D, 0.6D, 0.6D, 0.02D);
        level.playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE.value(),
                SoundSource.PLAYERS, 1.0F, 1.25F);
        level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK,
                SoundSource.PLAYERS, 1.0F, 0.7F);
    }

    /** 意志层数提升近战伤害；剑气与飞剑等追加伤害不走这里。 */
    @SubscribeEvent
    public static void onMeleeDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide) return;
        DamageSource source = event.getSource();
        if (!source.is(DamageTypes.PLAYER_ATTACK)) return;
        if (!(source.getEntity() instanceof ServerPlayer player) || source.getDirectEntity() != player) return;
        int stacks = stacks(player);
        if (stacks <= 0) return;
        event.setNewDamage((float) (event.getNewDamage() * (1.0D + DAMAGE_PER_STACK * stacks)));
    }

    /** 死亡时清空层数，避免复活后残留短暂增伤。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var data = player.getPersistentData();
        data.remove(STACK_TAG);
        data.remove(UNTIL_TAG);
    }
}
