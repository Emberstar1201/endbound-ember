package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.compat.IrisCompat;
import com.emberstar.endbounember.world.lunar.LunarEventType;
import com.emberstar.endbounember.world.lunar.LunarEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class LunarClient {
    private static LunarEventType type = LunarEventType.NONE;
    private static long day = -1;
    private LunarClient() {}
    public static void receive(String id, long eventDay) { type = LunarEventType.fromId(id); day = eventDay; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { receive("none", -1); }
    public static LunarEventType current() {
        var level = Minecraft.getInstance().level;
        return level != null && level.dimension() == Level.OVERWORLD && LunarEvents.isNight(level.getDayTime())
                && Math.floorDiv(level.getDayTime(), 24000L) == day ? type : LunarEventType.NONE;
    }
    public static float strength() {
        var level = Minecraft.getInstance().level;
        if (level == null || current() == LunarEventType.NONE) return 0;
        long time = Math.floorMod(level.getDayTime(), 24000L);
        return Mth.clamp(Math.min(time - 12000L, 24000L - time) / 1000.0F, 0, 1);
    }
    public static boolean canRenderMoon() {
        return current() != LunarEventType.NONE && !IrisCompat.isRenderingShadowPass()
                && (!IrisCompat.isShaderPackInUse() || Config.LUNAR_SHADER_MOON_COMPATIBILITY.get());
    }
    public static Vec3 tint(Vec3 original, float amount) {
        var active = current();
        if (active == LunarEventType.NONE || active == LunarEventType.SUPER || IrisCompat.isShaderPackInUse()) return original;
        double blend = strength() * amount;
        int rgb = active.color;
        // Preserve the original light level, including darkness underground and during storms.
        return original.multiply(1 - blend + blend * ((rgb >> 16 & 255) / 255.0),
                1 - blend + blend * ((rgb >> 8 & 255) / 255.0),
                1 - blend + blend * ((rgb & 255) / 255.0));
    }
    public static Vec3 skyColor(Vec3 original) {
        if (IrisCompat.isShaderPackInUse() || current() == LunarEventType.NONE || current() == LunarEventType.SUPER) return original;
        return com.emberstar.endbounember.world.lunar.LunarMoonColors.atmosphere(original, current().color, strength());
    }
    @SubscribeEvent public static void fog(ViewportEvent.ComputeFogColor event) {
        Vec3 rgb = tint(new Vec3(event.getRed(), event.getGreen(), event.getBlue()), 0.55F);
        event.setRed((float) rgb.x); event.setGreen((float) rgb.y); event.setBlue((float) rgb.z);
    }
}
