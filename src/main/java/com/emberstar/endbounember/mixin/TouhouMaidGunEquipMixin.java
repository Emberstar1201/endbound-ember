package com.emberstar.endbounember.mixin;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidEquipEvent;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 副手弹药扣除不能重新拔枪，否则会在换弹回调内重置 TaCZ 的换弹状态。 */
@Pseudo
@Mixin(targets = "com.github.tartaricacid.touhoulittlemaid.compat.gun.tacz.event.MaidGunEquipEvent",
        remap = false)
public abstract class TouhouMaidGunEquipMixin {
    @Inject(method = "onMaidEquip", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$drawOnlyOnMainHandChange(MaidEquipEvent event, CallbackInfo ci) {
        if (event.getSlot() != EquipmentSlot.MAINHAND) {
            ci.cancel();
        }
    }
}
