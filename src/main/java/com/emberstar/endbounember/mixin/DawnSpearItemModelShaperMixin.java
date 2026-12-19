package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.DawnSpearModelHandler;
import net.minecraft.client.renderer.ItemModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 让晨曦长矛在物品栏等被 SpearBackport 强制走基础模型的视角也使用高清模型。
 */
@Mixin(ItemModelShaper.class)
public abstract class DawnSpearItemModelShaperMixin {
    @Inject(
            method = "getItemModel(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/client/resources/model/BakedModel;",
            at = @At("RETURN"),
            cancellable = true)
    private void endbound$useDawnSpearHighResolution(ItemStack stack, CallbackInfoReturnable<BakedModel> callback) {
        BakedModel highResolution = DawnSpearModelHandler.highResolutionInInventory(stack);
        if (highResolution != null) {
            callback.setReturnValue(highResolution);
        }
    }
}
