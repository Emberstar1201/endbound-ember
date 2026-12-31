package com.emberstar.endbounember.world.lunar;

/** Pure moon-texture color math. NativeImage pixels use ABGR, with alpha in the high byte. */
public final class LunarMoonColors {
    private LunarMoonColors() {}

    /** A dim event-colored sky floor survives vanilla's near-black midnight sky. Sky dome only. */
    public static net.minecraft.world.phys.Vec3 atmosphere(net.minecraft.world.phys.Vec3 original, int rgb, float strength) {
        double blend = Math.max(0, Math.min(1, strength)) * 0.85;
        double r = (rgb >> 16 & 255) / 255.0;
        double g = (rgb >> 8 & 255) / 255.0;
        double b = (rgb & 255) / 255.0;
        return new net.minecraft.world.phys.Vec3(
                original.x * (1 - blend + blend * r) + 0.095 * r * blend,
                original.y * (1 - blend + blend * g) + 0.095 * g * blend,
                original.z * (1 - blend + blend * b) + 0.095 * b * blend);
    }

    public static int tintPixel(int abgr, int rgb, float strength) {
        float blend = Math.max(0, Math.min(1, strength));
        int r = channel(abgr & 255, rgb >> 16 & 255, blend);
        int g = channel(abgr >> 8 & 255, rgb >> 8 & 255, blend);
        int b = channel(abgr >> 16 & 255, rgb & 255, blend);
        return abgr & 0xff000000 | b << 16 | g << 8 | r;
    }

    private static int channel(int original, int tint, float blend) {
        return Math.round(original * (1 - blend + blend * tint / 255.0F));
    }
}
