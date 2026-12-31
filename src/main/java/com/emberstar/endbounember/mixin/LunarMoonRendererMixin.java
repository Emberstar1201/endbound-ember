package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.LunarClient;
import com.emberstar.endbounember.client.LunarMoonTexture;
import com.emberstar.endbounember.world.lunar.LunarEventType;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.emberstar.endbounember.compat.IrisCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LevelRenderer.class)
public class LunarMoonRendererMixin {
    @ModifyConstant(method = "renderSky", constant = @Constant(floatValue = 20.0F))
    private float endboundEmber$moonSize(float original) {
        return original * (LunarClient.canRenderMoon() && LunarClient.current().isSuper() ? 1 + LunarClient.strength() : 1);
    }
    @ModifyExpressionValue(method = "renderSky", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/LevelRenderer;MOON_LOCATION:Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation endboundEmber$moonTexture(ResourceLocation original) {
        return LunarMoonTexture.select(original);
    }

    /** Some sky shaders derive moon brightness from the texture but take RGB from ColorModulator. */
    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V", ordinal = 1))
    private void endboundEmber$scopedMoonColor(MeshData mesh, Operation<Void> original) {
        if (!IrisCompat.isShaderPackInUse() || !LunarClient.canRenderMoon()
                || LunarClient.current() == LunarEventType.SUPER) {
            original.call(mesh);
            return;
        }
        float[] saved = RenderSystem.getShaderColor().clone();
        int rgb = LunarClient.current().color;
        float blend = LunarClient.strength();
        try {
            RenderSystem.setShaderColor(saved[0] * (1 - blend + blend * ((rgb >> 16 & 255) / 255.0F)),
                    saved[1] * (1 - blend + blend * ((rgb >> 8 & 255) / 255.0F)),
                    saved[2] * (1 - blend + blend * ((rgb & 255) / 255.0F)), saved[3]);
            original.call(mesh);
        } finally {
            RenderSystem.setShaderColor(saved[0], saved[1], saved[2], saved[3]);
        }
    }
}
