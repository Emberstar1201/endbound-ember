package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.world.lunar.LunarEventType;
import java.util.function.Supplier;
import java.util.function.DoubleSupplier;
import org.joml.Vector3f;

/** Narrow runtime adapter for Complementary's procedural sky moon, with no shader-pack files changed. */
public final class ComplementaryLunarBridge {
    public static final String UNIFORM = "endboundLunarMoonTint";
    public static final String SIZE_UNIFORM = "endboundLunarMoonScale";
    private static final String MOON_BLEND = "color.rgb = mix(color.rgb, moonColor, sunMoonMixer);";
    private static final String ANGULAR_DISTANCE = "float absVdotS = abs(VdotS);";
    private static boolean logged;
    private ComplementaryLunarBridge() {}

    public static String patch(String name, String source) {
        if (!name.equals("gbuffers_skybasic") || !source.contains("Complementary Shaders")
                || !source.contains(MOON_BLEND) || source.contains(UNIFORM)) return source;
        int version = source.indexOf("#version");
        int lineEnd = source.indexOf('\n', version);
        if (version < 0 || lineEnd < 0) return source;
        String patched = source.substring(0, lineEnd + 1) + "uniform vec3 " + UNIFORM + ";\n" + source.substring(lineEnd + 1);
        patched = patched.replace(MOON_BLEND, "moonColor *= " + UNIFORM + ";\n" + MOON_BLEND);
        if (patched.contains(ANGULAR_DISTANCE)) {
            patched = patched.substring(0, lineEnd + 1) + "uniform float " + SIZE_UNIFORM + ";\n" + patched.substring(lineEnd + 1);
            // Remap angular distance for the moon hemisphere only. The sun keeps its original size.
            patched = patched.replace(ANGULAR_DISTANCE, ANGULAR_DISTANCE + "\n"
                    + "float endboundMoonScale = max(1.0, " + SIZE_UNIFORM + ");\n"
                    + "if (VdotS < 0.0 && endboundMoonScale > 1.0) {\n"
                    + "absVdotS = 1.0 - (1.0 - absVdotS) / (endboundMoonScale * endboundMoonScale);\n}\n");
            patched = patched.replace("float moonPhaseOffset = 0.0;",
                    "moonCrescentOffset *= endboundMoonScale;\nmoonPhaseFactor2 /= (endboundMoonScale * endboundMoonScale);\nfloat moonPhaseOffset = 0.0;");
        }
        if (!logged) {
            EndboundEmber.LOGGER.info("Enabled Complementary procedural moon color/size adapter (sky moon only)");
            logged = true;
        }
        return patched;
    }

    public static void register(Object holder) {
        try {
            ClassLoader loader = ComplementaryLunarBridge.class.getClassLoader();
            Class<?> frequency = Class.forName("net.irisshaders.iris.gl.uniform.UniformUpdateFrequency", false, loader);
            Class<?> api = Class.forName("net.irisshaders.iris.gl.uniform.UniformHolder", false, loader);
            Object perFrame = frequency.getField("PER_FRAME").get(null);
            api.getMethod("uniform3f", frequency, String.class, Supplier.class).invoke(holder,
                    perFrame, UNIFORM, (Supplier<Vector3f>) ComplementaryLunarBridge::color);
            api.getMethod("uniform1f", frequency, String.class, DoubleSupplier.class).invoke(holder,
                    perFrame, SIZE_UNIFORM, (DoubleSupplier) ComplementaryLunarBridge::scale);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Iris lunar moon uniform registration failed", error);
        }
    }

    private static double scale() {
        return LunarClient.current().isSuper() && Config.LUNAR_SHADER_MOON_COMPATIBILITY.get()
                ? 1.0 + LunarClient.strength() : 1.0;
    }

    private static Vector3f color() {
        LunarEventType type = LunarClient.current();
        if (type == LunarEventType.NONE || type == LunarEventType.SUPER || !Config.LUNAR_SHADER_MOON_COMPATIBILITY.get())
            return new Vector3f(1);
        float blend = LunarClient.strength();
        return new Vector3f(1 - blend + blend * ((type.color >> 16 & 255) / 255.0F),
                1 - blend + blend * ((type.color >> 8 & 255) / 255.0F),
                1 - blend + blend * ((type.color & 255) / 255.0F));
    }
}
