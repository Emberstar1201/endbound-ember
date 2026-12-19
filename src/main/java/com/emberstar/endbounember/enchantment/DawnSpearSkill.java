package com.emberstar.endbounember.enchantment;

import java.util.function.BooleanSupplier;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class DawnSpearSkill {
    private static final ResourceLocation SPEAR = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "dawn_spear");
    private static final ResourceLocation SPEED = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "dawn_spear_speed");
    private static final String ACTIVE = "EndboundEmberDawnSpearActive";
    private static final String COOLDOWN = "EndboundEmberDawnSpearCooldown";
    private static final String HITS = "EndboundEmberDawnSpearHits";
    private static final ThreadLocal<ChargeHit> CHARGE = new ThreadLocal<>();

    private DawnSpearSkill() {
    }

    public static boolean isSpear(ItemStack stack) {
        return !stack.isEmpty() && SPEAR.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static long time(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }

    public static boolean ready(ServerPlayer player) {
        return player.getPersistentData().getLong(COOLDOWN) <= time(player);
    }

    public static boolean tryCast(ServerPlayer player) {
        if (!isSpear(player.getMainHandItem()) || DawnEnchantment.levelOf(player) <= 0) return false;
        if (!ready(player)) {
            player.displayClientMessage(Component.translatable("endbound_ember.dawn.spear_cooldown",
                    (player.getPersistentData().getLong(COOLDOWN) - time(player) + 19) / 20), true);
            return false;
        }
        if (!DawnEnchantment.consumeRangedEnergy(player)) return false;
        CompoundTag data = player.getPersistentData();
        data.putLong(ACTIVE, time(player) + 120);
        data.putLong(COOLDOWN, time(player) + 400);
        data.remove(HITS);
        updateSpeed(player, true);
        player.serverLevel().sendParticles(ParticleTypes.FLASH, player.getX(), player.getY(0.6), player.getZ(),
                1, 0, 0, 0, 0);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 1.0F, 1.4F);
        player.displayClientMessage(Component.translatable("endbound_ember.dawn.spear_cast"), true);
        return true;
    }

    // 只在 Backport 的动能冲锋调用期间标记，不能用持矛/疾跑状态代替。
    public static boolean charge(LivingEntity user, Entity target, ItemStack stack, BooleanSupplier action) {
        if (!(user instanceof ServerPlayer player) || stack != player.getMainHandItem() || !isSpear(stack)
                || DawnEnchantment.levelOf(stack) <= 0 || player.getPersistentData().getLong(ACTIVE) <= time(player)) {
            return action.getAsBoolean();
        }
        ChargeHit previous = CHARGE.get();
        CHARGE.set(new ChargeHit(player, target));
        try {
            return action.getAsBoolean();
        } finally {
            if (previous == null) CHARGE.remove();
            else CHARGE.set(previous);
        }
    }

    public static double damageMultiplier(DamageSource source, LivingEntity target) {
        ChargeHit hit = CHARGE.get();
        if (hit == null || hit.consumed || !hit.matches(source, target)
                || !DawnEnchantment.canHit(hit.player, target)
                || hit.player.getPersistentData().getCompound(HITS).getBoolean(target.getUUID().toString())) return 1.0D;
        hit.consumed = true;
        return 2.0D;
    }

    @SubscribeEvent
    public static void onDamageApplied(LivingDamageEvent.Post event) {
        ChargeHit hit = CHARGE.get();
        if (hit == null || !hit.consumed || !hit.matches(event.getSource(), event.getEntity()) || event.getNewDamage() <= 0) return;
        CompoundTag data = hit.player.getPersistentData();
        CompoundTag targets = data.getCompound(HITS);
        targets.putBoolean(event.getEntity().getUUID().toString(), true);
        data.put(HITS, targets);
        LivingEntity target = event.getEntity();
        hit.player.serverLevel().sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY(0.5), target.getZ(),
                10, 0.25, 0.4, 0.25, 0.08);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean active = player.isAlive() && player.getPersistentData().getLong(ACTIVE) > time(player);
        boolean wielding = active && isSpear(player.getMainHandItem()) && DawnEnchantment.levelOf(player) > 0;
        updateSpeed(player, wielding);
        if (!active) {
            player.getPersistentData().remove(ACTIVE);
            player.getPersistentData().remove(HITS);
        } else if (wielding && player.tickCount % 4 == 0) {
            player.serverLevel().sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.91F, 0.65F), 1.0F),
                    player.getX(), player.getY(0.5), player.getZ(), 4, 0.25, 0.4, 0.25, 0);
            player.serverLevel().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY(0.5), player.getZ(),
                    1, 0.15, 0.25, 0.15, 0);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        event.getEntity().getPersistentData().putLong(COOLDOWN, event.getOriginal().getPersistentData().getLong(COOLDOWN));
    }

    private static void updateSpeed(ServerPlayer player, boolean active) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        if (active && !speed.hasModifier(SPEED)) {
            speed.addTransientModifier(new AttributeModifier(SPEED, 0.30D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else if (!active && speed.hasModifier(SPEED)) {
            speed.removeModifier(SPEED);
        }
    }

    private static final class ChargeHit {
        private final ServerPlayer player;
        private final Entity target;
        private boolean consumed;

        private ChargeHit(ServerPlayer player, Entity target) {
            this.player = player;
            this.target = target;
        }

        private boolean matches(DamageSource source, Entity target) {
            return this.target == target && source.getEntity() == player && source.getDirectEntity() == player
                    && source.is(DamageTypes.PLAYER_ATTACK);
        }
    }
}
