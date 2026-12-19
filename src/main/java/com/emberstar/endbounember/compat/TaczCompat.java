package com.emberstar.endbounember.compat;

import com.emberstar.endbounember.entity.ZombieGirl;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.item.IAmmoBox;
import com.tacz.guns.api.item.IGun;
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

        int emptySlot = -1;
        for (int slot = 0; slot < girl.getCompanionInventorySize(); slot++) {
            if (girl.getCompanionStack(slot).isEmpty()) {
                emptySlot = slot;
                break;
            }
        }
        if (emptySlot < 0) return false;
        ItemStack box = ModItems.AMMO_BOX.get().getDefaultInstance();
        IAmmoBox ammoBox = (IAmmoBox) box.getItem();
        box = ammoBox.setAmmoLevel(box, AmmoBoxItem.IRON_LEVEL);
        ammoBox.setAmmoId(box, data.getAmmoId());
        ammoBox.setAmmoCount(box, 32);
        girl.setCompanionStack(emptySlot, box);
        girl.setItemSlot(EquipmentSlot.MAINHAND, gun);
        return true;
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
        IGun gun = (IGun) stack.getItem();
        return switch (TimelessAPI.getCommonGunIndex(gun.getGunId(stack)).orElseThrow().getType()) {
            case "sniper" -> 48 * 48;
            case "shotgun", "pistol", "smg" -> 16 * 16;
            default -> 32 * 32;
        };
    }

    public static void draw(ZombieGirl girl) {
        IGunOperator.fromLivingEntity(girl).draw(girl::getMainHandItem);
    }

    public static void stopAim(ZombieGirl girl) {
        IGunOperator.fromLivingEntity(girl).aim(false);
    }

    public static int attack(ZombieGirl girl, LivingEntity target) {
        IGunOperator operator = IGunOperator.fromLivingEntity(girl);
        if (operator.getSynDrawCoolDown() > 0 || operator.getSynIsBolting() || isReloading(girl)) return 1;
        operator.aim(true);
        if (operator.getSynAimingProgress() < 0.99F || operator.getSynShootCoolDown() > 0) return 1;

        Vec3 eye = girl.getEyePosition();
        Vec3 end = target.getEyePosition();
        // 瞄准线被主人或同伴挡住时，等待射界清空。
        for (LivingEntity other : girl.level().getEntitiesOfClass(LivingEntity.class,
                new net.minecraft.world.phys.AABB(eye, end).inflate(0.3),
                e -> e != girl && e != target && e.isAlive() && !e.isSpectator())) {
            if (other.getBoundingBox().inflate(0.15).clip(eye, end).isPresent()) return 2;
        }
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
