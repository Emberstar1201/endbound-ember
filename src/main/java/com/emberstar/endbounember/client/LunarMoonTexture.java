package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.lunar.LunarEventType;
import com.emberstar.endbounember.world.lunar.LunarMoonColors;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** Recolors only the moon atlas; never grades a framebuffer or changes night-vision/lightmap state. */
public final class LunarMoonTexture {
    private static final ResourceLocation GENERATED = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "dynamic/lunar_moon");
    private static NativeImage source;
    private static DynamicTexture texture;
    private static LunarEventType lastType = LunarEventType.NONE;
    private static int lastBlend = -1;
    private static boolean failed;

    private LunarMoonTexture() {}

    public static ResourceLocation select(ResourceLocation original) {
        if (!LunarClient.canRenderMoon() || LunarClient.current() == LunarEventType.SUPER || failed) return original;
        RenderSystem.assertOnRenderThread();
        int blend = Math.round(LunarClient.strength() * 32);
        if (blend == 0) return original;
        LunarEventType type = LunarClient.current();
        if (texture != null && type == lastType && blend == lastBlend) return GENERATED;

        // Texture allocation/upload may bind a texture and alter unpack settings. Preserve the caller's state.
        int active = GlStateManager._getActiveTexture();
        int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        int rowLength = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        int skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        try {
            var minecraft = Minecraft.getInstance();
            if (source == null) {
                try (var stream = minecraft.getResourceManager().getResourceOrThrow(original).open()) {
                    source = NativeImage.read(stream);
                }
                texture = new DynamicTexture(new NativeImage(source.getWidth(), source.getHeight(), false));
                minecraft.getTextureManager().register(GENERATED, texture);
            }
            NativeImage target = texture.getPixels();
            if (target == null) return original;
            for (int y = 0; y < source.getHeight(); y++) {
                for (int x = 0; x < source.getWidth(); x++) {
                    target.setPixelRGBA(x, y, LunarMoonColors.tintPixel(source.getPixelRGBA(x, y), type.color, blend / 32.0F));
                }
            }
            texture.upload();
            lastType = type;
            lastBlend = blend;
            return GENERATED;
        } catch (IOException | RuntimeException exception) {
            failed = true;
            EndboundEmber.LOGGER.warn("Unable to generate lunar moon texture; keeping the resource-pack moon", exception);
            return original;
        } finally {
            RenderSystem.activeTexture(active);
            RenderSystem.bindTexture(binding);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, alignment);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, rowLength);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, skipRows);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, skipPixels);
        }
    }

    public static void invalidate() {
        if (source != null) source.close();
        if (texture != null) Minecraft.getInstance().getTextureManager().release(GENERATED);
        source = null;
        texture = null;
        lastType = LunarEventType.NONE;
        lastBlend = -1;
        failed = false;
    }
}
