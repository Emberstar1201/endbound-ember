package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.client.ElytraRollClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 参考 Do a Barrel Roll 3.7.3（enjarai，GPL-3.0）的玩家滑翔旋转接入点。 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererElytraRollMixin {
    @Redirect(
            method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V",
                    ordinal = 1))
    private void endboundEmber$applyElytraRoll(PoseStack pose, Quaternionf vanillaRotation,
            AbstractClientPlayer player, PoseStack methodPose, float bob, float bodyYaw,
            float partialTick, float scale) {
        if (Config.ELYTRA_ROLL_ENABLED.get() && player == Minecraft.getInstance().player && player.isFallFlying()) {
            // 替换原版滑翔侧倾，避免与同一状态驱动的镜头侧倾重复叠加。
            pose.mulPose(Axis.YP.rotationDegrees(ElytraRollClient.getRoll(player, partialTick)));
        } else {
            pose.mulPose(vanillaRotation);
        }
    }
}
