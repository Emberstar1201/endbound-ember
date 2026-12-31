package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.tlm.SorceressYsmModelPack;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.zip.ZipFile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class SorceressYsmPackGameTests {
    @GameTest(template = "girl_combat")
    public static void exportsCompletePhysicsWithoutYsm(GameTestHelper helper) throws Exception {
        var directory = Files.createTempDirectory("xingying-pack-test");
        var path = directory.resolve(SorceressYsmModelPack.PACK_NAME + ".zip");
        try {
            SorceressYsmModelPack.install(directory);
            byte[] first = Files.readAllBytes(path);
            var modified = Files.getLastModifiedTime(path);
            SorceressYsmModelPack.install(directory);
            helper.assertTrue(Arrays.equals(first, Files.readAllBytes(path)), "Export must be deterministic");
            helper.assertTrue(modified.equals(Files.getLastModifiedTime(path)), "Unchanged pack must not be replaced");
            try (var zip = new ZipFile(path.toFile());
                    var original = SorceressYsmModelPack.class.getResourceAsStream(
                            "/assets/endbound_ember/sorceress/animations/main.animation.json")) {
                var animationBytes = zip.getInputStream(zip.getEntry("animations/main.animation.json")).readAllBytes();
                helper.assertTrue(Arrays.equals(original.readAllBytes(), animationBytes), "All original scripts must survive unchanged");
                var animations = JsonParser.parseString(new String(animationBytes, StandardCharsets.UTF_8))
                        .getAsJsonObject().getAsJsonObject("animations");
                var controllers = JsonParser.parseString(new String(zip.getInputStream(zip.getEntry(
                        "controller/parallel.animation_controllers.json")).readAllBytes(), StandardCharsets.UTF_8))
                        .getAsJsonObject().getAsJsonObject("animation_controllers");
                for (var controller : controllers.entrySet()) {
                    for (var name : controller.getValue().getAsJsonObject().getAsJsonObject("states")
                            .getAsJsonObject("default").getAsJsonArray("animations")) {
                        helper.assertTrue(animations.has(name.getAsString()), "Controller references missing animation");
                    }
                }
                for (String entry : new String[] {"ysm.json", "models/main.json", "textures/default.png", "MODEL-LICENSE.txt"}) {
                    helper.assertTrue(zip.getEntry(entry) != null, "Missing pack resource: " + entry);
                }
                var manifest = JsonParser.parseString(new String(zip.getInputStream(zip.getEntry("ysm.json")).readAllBytes(),
                        StandardCharsets.UTF_8)).getAsJsonObject();
                var properties = manifest.getAsJsonObject("properties");
                helper.assertTrue("#config".equals(properties.getAsJsonObject("extra_animation").get("config").getAsString()),
                        "Generated pack must expose its native configuration wheel");
                helper.assertTrue(properties.getAsJsonArray("extra_animation_buttons").size() > 0,
                        "Wheel configuration controls must not be omitted");
            }
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(directory);
        }
        helper.succeed();
    }
}
