package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.compat.ElytraSlotUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 饰品鞘翅显示时隐藏原版披风，避免披风穿过翼面造成深度闪烁。 */
@Mixin(CapeLayer.class)
public abstract class CapeLayerElytraSlotMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$hideCapeBehindCurioElytra(PoseStack pose, MultiBufferSource buffers,
            int packedLight, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
            float partialTick, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!ElytraSlotUtil.getElytra(player).isEmpty()) {
            ci.cancel();
        }
    }
}
