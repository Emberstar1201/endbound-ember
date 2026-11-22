package com.emberstar.endbounember.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import com.emberstar.endbounember.client.EnchantmentPreviewRenderer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.network.chat.Component;

@Mixin(EnchantmentScreen.class)
public abstract class EnchantmentScreenPreviewMixin {
    @ModifyArgs(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderComponentTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V"
            )
    )
    private void endbound$previewTooltip(Args args, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        List<Component> vanillaLines = args.get(1);
        args.set(1, EnchantmentPreviewRenderer.tooltipLines(
                (EnchantmentScreen) (Object) this, vanillaLines, mouseX, mouseY));
    }
}
