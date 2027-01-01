package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Disposable client verification of the standalone language resource pack, never bundled in release JARs. */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class ShaderLanguageSmokeTest {
    private static int ticks;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("endbound.shaderLanguageTest")) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ticks++;
        try {
            if (ticks == 80) {
                try (var zip = new java.util.zip.ZipFile(new java.io.File(mc.gameDirectory,
                        "resourcepacks/Complementary-Settings-zh_CN-MC1.21.1-v1.0.zip"));
                     var reader = new java.io.InputStreamReader(zip.getInputStream(zip.getEntry("assets/minecraft/lang/zh_cn.json")), java.nio.charset.StandardCharsets.UTF_8)) {
                    var translations = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                    for (var entry : translations.entrySet()) {
                        String actual = I18n.get(entry.getKey());
                        if (!actual.equals(entry.getValue().getAsString())) throw new IllegalStateException("Translation mismatch: " + entry.getKey() + "=" + actual);
                    }
                    EndboundEmber.LOGGER.info("SHADER_LANGUAGE_ALL_KEYS_PASS: {} entries match, with no formatting errors", translations.size());
                }
                for (String key : new String[]{"screen.PERFORMANCE_SETTINGS", "option.SHADOW_QUALITY", "option.SHADOW_QUALITY.comment",
                        "value.WATER_REFLECT_QUALITY.-1", "option.COLORED_LIGHTING", "option.COLORED_LIGHTING.comment"}) {
                    String value = I18n.get(key);
                    if (!value.matches("(?s).*[\\p{IsHan}].*")) throw new IllegalStateException("Missing Chinese translation: " + key + "=" + value);
                    EndboundEmber.LOGGER.info("SHADER_LANGUAGE_CHECK: {} = {}", key, value);
                }
                var type = Class.forName("net.irisshaders.iris.gui.screen.ShaderPackScreen");
                var screen = (Screen) type.getConstructor(Screen.class).newInstance((Screen)null);
                var field = type.getDeclaredField("optionMenuOpen");
                field.setAccessible(true);
                field.setBoolean(screen, true);
                mc.setScreen(screen);
            }
            if (ticks == 105) {
                Screenshot.grab(mc.gameDirectory, "complementary-zh-settings.png", mc.getMainRenderTarget(), m -> {});
                EndboundEmber.LOGGER.info("SHADER_LANGUAGE_PASS: Chinese labels, values and tooltips loaded from resource pack");
            }
            if (ticks == 125) mc.stop();
        } catch (Exception error) {
            EndboundEmber.LOGGER.error("SHADER_LANGUAGE_FAIL", error);
            mc.stop();
        }
    }
}
