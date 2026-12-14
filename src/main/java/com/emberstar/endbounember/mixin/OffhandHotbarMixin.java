package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.EquipmentDurabilityHud;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(Gui.class)
public abstract class OffhandHotbarMixin {
    @ModifyArg(method = "renderItemHotbar", index = 1,
            slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Gui;HOTBAR_OFFHAND_LEFT_SPRITE:Lnet/minecraft/resources/ResourceLocation;")),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 0))
    private int endboundEmber$shiftLeftOffhandBackground(int x) {
        return x - EquipmentDurabilityHud.leftOffhandShift();
    }

    @ModifyArg(method = "renderItemHotbar", index = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderSlot(Lnet/minecraft/client/gui/GuiGraphics;IILnet/minecraft/client/DeltaTracker;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;I)V", ordinal = 1))
    private int endboundEmber$shiftLeftOffhandItem(int x) {
        return x - EquipmentDurabilityHud.leftOffhandShift();
    }
}
