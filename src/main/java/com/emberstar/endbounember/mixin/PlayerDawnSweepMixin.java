package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.DawnEnchantment;
import com.emberstar.endbounember.enchantment.DawnRangedSkill;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Only the existing sweep branch is modified; normal reach and sweep eligibility remain vanilla. */
@Mixin(Player.class)
public abstract class PlayerDawnSweepMixin {
    private boolean endboundEmber$dawnSweep() {
        ItemStack weapon = ((Player) (Object) this).getMainHandItem();
        return !DawnRangedSkill.isRanged(weapon) && DawnEnchantment.levelOf(weapon) > 0;
    }

    @Redirect(method = "attack(Lnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;getSweepHitBox(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/AABB;"), require = 1)
    private AABB endboundEmber$sweepBox(ItemStack stack, Player player, Entity target) {
        AABB box = stack.getSweepHitBox(player, target);
        if (!endboundEmber$dawnSweep()) return box;
        return box.inflate(box.getXsize(), box.getYsize(), box.getZsize());
    }

    @Redirect(method = "attack(Lnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;entityInteractionRange()D"), require = 1)
    private double endboundEmber$sweepReach(Player player) {
        return player.entityInteractionRange() * (endboundEmber$dawnSweep() ? 3.0D : 1.0D);
    }
}
