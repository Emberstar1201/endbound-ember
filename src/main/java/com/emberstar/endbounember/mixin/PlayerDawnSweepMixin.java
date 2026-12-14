package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.DawnEnchantment;
import com.emberstar.endbounember.enchantment.DawnRangedSkill;
import com.emberstar.endbounember.entity.ZombieGirl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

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
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"), require = 1)
    private <T extends Entity> List<T> endboundEmber$sweepCandidates(Level level, Class<T> type, AABB box) {
        if (!endboundEmber$dawnSweep()) return level.getEntitiesOfClass(type, box);
        return level.getEntitiesOfClass(type, box, candidate ->
                EntitySelector.NO_SPECTATORS.test(candidate) && !endboundEmber$isProtectedSweepTarget(candidate));
    }

    @Unique
    private static boolean endboundEmber$isProtectedSweepTarget(Entity candidate) {
        if (ZombieGirl.isProtectedMaid(candidate.getType())) return true;
        if (candidate instanceof ZombieGirl girl) return girl.isTamed();
        if (candidate instanceof TamableAnimal pet) return pet.isTame();
        if (candidate instanceof AbstractHorse horse) return horse.isTamed();
        return candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null;
    }

    @Redirect(method = "attack(Lnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;entityInteractionRange()D"), require = 1)
    private double endboundEmber$sweepReach(Player player) {
        return player.entityInteractionRange() * (endboundEmber$dawnSweep() ? 3.0D : 1.0D);
    }
}
