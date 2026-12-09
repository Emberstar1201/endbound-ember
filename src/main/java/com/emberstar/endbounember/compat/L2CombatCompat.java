package com.emberstar.endbounember.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.enchantment.DawnEnchantment;
import com.emberstar.endbounember.enchantment.DawnRangedSkill;
import com.emberstar.endbounember.enchantment.FreeWillEnchantments;
import com.emberstar.endbounember.entity.DawnArrowEntity;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.item.AnahitaFirstlightLiddellItem;
import com.emberstar.endbounember.item.DawnAmuletItem;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;
import com.emberstar.endbounember.item.SwordOfTheFreeWillItem;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** 签名不引用 L2 类：未安装 L2Hostility 时事件订阅者仍可加载。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class L2CombatCompat {
    private L2CombatCompat() {}

    public static boolean wearsDawnArmor(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).is(EndboundEmber.DAWN_HELMET.get())
                || entity.getItemBySlot(EquipmentSlot.CHEST).is(EndboundEmber.DAWN_CHESTPLATE.get())
                || entity.getItemBySlot(EquipmentSlot.LEGS).is(EndboundEmber.DAWN_LEGGINGS.get())
                || entity.getItemBySlot(EquipmentSlot.FEET).is(EndboundEmber.DAWN_BOOTS.get());
    }

    private static boolean protectedAttacker(LivingEntity attacker) {
        if (StardustWitchHaloEvents.wearingStardustHalo(attacker)
                || StardustWitchHaloEvents.wearingTimeHalo(attacker)
                || StardustWitchHaloEvents.wearingLifeHalo(attacker)) return true;
        if (attacker instanceof Player player) {
            return DawnAmuletItem.isEquipped(player) || AnahitaFirstlightLiddellItem.isEquipped(player);
        }
        return (attacker.getMainHandItem().is(EndboundEmber.DAWN_AMULET.get())
                || attacker.getOffhandItem().is(EndboundEmber.DAWN_AMULET.get())
                || attacker.getMainHandItem().is(EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get())
                || attacker.getOffhandItem().is(EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get())
                || CuriosCompat.isEquipped(attacker, EndboundEmber.DAWN_AMULET.get())
                || CuriosCompat.isEquipped(attacker, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get())
                || TrinketEffects.wears(attacker, EndboundEmber.DAWN_AMULET.get())
                || TrinketEffects.wears(attacker, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get()));
    }

    private static boolean weaponHit(LivingEntity attacker, DamageSource source) {
        if (source.getEntity() != attacker) return false;
        if (source.getDirectEntity() == attacker && source.is(DamageTypeTags.IS_PLAYER_ATTACK))
            return attacker.getMainHandItem().getItem() instanceof SwordOfTheFreeWillItem sword && sword.isEnhanced();
        if (source.getDirectEntity() instanceof DawnArrowEntity arrow) return arrow.isDawnBreakShot();
        return source.getDirectEntity() instanceof AbstractArrow arrow
                && DawnRangedSkill.isChild(arrow)
                && DawnRangedSkill.weapon(arrow).is(EndboundEmber.DAWN_BREAK.get());
    }

    private static int exploitationLevel(LivingEntity attacker, DamageSource source) {
        if (source.is(FreeWillEnchantments.VOID_SPARK) || source.is(FreeWillEnchantments.BLUE_FLAME)
                || source.is(FreeWillEnchantments.FREE_WILL_LIGHT) || source.is(DawnEnchantment.DAMAGE_TYPE)
                || source.is(DawnRangedSkill.AOE)) return 0;
        if (source.getDirectEntity() instanceof AbstractArrow arrow) {
            if (!source.is(DamageTypes.ARROW) || DawnRangedSkill.isChild(arrow)) return 0;
            return FreeWillEnchantments.levelOf(DawnRangedSkill.weapon(arrow), FreeWillEnchantments.LEVEL_EXPLOITATION);
        }
        if (source.getDirectEntity() != attacker || !source.is(DamageTypeTags.IS_PLAYER_ATTACK)) return 0;
        ItemStack weapon = source.getWeaponItem();
        return FreeWillEnchantments.levelOf(weapon != null ? weapon : attacker.getMainHandItem(),
                FreeWillEnchantments.LEVEL_EXPLOITATION);
    }

    @SubscribeEvent
    public static void onEffectiveHit(LivingDamageEvent.Post event) {
        if (!ModList.get().isLoaded("l2hostility") || event.getEntity().level().isClientSide
                || event.getNewDamage() <= 0 || !(event.getEntity() instanceof Mob target)
                || target instanceof ZombieGirl
                || !(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == target) return;
        int level = exploitationLevel(attacker, event.getSource());
        if (level > 0) Access.reduceLevel(target, level);
        if (protectedAttacker(attacker) || wearsDawnArmor(attacker)
                || weaponHit(attacker, event.getSource())) {
            boolean lethal = target.getHealth() <= 0.0F;
            // 致死剥除会先于死亡事件；只为这次伤害保留原始词条资格。
            if (lethal) IlluminationSonnetEvents.beforeLethalTraitRemoval(target, event.getSource());
            Access.removeTraits(target, lethal);
        }
    }

    /** 仅在确认安装 L2 后解析一次；使用其原生 removeTrait 与 syncToClient。 */
    private static final class Access {
        private static final Object MOB;
        private static final Method TYPE, EXISTING, REMOVE, SET, AS_ITEM, SYNC, GET_LEVEL, SET_LEVEL;
        private static final Field TRAITS, TICKING;
        static {
            try {
                Class<?> misc = Class.forName("dev.xkmc.l2hostility.init.registrate.LHMiscs");
                Class<?> cap = Class.forName("dev.xkmc.l2hostility.content.capability.mob.MobTraitCap");
                Class<?> trait = Class.forName("dev.xkmc.l2hostility.content.traits.base.MobTrait");
                MOB = misc.getField("MOB").get(null);
                TYPE = Class.forName("dev.xkmc.l2core.init.reg.simple.AttVal$CapVal").getMethod("type");
                EXISTING = Class.forName("dev.xkmc.l2core.capability.attachment.GeneralCapabilityHolder")
                        .getMethod("getExisting", net.neoforged.neoforge.attachment.IAttachmentHolder.class);
                TRAITS = cap.getField("traits");
                TICKING = cap.getDeclaredField("ticking");
                TICKING.setAccessible(true);
                REMOVE = cap.getMethod("removeTrait", trait);
                SET = cap.getMethod("setTrait", trait, int.class);
                GET_LEVEL = cap.getMethod("getLevel");
                SET_LEVEL = cap.getMethod("setLevel", LivingEntity.class, int.class);
                AS_ITEM = trait.getMethod("asItem");
                SYNC = cap.getMethod("syncToClient", LivingEntity.class);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("L2Hostility 3.0.18 capability API mismatch", ex);
            }
        }

        static void reduceLevel(Mob target, int enchantmentLevel) {
            try {
                Object holder = TYPE.invoke(MOB);
                Optional<?> existing = (Optional<?>) EXISTING.invoke(holder, target);
                if (existing.isEmpty()) return;
                Object cap = existing.get();
                int current = (Integer) GET_LEVEL.invoke(cap);
                if (current <= 1) return;
                int reduced = Math.max(1, current - (int) Math.ceil(current * 0.15D * enchantmentLevel));
                if (reduced < current) {
                    SET_LEVEL.invoke(cap, target, reduced);
                    SYNC.invoke(cap, target);
                }
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("L2Hostility 3.0.18 level reduction failed", ex);
            }
        }

        @SuppressWarnings("unchecked")
        static void removeTraits(Mob target, boolean lethal) {
            try {
                Object holder = TYPE.invoke(MOB);
                Optional<?> existing = (Optional<?>) EXISTING.invoke(holder, target);
                if (existing.isEmpty()) return;
                Object cap = existing.get();
                Map<?, ?> traits = (Map<?, ?>) TRAITS.get(cap);
                for (Map.Entry<?, ?> entry : new ArrayList<>(traits.entrySet())) {
                    int level = (Integer) entry.getValue();
                    if (level <= 0) continue;
                    Object trait = entry.getKey();
                    Item symbol = (Item) AS_ITEM.invoke(trait);
                    if (lethal || level == 1) {
                        REMOVE.invoke(cap, trait);
                    } else if ((Boolean) TICKING.get(cap)) {
                        SET.invoke(cap, trait, level - 1);
                    } else {
                        ((Map.Entry<Object, Integer>) entry).setValue(level - 1);
                    }
                    if (!((Boolean) TICKING.get(cap))) SYNC.invoke(cap, target);
                    int count = lethal ? level : 1;
                    while (count > 0) {
                        int stackSize = Math.min(count, symbol.getDefaultMaxStackSize());
                        target.spawnAtLocation(new ItemStack(symbol, stackSize));
                        count -= stackSize;
                    }
                    if (!lethal) return;
                }
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("L2Hostility 3.0.18 trait removal failed", ex);
            }
        }
    }
}
