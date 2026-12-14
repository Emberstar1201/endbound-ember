package com.emberstar.endbounember.enchantment;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.DawnArrowEntity;
import com.emberstar.endbounember.item.DawnBreakBowItem;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Player-only scatter skill. Vanilla arrows carry a persistent marker, so reloads cannot split them again. */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class DawnRangedSkill {
    public static final ResourceKey<DamageType> AOE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "dawn_scatter"));
    private static final String CHILD = "EndboundEmberDawnScatter";
    private static final String PROCESSED = "EndboundEmberDawnShotProcessed";
    private static final String UNTIL = "EndboundEmberDawnScatterUntil";
    private static final String EXPIRES = "EndboundEmberDawnScatterExpires";
    private static final String DAWN_ARROW = "EndboundEmberDawnScatterSpecialArrow";
    private static final String LAUNCH = "EndboundEmberDawnLaunch";
    private DawnRangedSkill() {}

    public static boolean isRanged(ItemStack stack) {
        return stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem;
    }

    public static boolean eligible(ItemStack stack) {
        return isRanged(stack) && (stack.getItem() instanceof DawnBreakBowItem || DawnEnchantment.levelOf(stack) > 0);
    }

    public static boolean isChild(AbstractArrow arrow) {
        return arrow.getPersistentData().getBoolean(CHILD);
    }

    // LOWEST runs after Cloud Bow acceleration and records the final launch velocity.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractArrow arrow)
                || isChild(arrow) || arrow.tickCount != 0 || arrow.getPersistentData().getBoolean(PROCESSED)
                || !(arrow.getOwner() instanceof ServerPlayer player)) return;
        ItemStack weapon = arrow.getWeaponItem();
        if (weapon == null || !eligible(weapon)) return;
        arrow.getPersistentData().putBoolean(PROCESSED, true);
        // 普通原箭也记录发射点和成长快照，不依赖散射蓄能是否成功。
        var launch = new net.minecraft.nbt.CompoundTag();
        launch.putDouble("X", arrow.getX());
        launch.putDouble("Y", arrow.getY());
        launch.putDouble("Z", arrow.getZ());
        launch.putInt("Growth", DawnEnchantment.levelOf(weapon));
        arrow.getPersistentData().put(LAUNCH, launch);
        long now = player.level().getGameTime();
        if (player.getPersistentData().getLong(UNTIL) <= now) {
            if (!DawnEnchantment.consumeRangedEnergy(player)) return;
            player.getPersistentData().putLong(UNTIL, now + 6000L);
        }
        Vec3 velocity = arrow.getDeltaMovement();
        for (int degrees : new int[]{-20, -10, 10, 20}) {
            // No weapon in the constructor: do not rerun projectile-spawn enchantments.
            Arrow child = new Arrow(player.level(), player, new ItemStack(Items.ARROW), null);
            child.setPos(arrow.position());
            child.setDeltaMovement(velocity.yRot(degrees * Mth.DEG_TO_RAD));
            child.setBaseDamage(arrow.getBaseDamage());
            child.setCritArrow(arrow.isCritArrow());
            child.pickup = AbstractArrow.Pickup.DISALLOWED;
            child.getPersistentData().putBoolean(CHILD, true);
            child.getPersistentData().putBoolean(DAWN_ARROW, arrow instanceof DawnArrowEntity);
            child.getPersistentData().putLong(EXPIRES, now + 200L);
            // Save the actual firing snapshot independently of the mutable hands.
            child.getPersistentData().put("DawnWeapon", weapon.save(player.registryAccess()));
            player.level().addFreshEntity(child);
        }
    }

    static boolean hasDistancePassive(AbstractArrow arrow, LivingEntity target) {
        if (isChild(arrow) || !arrow.getPersistentData().contains(LAUNCH)) return false;
        var launch = arrow.getPersistentData().getCompound(LAUNCH);
        return launch.getInt("Growth") >= DawnEnchantment.PASSIVE_LEVEL
                && target.distanceToSqr(new Vec3(launch.getDouble("X"), launch.getDouble("Y"), launch.getDouble("Z"))) >= 225.0D;
    }

    public static ItemStack weapon(AbstractArrow arrow) {
        if (isChild(arrow)) return ItemStack.parse(arrow.registryAccess(), arrow.getPersistentData().getCompound("DawnWeapon"))
                .orElse(ItemStack.EMPTY);
        ItemStack weapon = arrow.getWeaponItem();
        return weapon == null ? ItemStack.EMPTY : weapon;
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof AbstractArrow arrow && !arrow.level().isClientSide && isChild(arrow)
                && arrow.level().getGameTime() >= arrow.getPersistentData().getLong(EXPIRES)) arrow.discard();
    }

    // Cancel before Explosive Arrow: a child does AOE only, never direct damage plus AOE.
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow) || !isChild(arrow)
                || !(arrow.level() instanceof ServerLevel level) || event.getRayTraceResult().getType() == HitResult.Type.MISS) return;
        event.setCanceled(true);
        if (arrow.isRemoved() || arrow.getPersistentData().getBoolean("DawnScatterSpent")) return;
        arrow.getPersistentData().putBoolean("DawnScatterSpent", true);
        if (arrow.getOwner() instanceof ServerPlayer player) {
            Vec3 pos = event.getRayTraceResult().getLocation();
            ItemStack weapon = weapon(arrow);
            var source = new net.minecraft.world.damagesource.DamageSource(
                    level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(AOE), arrow, player) {
                @Override
                public ItemStack getWeaponItem() { return weapon; }
            };
            double base = Mth.ceil(Mth.clamp(arrow.getDeltaMovement().length() * arrow.getBaseDamage(), 0, Integer.MAX_VALUE));
            // 只强化散射子箭的范围伤害，等级取自发射快照，不看命中时的手持物。
            float skillMultiplier = (float) (0.5D * DawnEnchantment.skillExpansionMultiplier(weapon));
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(3),
                    e -> DawnEnchantment.canHit(player, e) && e.distanceToSqr(pos) <= 9)) {
                float damage = EnchantmentHelper.modifyDamage(level, weapon, target, source, (float) base);
                if (arrow.isCritArrow()) damage += arrow.getRandom().nextInt(Math.max(1, (int) Math.min(Integer.MAX_VALUE, damage / 2 + 2)));
                if (arrow.getPersistentData().getBoolean(DAWN_ARROW)) damage *= DawnArrowEntity.targetMultiplier(target);
                target.hurt(source, damage * skillMultiplier);
            }
            level.sendParticles(ParticleTypes.FLASH, pos.x, pos.y, pos.z, 1, 0, 0, 0, 0);
            level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 20, 1, 1, 1, 0.05);
        }
        arrow.discard();
    }
}
