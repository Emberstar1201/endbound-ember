package com.emberstar.endbounember.item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.network.chat.Component;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.CuriosCompat;
import com.emberstar.endbounember.compat.TrinketEffects;
import com.emberstar.endbounember.entity.DrownedGirl;
import com.emberstar.endbounember.entity.HumanGirl;
import com.emberstar.endbounember.entity.ModEntities;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.world.ModAdvancements;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

public class LifeStarItem extends Item {
    private static final String BLOOM_COOLDOWN = "EndboundEmberLifeStarBloomCooldown";
    private static final String REVIVAL_COOLDOWN = "EndboundEmberLifeStarRevivalCooldown";
    private static final long BLOOM_COOLDOWN_TICKS = 3600L;
    private static final long REVIVAL_COOLDOWN_TICKS = 12000L;
    private static final int STAGE1_MIN_TICKS = 400;
    private static final int STAGE1_RANDOM_TICKS = 400;
    private static final int STAGE2_TICKS = 100;
    /** 治愈过程结束后的使用冷却，避免立刻再次右键触发同一段流程。 */
    private static final int USE_COOLDOWN_TICKS = 2400;
    private static final String HEALING_UNTIL = "EndboundEmberHealingUntil";
    private static final String HEALING_MULTIPLIER = "EndboundEmberHealingMultiplier";
    private static final Map<UUID, Long> HEALING = new HashMap<>();
    private final int multiplier;

    public LifeStarItem(Properties properties) {
        this(properties, 1);
    }

    public LifeStarItem(Properties properties, int multiplier) {
        super(properties);
        this.multiplier = multiplier;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack))
                .withStyle(style -> style.withColor(0x9EE5A2));
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof ZombieGirl) || target instanceof HumanGirl) return InteractionResult.PASS;
        // 客户端直接返回 SUCCESS：让原版把这次右键判定为已使用物品，
        // 否则会继续按左键逻辑攻击少女、或转而打开少女的背包界面。
        if (player.level().isClientSide) return InteractionResult.SUCCESS;
        // 右键实体的交互路径不经过原版物品冷却检查，必须在这里自行拦截，
        // 否则治愈流程结束后仍能立刻治愈另一只少女。
        if (player.getCooldowns().isOnCooldown(EndboundEmber.LIFE_STAR.get())
                || player.getCooldowns().isOnCooldown(EndboundEmber.ENHANCED_LIFE_STAR.get())) {
            return InteractionResult.SUCCESS;
        }
        int duration = beginHealing(target, multiplier);
        if (duration > 0 && !player.getAbilities().instabuild) {
            player.getCooldowns().addCooldown(EndboundEmber.LIFE_STAR.get(), duration + USE_COOLDOWN_TICKS);
            player.getCooldowns().addCooldown(EndboundEmber.ENHANCED_LIFE_STAR.get(), duration + USE_COOLDOWN_TICKS);
        }
        return InteractionResult.SUCCESS;
    }

    public static int beginHealing(LivingEntity target) {
        return beginHealing(target, 1);
    }

    public static int beginHealing(LivingEntity target, int multiplier) {
        if (!(target.level() instanceof ServerLevel) || !target.isAlive()
                || !(target instanceof ZombieGirl) || target instanceof HumanGirl) {
            return 0;
        }
        var data = target.getPersistentData();
        long now = target.level().getGameTime();
        Long previousUntil = HEALING.get(target.getUUID());
        if (previousUntil == null && data.contains(HEALING_UNTIL)) {
            previousUntil = data.getLong(HEALING_UNTIL);
        }
        int duration;
        if (previousUntil != null) {
            int previousMultiplier = Math.max(1, data.getInt(HEALING_MULTIPLIER));
            if (multiplier <= previousMultiplier || previousUntil <= now) return 0;
            duration = (int) (((previousUntil - now) * previousMultiplier + multiplier - 1) / multiplier);
        } else {
            int normalDuration = STAGE1_MIN_TICKS
                    + target.getRandom().nextInt(STAGE1_RANDOM_TICKS + 1) + STAGE2_TICKS;
            duration = (normalDuration + multiplier - 1) / multiplier;
        }
        long until = now + duration;
        HEALING.put(target.getUUID(), until);
        data.putLong(HEALING_UNTIL, until);
        data.putInt(HEALING_MULTIPLIER, multiplier);
        if (previousUntil == null) {
            target.level().playSound(null, target.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CURE,
                    target.getSoundSource(), 1.0F, 1.0F);
        }
        return duration;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<net.minecraft.network.chat.Component> tooltip,
            net.minecraft.world.item.TooltipFlag flag) {
        String key = "item.endbound_ember." + (multiplier > 1 ? "enhanced_life_star" : "life_star");
        tooltip.add(Component.translatable(key + ".condition").withStyle(style -> style.withColor(0x9EE5A2)));
        tooltip.add(Component.translatable(key + ".breath").withStyle(style -> style.withColor(0x9EE5A2)));
        tooltip.add(Component.translatable(key + ".morning_dew").withStyle(style -> style.withColor(0x9EE5A2)));
        tooltip.add(Component.translatable(key + ".revival").withStyle(style -> style.withColor(0x9EE5A2)));
        tooltip.add(Component.translatable(key + ".camellia").withStyle(style -> style.withColor(0x9EE5A2)));
        tooltip.add(Component.translatable(key + ".rain_dew").withStyle(style -> style.withColor(0x9EE5A2)));
    }

    /** 玩家手持 / 副手 / Curios 的原有佩戴规则，供生命环生命加成切换时复用。 */
    public static boolean isEquipped(Player player) {
        return effectMultiplier(player) > 0;
    }

    public static int effectMultiplier(LivingEntity wearer) {
        if (hasItem(wearer, EndboundEmber.ENHANCED_LIFE_STAR.get())) return 2;
        return hasItem(wearer, EndboundEmber.LIFE_STAR.get()) ? 1 : 0;
    }

    private static boolean hasItem(LivingEntity wearer, Item item) {
        return wearer.getMainHandItem().is(item)
                || wearer.getOffhandItem().is(item)
                || (net.neoforged.fml.ModList.get().isLoaded("curios")
                        && CuriosCompat.isEquipped(wearer, item))
                || (!(wearer instanceof Player) && TrinketEffects.wears(wearer, item));
    }

    @EventBusSubscriber(modid = EndboundEmber.MODID)
    public static class Events {
        @SubscribeEvent
        public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
            Player player = event.getEntity();
            if (player.level().isClientSide) return;
            int multiplier = effectMultiplier(player);
            updateMaxHealth(player, multiplier > 0);
            if (multiplier == 0) return;
            // 生命环接管一档基础回血；强化生命星仅补足剩余一档，避免叠加。
            int regularHealing = multiplier - (StardustWitchHaloEvents.wearingLifeHalo(player) ? 1 : 0);
            if (regularHealing > 0 && player.tickCount % 8 == 0
                    && player.getHealth() < player.getMaxHealth()) player.heal(1.0F * regularHealing);
            player.getFoodData().setExhaustion(0.0F);
            if (player.getHealth() < player.getMaxHealth() * 0.5F
                    && player.getPersistentData().getLong(BLOOM_COOLDOWN) <= player.level().getGameTime()) {
                player.heal(player.getMaxHealth() * 0.33F * multiplier);
                player.getPersistentData().putLong(
                        BLOOM_COOLDOWN,
                        player.level().getGameTime() + BLOOM_COOLDOWN_TICKS);
            }
            if (player.level().isRainingAt(player.blockPosition()) && player.tickCount % 60 == 0) player.heal(1.5F * multiplier);
        }

        @SubscribeEvent
        public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
            if (!(event.getEntity() instanceof TamableAnimal animal)
                    || !animal.isTame()
                    || animal.level().isClientSide
                    || !(animal.getOwner() instanceof Player owner)
                    || !hasLifeStar(owner)
                    || !animal.level().isRainingAt(animal.blockPosition())
                    || animal.tickCount % 60 != 0) {
                return;
            }
            animal.heal(1.5F * effectMultiplier(owner));
        }

        private static boolean hasLifeStar(Player player) {
            return isEquipped(player);
        }

        private static void updateMaxHealth(Player player, boolean active) {
            LifeHaloEvents.updateHealthBonuses(player, active);
        }
        @SubscribeEvent
        public static void onServerTick(ServerTickEvent.Post event) {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                for (Entity entity : level.getAllEntities()) {
                    if (!(entity instanceof ZombieGirl girl) || entity instanceof HumanGirl) continue;
                    Long until = HEALING.get(girl.getUUID());
                    if (until == null) {
                        long savedUntil = girl.getPersistentData().getLong(HEALING_UNTIL);
                        if (savedUntil <= 0L) continue;
                        until = savedUntil;
                        HEALING.put(girl.getUUID(), until);
                    }
                    long remaining = until - level.getGameTime();
                    if (remaining <= 0L) {
                        HEALING.remove(girl.getUUID());
                        girl.getPersistentData().remove(HEALING_UNTIL);
                        girl.getPersistentData().remove(HEALING_MULTIPLIER);
                        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, girl.getX(), girl.getY(0.5D), girl.getZ(),
                                1, 0.0D, 0.0D, 0.0D, 0.0D);
                        level.sendParticles(ParticleTypes.LARGE_SMOKE, girl.getX(), girl.getY(0.5D), girl.getZ(),
                                60, 0.6D, 0.9D, 0.6D, 0.01D);
                        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, girl.getX(), girl.getY(0.5D), girl.getZ(),
                                24, 0.5D, 0.8D, 0.5D, 0.0D);
                        level.playSound(null, girl.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED,
                                girl.getSoundSource(), 1.0F, 1.0F);
                        replaceWithHuman(level, girl);
                    } else if (remaining <= STAGE2_TICKS
                            / Math.max(1, girl.getPersistentData().getInt(HEALING_MULTIPLIER))) {
                        if (girl.tickCount % 3 == 0) {
                            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, girl.getRandomX(1.0D), girl.getRandomY(), girl.getRandomZ(1.0D),
                                    4, 0.3D, 0.5D, 0.3D, 0.0D);
                        }
                        if (girl.tickCount % 10 == 0) {
                            level.sendParticles(ParticleTypes.INSTANT_EFFECT, girl.getX(), girl.getY(0.5D), girl.getZ(),
                                    2, 0.4D, 0.6D, 0.4D, 0.0D);
                        }
                    } else if (girl.tickCount % 20 == 0) {
                        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, girl.getRandomX(1.0D), girl.getRandomY(), girl.getRandomZ(1.0D),
                                3, 0.3D, 0.5D, 0.3D, 0.0D);
                    }
                }
            }
        }

        @SubscribeEvent
        public static void onLivingDamage(LivingIncomingDamageEvent event) {
            if (event.getEntity() instanceof HumanGirl human
                    && !human.level().isClientSide
                    && event.getSource().getEntity() instanceof LivingEntity attacker
                    && attacker.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD)
                    && human.getHealth() - event.getAmount() <= human.getMaxHealth() * 0.5F) {
                replaceWithUndead((ServerLevel) human.level(), human);
                return;
            }

            if (!(event.getEntity() instanceof Player player)
                    || player.level().isClientSide
                    || !hasLifeStar(player)) {
                return;
            }

            float amount = event.getAmount();
            // 朝露：仅对直接物理攻击（近战）按最大生命值的10%追加伤害
            var source = event.getSource();
            if (source.getEntity() instanceof LivingEntity
                    && source.getDirectEntity() == source.getEntity()) {
                event.setAmount(amount + player.getMaxHealth() * 0.10F);
            }
        }

        /** 回光返照在普通减伤和人权剑星火不灭之后判定，避免提前消耗复活冷却。 */
        @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
        public static void onLethalDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) {
            if (!(event.getEntity() instanceof Player player)
                    || player.level().isClientSide || !hasLifeStar(player)
                    || StardustWitchHaloEvents.wearingStardustHalo(player)
                    || StardustCordBraceletItem.Events.hasBracelet(player)) return;
            float healthDamage = Math.max(0.0F, event.getNewDamage() - player.getAbsorptionAmount());
            long gameTime = player.level().getGameTime();
            if (healthDamage <= 0.0F || healthDamage < player.getHealth()
                    || player.getPersistentData().getLong(REVIVAL_COOLDOWN) > gameTime) return;

            event.setNewDamage(0.0F);
            for (var effect : new java.util.ArrayList<>(player.getActiveEffects())) {
                if (!effect.getEffect().value().isBeneficial()) {
                    player.removeEffect(effect.getEffect());
                }
            }
            player.setHealth(player.getMaxHealth() * 0.75F);
            player.getPersistentData().putLong(REVIVAL_COOLDOWN, gameTime + REVIVAL_COOLDOWN_TICKS);
        }

        private static void replaceWithHuman(ServerLevel level, ZombieGirl old) {
            HumanGirl replacement = ModEntities.HUMAN_GIRL.get().create(level);
            if (replacement == null) return;
            copyCommon(old, replacement);
            replacement.setDrownedSource(old instanceof DrownedGirl);
            replacement.setLifeStarDiarySource(old.diaryVariant());
            old.remove(Entity.RemovalReason.DISCARDED);
            level.addFreshEntity(replacement);
            // 治愈成就「驶向第2次生命」：发给该少女的主人
            Player owner = replacement.getOwnerPlayer();
            if (owner instanceof ServerPlayer serverOwner) {
                ModAdvancements.award(serverOwner, ModAdvancements.SECOND_LIFE);
            }
        }

        private static void replaceWithUndead(ServerLevel level, HumanGirl old) {
            ZombieGirl replacement = (old.isDrownedSource() ? ModEntities.DROWNED_GIRL.get() : ModEntities.ZOMBIE_GIRL.get()).create(level);
            if (replacement == null) return;
            copyCommon(old, replacement);
            old.remove(Entity.RemovalReason.DISCARDED);
            level.addFreshEntity(replacement);
        }

        private static void copyCommon(ZombieGirl old, ZombieGirl replacement) {
            replacement.moveTo(old.getX(), old.getY(), old.getZ(), old.getYRot(), old.getXRot());
            replacement.setBaby(old.isBaby());
            replacement.setUUID(old.getUUID());
            replacement.setOwnerUUID(old.getOwnerUUID());
            replacement.setSkinVariant(old.getSkinVariant());
            // 保留随机化后的最大生命值，避免治愈/感染转换后血量上限回落
            var oldMaxHealth = old.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            var newMaxHealth = replacement.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            if (oldMaxHealth != null && newMaxHealth != null) {
                newMaxHealth.setBaseValue(oldMaxHealth.getBaseValue());
            }
            replacement.getPersistentData().putBoolean(ZombieGirl.HEALTH_ROLLED_TAG, true);
            replacement.setHealth(Math.min(old.getHealth(), replacement.getMaxHealth()));
            replacement.setPersistenceRequired();
            for (EquipmentSlot slot : EquipmentSlot.values()) replacement.setItemSlot(slot, old.getItemBySlot(slot).copy());
            for (int i = 0; i < old.getCompanionInventorySize(); i++) replacement.setCompanionStack(i, old.getCompanionStack(i).copy());
        }
    }
}
