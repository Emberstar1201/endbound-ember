package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.CuriosCompat;
import com.emberstar.endbounember.compat.L2CombatCompat;
import com.emberstar.endbounember.compat.TrinketEffects;
import com.emberstar.endbounember.item.AnahitaFirstlightLiddellItem;
import com.emberstar.endbounember.item.DawnAmuletItem;
import com.emberstar.endbounember.item.StardustWitchHaloEvents;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** L2Hostility 可选兼容：防护饰品与生命光环使佩戴者免疫诸神黄昏的整轮装备封印。 */
@Pseudo
@Mixin(targets = "dev.xkmc.l2hostility.content.traits.legendary.RagnarokTrait", remap = false)
public abstract class RagnarokTraitMixin {
    @Inject(method = "sealItems(ILnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void endboundEmber$protectAccessories(int level, LivingEntity target, CallbackInfo ci) {
        // 诸神黄昏会延迟随机替换装备/Curios 槽为封印物品；必须在抽取槽位之前拦截整轮，
        // 才能同时保护防护饰品本身和其它饰品，不会出现护符先被封、其它槽位随即失去保护。
        if (endboundEmber$hasSealProtection(target) || L2CombatCompat.wearsDawnArmor(target)) {
            ci.cancel();
        }
    }

    @Unique
    private static boolean endboundEmber$hasSealProtection(LivingEntity wearer) {
        // 生命光环佩戴者同样在抽取槽位前免除整轮封印，避免光环先被封后失去被动保护。
        if (StardustWitchHaloEvents.wearingStardustHalo(wearer)
                || StardustWitchHaloEvents.wearingTimeHalo(wearer)
                || StardustWitchHaloEvents.wearingLifeHalo(wearer)) return true;
        if (wearer instanceof Player player) {
            return DawnAmuletItem.isEquipped(player) || AnahitaFirstlightLiddellItem.isEquipped(player);
        }
        return wearer.getMainHandItem().is(EndboundEmber.DAWN_AMULET.get())
                || wearer.getOffhandItem().is(EndboundEmber.DAWN_AMULET.get())
                || wearer.getMainHandItem().is(EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get())
                || wearer.getOffhandItem().is(EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get())
                || (ModList.get().isLoaded("curios")
                        && (CuriosCompat.isEquipped(wearer, EndboundEmber.DAWN_AMULET.get())
                                || CuriosCompat.isEquipped(wearer, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get())))
                || TrinketEffects.wears(wearer, EndboundEmber.DAWN_AMULET.get())
                || TrinketEffects.wears(wearer, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get());
    }
}
