/*
 * Companion gun-combat flow references Touhou Little Maid's TacInnerCompat (MIT).
 * Upstream: https://github.com/TartaricAcid/TouhouLittleMaid
 * Upstream notice: Copyright (c) 2019-2024 tartaric_acid, for the code part
 * License: META-INF/licenses/TouhouLittleMaid-MIT.txt
 * Reference files and adaptation scope: THIRD-PARTY-NOTICES.md
 */
package com.emberstar.endbounember.compat;

import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.entity.GirlCombatRules;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.item.IAmmo;
import com.tacz.guns.api.item.IAmmoBox;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.config.sync.SyncConfig;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.AbstractGunItem;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.resource.pojo.data.gun.Bolt;
import com.tacz.guns.init.ModItems;
import com.tacz.guns.item.AmmoBoxItem;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

public final class TaczCompat {
    private static final boolean LOADED = ModList.get().isLoaded("tacz");
    /** 随机到枪械的少女初始携带的总弹药量，按铁弹药箱上限分箱装入伙伴背包。 */
    public static final int SPAWN_GUN_AMMO = 512;

    private TaczCompat() {}

    public static boolean isLoaded() {
        return LOADED;
    }

    public static boolean isGun(ItemStack stack) {
        return LOADED && stack.getItem() instanceof IGun;
    }

    public static boolean isReloading(ZombieGirl girl) {
        return LOADED && IGunOperator.fromLivingEntity(girl).getSynReloadState().getStateType().isReloading();
    }

    public static boolean hasSpawnGunPool() {
        return LOADED && TimelessAPI.getAllCommonGunIndex().stream().anyMatch(entry -> {
            var data = entry.getValue().getGunData();
            return data.getAmmoAmount() > 0 && !data.getFireModeSet().isEmpty()
                    && TimelessAPI.getCommonAmmoIndex(data.getAmmoId()).isPresent();
        });
    }

    public static boolean equipRandomSpawnGun(ZombieGirl girl) {
        if (!LOADED) return false;
        var guns = TimelessAPI.getAllCommonGunIndex().stream().filter(entry -> {
            var data = entry.getValue().getGunData();
            return data.getAmmoAmount() > 0 && !data.getFireModeSet().isEmpty()
                    && TimelessAPI.getCommonAmmoIndex(data.getAmmoId()).isPresent();
        }).toList();
        if (guns.isEmpty()) return false;
        var entry = guns.get(girl.getRandom().nextInt(guns.size()));
        var data = entry.getValue().getGunData();
        ItemStack gun = GunItemBuilder.create().setId(entry.getKey()).setFireMode(data.getFireModeSet().getFirst())
                .setAmmoCount(data.getAmmoAmount()).build();
        if (gun.isEmpty()) return false;

        // 512 发弹药按铁弹药箱的单箱容量分箱装入：每箱装满到上限，最后一箱装余数。
        int boxCapacity = ammoBoxCapacity(data.getAmmoId(), AmmoBoxItem.IRON_LEVEL);
        int remaining = SPAWN_GUN_AMMO;
        int placed = 0;
        for (int slot = 0; slot < girl.getCompanionInventorySize() && remaining > 0; slot++) {
            if (!girl.getCompanionStack(slot).isEmpty()) continue;
            ItemStack box = ModItems.AMMO_BOX.get().getDefaultInstance();
            IAmmoBox ammoBox = (IAmmoBox) box.getItem();
            box = ammoBox.setAmmoLevel(box, AmmoBoxItem.IRON_LEVEL);
            ammoBox.setAmmoId(box, data.getAmmoId());
            int loaded = Math.min(boxCapacity, remaining);
            ammoBox.setAmmoCount(box, loaded);
            girl.setCompanionStack(slot, box);
            remaining -= loaded;
            placed++;
        }
        if (placed == 0) return false;
        girl.setItemSlot(EquipmentSlot.MAINHAND, gun);
        return true;
    }

    /** 弹药箱满箱容量：弹药单组上限 × 配置的弹药箱倍率 × (等级 + 1)。 */
    private static int ammoBoxCapacity(net.minecraft.resources.ResourceLocation ammoId, int level) {
        int stackSize = TimelessAPI.getCommonAmmoIndex(ammoId).map(index -> index.getStackSize()).orElse(1);
        return Math.max(1, stackSize * SyncConfig.AMMO_BOX_STACK_SIZE.get() * (level + 1));
    }

    /** 判断弹药物品（散装子弹或弹药箱）是否适配该枪械。 */
    public static boolean isAmmoForGun(ItemStack gunStack, ItemStack ammoStack) {
        if (!LOADED || !isGun(gunStack) || ammoStack.isEmpty()) return false;
        if (ammoStack.getItem() instanceof IAmmo ammo) return ammo.isAmmoOfGun(gunStack, ammoStack);
        if (ammoStack.getItem() instanceof IAmmoBox box) return box.isAmmoBoxOfGun(gunStack, ammoStack);
        return false;
    }

    /** 枪械可用的总弹药：弹匣内余弹 + 背包里散装子弹与弹药箱内的存量。 */
    public static int getGunTotalAmmo(ZombieGirl girl, ItemStack gunStack) {
        if (!LOADED || !isGun(gunStack)) return 0;
        int total = ((IGun) gunStack.getItem()).getCurrentAmmoCount(gunStack);
        IGun gun = (IGun) gunStack.getItem();
        var index = TimelessAPI.getCommonGunIndex(gun.getGunId(gunStack)).orElse(null);
        if (index != null && index.getGunData().getBolt() != Bolt.OPEN_BOLT && gun.hasBulletInBarrel(gunStack)) total++;
        ItemStack offhand = girl.getOffhandItem();
        if (offhand.getItem() instanceof IAmmoBox box && box.isAmmoBoxOfGun(gunStack, offhand)) {
            if (box.isCreative(offhand)) return Integer.MAX_VALUE / 2;
            total += box.getAmmoCount(offhand);
        } else if (offhand.getItem() instanceof IAmmo ammo && ammo.isAmmoOfGun(gunStack, offhand)) {
            total += offhand.getCount();
        }
        for (int slot = 0; slot < girl.getCompanionInventorySize(); slot++) {
            ItemStack stack = girl.getCompanionStack(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof IAmmoBox box && box.isAmmoBoxOfGun(gunStack, stack)) {
                if (box.isCreative(stack)) return Integer.MAX_VALUE / 2;
                total += box.getAmmoCount(stack);
            } else if (stack.getItem() instanceof IAmmo ammo && ammo.isAmmoOfGun(gunStack, stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 伙伴背包能否接纳这份枪械弹药（散装子弹可合并，弹药箱可并入同类箱或放入空位）。 */
    public static boolean canPickUpAmmo(ZombieGirl girl, ItemStack gunStack, ItemStack ammoStack) {
        if (!isAmmoForGun(gunStack, ammoStack)) return false;
        if (ammoStack.getItem() instanceof IAmmoBox incoming) {
            if (!incoming.isCreative(ammoStack)) {
                var ammoId = incoming.getAmmoId(ammoStack);
                int level = incoming.getAmmoLevel(ammoStack);
                int capacity = ammoBoxCapacity(ammoId, level);
                for (int slot = 0; slot < girl.getCompanionInventorySize(); slot++) {
                    ItemStack stack = girl.getCompanionStack(slot);
                    if (stack.getItem() instanceof IAmmoBox existing && !existing.isCreative(stack)
                            && existing.getAmmoId(stack).equals(ammoId)
                            && existing.getAmmoLevel(stack) == level
                            && existing.getAmmoCount(stack) < capacity) {
                        return true;
                    }
                }
            }
            return findEmptySlot(girl) >= 0;
        }
        return girl.canAddItemToCompanionInventory(ammoStack);
    }

    /** 把地上的枪械弹药收入伙伴背包，原地扣减 ammoStack；返回 true 表示物品已全部拾取。 */
    public static boolean pickUpAmmo(ZombieGirl girl, ItemStack gunStack, ItemStack ammoStack) {
        if (!isAmmoForGun(gunStack, ammoStack)) return false;
        if (ammoStack.getItem() instanceof IAmmoBox incoming) {
            if (incoming.isCreative(ammoStack)) {
                int emptySlot = findEmptySlot(girl);
                if (emptySlot < 0) return false;
                girl.setCompanionStack(emptySlot, ammoStack.copyWithCount(1));
                ammoStack.shrink(1);
                return ammoStack.isEmpty();
            }
            var ammoId = incoming.getAmmoId(ammoStack);
            int level = incoming.getAmmoLevel(ammoStack);
            int capacity = ammoBoxCapacity(ammoId, level);
            int remaining = incoming.getAmmoCount(ammoStack);
            for (int slot = 0; slot < girl.getCompanionInventorySize() && remaining > 0; slot++) {
                ItemStack stack = girl.getCompanionStack(slot);
                if (stack.getItem() instanceof IAmmoBox existing && !existing.isCreative(stack)
                        && existing.getAmmoId(stack).equals(ammoId)
                        && existing.getAmmoLevel(stack) == level) {
                    int moved = Math.min(remaining, capacity - existing.getAmmoCount(stack));
                    if (moved > 0) {
                        existing.setAmmoCount(stack, existing.getAmmoCount(stack) + moved);
                        girl.setCompanionStack(slot, stack);
                        remaining -= moved;
                    }
                }
            }
            incoming.setAmmoCount(ammoStack, remaining);
            if (remaining == 0) {
                ammoStack.shrink(1);
                return ammoStack.isEmpty();
            }
            int emptySlot = findEmptySlot(girl);
            if (emptySlot >= 0) {
                girl.setCompanionStack(emptySlot, ammoStack.copyWithCount(1));
                ammoStack.shrink(1);
                return ammoStack.isEmpty();
            }
            return false;
        }
        girl.addItemToCompanionInventory(ammoStack);
        return ammoStack.isEmpty();
    }

    private static int findEmptySlot(ZombieGirl girl) {
        for (int slot = 0; slot < girl.getCompanionInventorySize(); slot++) {
            if (girl.getCompanionStack(slot).isEmpty()) return slot;
        }
        return -1;
    }

    public static boolean canUse(ZombieGirl girl, ItemStack stack) {
        IGun gun = (IGun) stack.getItem();
        var index = TimelessAPI.getCommonGunIndex(gun.getGunId(stack)).orElse(null);
        if (index == null) return false;
        if (isReloading(girl) || (gun.hasBulletInBarrel(stack) && index.getGunData().getBolt() != Bolt.OPEN_BOLT)) return true;
        if (gun.useInventoryAmmo(stack)) return gun.hasInventoryAmmo(girl, stack, true);
        return gun.getCurrentAmmoCount(stack) > 0 || gun instanceof AbstractGunItem item && item.canReload(girl, stack);
    }

    public static int rangeSquared(ItemStack stack) {
        if (!isGun(stack)) return 16 * 16;
        IGun gun = (IGun) stack.getItem();
        var index = TimelessAPI.getCommonGunIndex(gun.getGunId(stack)).orElse(null);
        if (index == null) return 16 * 16;
        return switch (index.getType()) {
            case "sniper" -> 48 * 48;
            case "shotgun", "pistol", "smg" -> 16 * 16;
            default -> 32 * 32;
        };
    }

    public static void draw(ZombieGirl girl) {
        IGunOperator.fromLivingEntity(girl).draw(girl::getMainHandItem);
    }

    public static void stopAim(ZombieGirl girl) {
        // 未安装 TACZ 时不能触发 IGunOperator 类加载，否则会抛 NoClassDefFoundError
        if (!LOADED) return;
        IGunOperator.fromLivingEntity(girl).aim(false);
    }

    public static int attack(ZombieGirl girl, LivingEntity target) {
        if (!GirlCombatRules.canFight(girl) || !girl.canAttack(target)) return 2;
        IGunOperator operator = IGunOperator.fromLivingEntity(girl);
        // 未拔枪时瞄准进度始终为零，不能等到 shoot 返回 NOT_DRAW 才补拔枪。
        var data = operator.getDataHolder();
        if (data.currentGunItem == null || data.currentGunItem.get() != girl.getMainHandItem()) {
            draw(girl);
            return 2;
        }
        // 旧的重入拔枪可能留下“正在换弹但没有起始时间”的孤立状态，重新拔枪即可恢复。
        if (data.reloadStateType.isReloading() && data.reloadTimestamp < 0) {
            draw(girl);
            return 2;
        }
        if (operator.getSynDrawCoolDown() > 0 || data.isBolting || data.reloadStateType.isReloading()) return 1;
        operator.aim(true);
        if (data.aimingProgress < 0.99F || operator.getSynShootCoolDown() > 0) return 1;

        Vec3 eye = girl.getEyePosition();
        Vec3 end = target.getEyePosition();
        if (GirlCombatRules.firstShotBlocker(girl, target) != null) return 2;
        Vec3 delta = end.subtract(eye);
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
        float yaw = (float) -Math.toDegrees(Math.atan2(delta.x, delta.z));
        return switch (operator.shoot(() -> pitch, () -> yaw)) {
            case NOT_DRAW -> { draw(girl); yield 2; }
            case NEED_BOLT -> { operator.bolt(); yield 2; }
            case NO_AMMO -> { operator.reload(); yield 2; }
            case SUCCESS -> {
                ItemStack stack = girl.getMainHandItem();
                FireMode mode = ((IGun) stack.getItem()).getFireMode(stack);
                yield mode == FireMode.SEMI || mode == FireMode.BURST ? 10 + girl.getRandom().nextInt(5) : 2;
            }
            default -> 2;
        };
    }
}
