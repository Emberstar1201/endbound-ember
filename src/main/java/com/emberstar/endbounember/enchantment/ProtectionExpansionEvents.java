package com.emberstar.endbounember.enchantment;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class ProtectionExpansionEvents {
    private static final String PROTECTION_CD = "endboundember:protection_expansion_cd";
    private static final String FIRE_CD = "endboundember:fire_expansion_cd";
    private static final String REFLECTOR = "endboundember:protection_reflector";
    private static final String REFLECT_UNTIL = "endboundember:protection_reflect_until";
    private static final ResourceLocation ABSORPTION_CAP =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "protection_expansion_absorption");
    private static final int COOLDOWN = 200;

    private ProtectionExpansionEvents() {
    }

    private static int level(LivingEntity entity, ProtectionExpansion.Type type) {
        return Math.clamp(ProtectionExpansion.equippedLevel(entity, type), 0, 5);
    }

    private static boolean ready(LivingEntity entity, String key) {
        CompoundTag data = entity.getPersistentData();
        return !data.contains(key) || entity.level().getGameTime() >= data.getLong(key);
    }

    @SubscribeEvent
    public static void afterDamage(LivingDamageEvent.Post event) {
        LivingEntity entity = event.getEntity();
        // 只有实际扣血且仍存活才奖励；完全被护盾/吸收抵消不刷新被动。
        if (entity.level().isClientSide || !entity.isAlive() || event.getNewDamage() <= 0) return;
        int protection = level(entity, ProtectionExpansion.Type.PROTECTION);
        if (protection > 0 && ready(entity, PROTECTION_CD)) {
            grantAbsorption(entity, 2 * protection);
            entity.getPersistentData().putLong(PROTECTION_CD, entity.level().getGameTime() + COOLDOWN);
        }
        if (event.getSource().is(DamageTypeTags.IS_FALL)) {
            int fall = level(entity, ProtectionExpansion.Type.FALL);
            if (fall > 0) entity.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40 * fall));
        }
    }

    private static void grantAbsorption(LivingEntity entity, int target) {
        float amount = Math.max(entity.getAbsorptionAmount(), target);
        AttributeInstance cap = entity.getAttribute(Attributes.MAX_ABSORPTION);
        if (cap == null) return;
        AttributeModifier previous = cap.getModifier(ABSORPTION_CAP);
        if (previous == null || previous.amount() < target) {
            cap.removeModifier(ABSORPTION_CAP);
            // 随实体保存上限，避免重载时已获得的吸收被夹掉；耗尽后仅移除此独立修饰符。
            // 不使用药水，既不多给 2L 以上吸收，也不改变其他来源的吸收效果及持续时间。
            cap.addPermanentModifier(new AttributeModifier(ABSORPTION_CAP,
                    target, AttributeModifier.Operation.ADD_VALUE));
        }
        entity.setAbsorptionAmount(amount);
    }

    @SubscribeEvent
    public static void cleanAbsorptionCap(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide
                || entity.getAbsorptionAmount() > 0) return;
        AttributeInstance cap = entity.getAttribute(Attributes.MAX_ABSORPTION);
        if (cap != null && cap.getModifier(ABSORPTION_CAP) != null) cap.removeModifier(ABSORPTION_CAP);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void incomingFire(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (event.isCanceled() || entity.level().isClientSide || event.getAmount() <= 0
                || !event.getSource().is(DamageTypeTags.IS_FIRE) || !ready(entity, FIRE_CD)) return;
        int fire = level(entity, ProtectionExpansion.Type.FIRE);
        if (fire == 0) return;
        entity.clearFire();
        entity.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 40 * fire));
        entity.getPersistentData().putLong(FIRE_CD, entity.level().getGameTime() + COOLDOWN);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void explosionKnockback(ExplosionKnockbackEvent event) {
        if (!(event.getAffectedEntity() instanceof LivingEntity entity) || entity.level().isClientSide) return;
        int blast = level(entity, ProtectionExpansion.Type.BLAST);
        // 专用事件只修改本次爆炸的增量，原减伤、已有速度和其他击退完全不动。
        if (blast > 0) event.setKnockbackVelocity(event.getKnockbackVelocity().scale((5 - blast) / 5.0));
    }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = false)
    public static void reflectProjectile(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (event.isCanceled() || projectile.isRemoved() || !(projectile.level() instanceof ServerLevel level)
                || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity defender) || !defender.isAlive()
                || !safeToReflect(projectile)) return;
        CompoundTag data = projectile.getPersistentData();
        // setOwner 不会重置原版 leftOwner；显式忽略反射者，防止贴身再次碰撞伤害或反复掷骰。
        if (data.hasUUID(REFLECTOR) && data.getUUID(REFLECTOR).equals(defender.getUUID())
                && (projectile.getOwner() == defender || level.getGameTime() < data.getLong(REFLECT_UNTIL))) {
            event.setCanceled(true);
            return;
        }
        if (projectile.getOwner() == defender || level.getGameTime() < data.getLong(REFLECT_UNTIL)) return;
        int protection = level(defender, ProtectionExpansion.Type.PROJECTILE);
        Vec3 velocity = projectile.getDeltaMovement();
        if (protection == 0 || velocity.lengthSqr() < 1.0E-6
                || defender.getRandom().nextFloat() >= 0.1F * protection) return;

        // 白名单内原版弹射物在事件取消后会重新读取速度，保留实体、载荷和穿透等状态。
        // 不采用原版 REVERSE（它会减半速度并随机转角），严格按原速度反向。
        AbstractArrow.Pickup pickup = projectile instanceof AbstractArrow arrow ? arrow.pickup : null;
        projectile.deflect((p, entity, random) -> {
            p.setDeltaMovement(velocity.scale(-1));
            p.setYRot(p.getYRot() + 180);
            p.yRotO = p.getYRot();
            p.setXRot(-p.getXRot());
            p.xRotO = p.getXRot();
            p.hasImpulse = true;
        }, defender, defender, true);
        // AbstractArrow.setOwner 会把不可拾取箭改为可拾取，恢复原拾取规则以免刷箭。
        if (projectile instanceof AbstractArrow arrow) arrow.pickup = pickup;
        data.putUUID(REFLECTOR, defender.getUUID());
        data.putLong(REFLECT_UNTIL, level.getGameTime() + 5);
        event.setCanceled(true);
        projectile.hurtMarked = true;
        level.getChunkSource().broadcast(projectile, new ClientboundSetEntityMotionPacket(projectile));
    }

    private static boolean safeToReflect(Projectile projectile) {
        // 仅处理已核实碰撞流程的原版类型；不删除或猜测处理模组弹射物、药水、烟花、潜影弹等。
        EntityType<?> type = projectile.getType();
        return type == EntityType.ARROW || type == EntityType.SPECTRAL_ARROW || type == EntityType.TRIDENT
                || type == EntityType.FIREBALL || type == EntityType.SMALL_FIREBALL;
    }
}
