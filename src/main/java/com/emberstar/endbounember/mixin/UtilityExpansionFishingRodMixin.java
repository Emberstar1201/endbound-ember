package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.enchantment.ProtectionExpansion;
import com.emberstar.endbounember.enchantment.UtilityExpansionHooks;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FishingRodItem.class)
public abstract class UtilityExpansionFishingRodMixin {
    @Redirect(method = "use", at = @At(value = "NEW", target = "(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;II)Lnet/minecraft/world/entity/projectile/FishingHook;"), require = 1, allow = 1)
    private FishingHook endboundEmber$captureCastingRod(Player owner, Level level, int luck, int lure,
                                                       Level useLevel, Player user, InteractionHand hand) {
        FishingHook hook = new FishingHook(owner, level, luck, lure);
        ((UtilityExpansionHooks.LureCarrier) hook).endboundEmber$setUtilityLureLevel(
                UtilityExpansionHooks.level(user.getItemInHand(hand), ProtectionExpansion.Type.LURE));
        return hook;
    }
}
