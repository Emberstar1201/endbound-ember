package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.EndboundEmber;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/** 只导出本模组已授权的模型资源，完整物理脚本交给外部安装的 YSM 执行。 */
public final class SorceressYsmModelPack {
    public static final String PACK_NAME = "endbound_ember_xingying";
    public static final String DISPLAY_NAME = "[Endbound Ember] Xingying";
    public static final String TEXTURE = "default";

    private SorceressYsmModelPack() {}

    public static void installIfAvailable() {
        if (!ModList.get().isLoaded("yes_steve_model")) return;
        try {
            install(FMLPaths.CONFIGDIR.get().resolve("yes_steve_model/custom"));
        } catch (IOException | RuntimeException exception) {
            EndboundEmber.LOGGER.warn("星荧 YSM 增强模型导出失败，继续使用内置女仆模型", exception);
        }
    }

    public static void install(Path directory) throws IOException {
        Files.createDirectories(directory);
        Path destination = directory.resolve(PACK_NAME + ".zip");
        Path temporary = Files.createTempFile(directory, PACK_NAME + "-", ".tmp");
        try {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporary))) {
                JsonObject geometry = json("sorceress/models/main.json");
                // 保持已修复的 512 UV 空间，为女仆饰品层补充头部定位点。
                var bones = geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
                for (var element : bones) {
                    JsonObject bone = element.getAsJsonObject();
                    if ("Head".equals(bone.get("name").getAsString())) {
                        JsonObject locators = bone.has("locators") ? bone.getAsJsonObject("locators") : new JsonObject();
                        locators.add("Head", bone.getAsJsonArray("pivot").deepCopy());
                        bone.add("locators", locators);
                    }
                }
                write(zip, "models/main.json", geometry);
                copy(zip, "animations/main.animation.json", "sorceress/animations/main.animation.json");
                copy(zip, "textures/default.png", "textures/entity/sorceress_model.png");
                JsonObject controllers = new JsonObject();
                controllers.addProperty("format_version", "1.19.0");
                JsonObject controllerList = new JsonObject();
                controllerList.add("player.pre_parallel_0", controller("pre_parallel:blink", "pre_parallel:expre",
                        "pre_parallel:hair", "pre_parallel:hair2", "pre_parallel:cloth", "pre_parallel:ear", "pre_parallel:tail"));
                controllerList.add("player.parallel_0", controller("parallel:eyelookat", "parallel:hair",
                        "parallel:hair2", "parallel:tail", "parallel:tail2"));
                controllers.add("animation_controllers", controllerList);
                write(zip, "controller/parallel.animation_controllers.json", controllers);
                copy(zip, "ysm.json", "sorceress/ysm.json");
                writeText(zip, "MODEL-LICENSE.txt", "Xingying model / animation: 再来几斤小莫莫; character design: 虚无的星辰.\n"
                        + "CC BY-NC-SA 4.0 and the commissioning party's special non-commercial adaptation/distribution permission.\n"
                        + "https://creativecommons.org/licenses/by-nc-sa/4.0/\n"
                        + "See Endbound Ember THIRD-PARTY-NOTICES.md, Xingying model section.\n"
                        + "This package contains no YSM program code or built-in models.\n");
            }
            // 内容一致时不改时间戳，避免每次启动都触发 YSM 模型重载。
            if (!Files.exists(destination) || Files.mismatch(temporary, destination) != -1) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static JsonObject controller(String... names) {
        JsonArray animations = new JsonArray();
        for (String name : names) animations.add(name);
        JsonObject state = new JsonObject();
        state.add("animations", animations);
        JsonObject states = new JsonObject();
        states.add("default", state);
        JsonObject controller = new JsonObject();
        controller.add("states", states);
        return controller;
    }

    private static JsonObject json(String resource) throws IOException {
        try (var stream = SorceressYsmModelPack.class.getResourceAsStream("/assets/endbound_ember/" + resource)) {
            if (stream == null) throw new IOException("Missing Xingying resource: " + resource);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static void copy(ZipOutputStream zip, String name, String resource) throws IOException {
        try (var stream = SorceressYsmModelPack.class.getResourceAsStream("/assets/endbound_ember/" + resource)) {
            if (stream == null) throw new IOException("Missing Xingying resource: " + resource);
            ZipEntry entry = new ZipEntry(name);
            entry.setTime(0);
            zip.putNextEntry(entry);
            stream.transferTo(zip);
            zip.closeEntry();
        }
    }

    private static void write(ZipOutputStream zip, String name, JsonObject data) throws IOException {
        writeText(zip, name, data.toString());
    }

    private static void writeText(ZipOutputStream zip, String name, String text) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0);
        zip.putNextEntry(entry);
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
