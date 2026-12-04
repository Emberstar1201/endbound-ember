package com.emberstar.endbounember.world;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;

public final class OffhandDamageSource extends DamageSource {
    private final ItemStack weapon;

    public OffhandDamageSource(DamageSource source, ItemStack weapon) {
        super(source.typeHolder(), source.getDirectEntity(), source.getEntity(), source.getSourcePosition());
        this.weapon = weapon;
    }

    @Override
    public ItemStack getWeaponItem() {
        return this.weapon;
    }

    public ItemStack weapon() {
        return this.weapon;
    }
}
