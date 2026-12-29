package com.emberstar.endbounember.compat.tlm;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** 将星荧接入女仆原生 Gecko 模型包，不再拦截实体渲染。 */
public final class SorceressMaidModelPack {
    private SorceressMaidModelPack() {}

    public static void install() {
        Path root = FMLPaths.GAMEDIR.get().resolve("tlm_custom_pack/endbound_ember_xingying");
        try {
            copy(root, "sorceress/models/main.json", "models/entity/xingying.json");
            copy(root, "textures/entity/sorceress_model.png", "textures/entity/xingying.png");

            JsonObject animations;
            try (var stream = SorceressMaidModelPack.class.getResourceAsStream(
                    "/assets/endbound_ember/sorceress/animations/main.animation.json")) {
                if (stream == null) throw new IOException("Missing Xingying animation resource");
                animations = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            JsonObject source = animations.getAsJsonObject("animations");
            JsonObject mapped = new JsonObject();
            // 原生状态机直接识别 walk/run/sit 等名称；自定义命名的并行动作必须绑定到编号槽。
            // 不加载依赖 YSM 噪声与高频脚本积分的头发/尾巴物理，避免半兼容脚本破坏姿态。
            source.entrySet().stream()
                    .filter(entry -> !entry.getKey().contains(":") && !entry.getKey().startsWith("---"))
                    .forEach(entry -> mapped.add(entry.getKey(), entry.getValue()));
            String[] before = {"pre_parallel:blink", "pre_parallel:expre", "pre_parallel:cloth", "pre_parallel:ear"};
            for (int i = 0; i < before.length; i++) {
                mapped.add("pre_parallel" + i, source.get(before[i]));
            }
            mapped.add("parallel0", source.get("parallel:eyelookat"));
            animations.add("animations", mapped);
            write(root, "assets/endbound_ember/animation/xingying.animation.json", animations);

            JsonObject model = new JsonObject();
            model.addProperty("model_id", SorceressSoulCharm.MODEL_ID);
            model.addProperty("is_gecko", true);
            model.addProperty("render_entity_scale", 0.7);
            model.addProperty("show_backpack", false);
            JsonArray animationFiles = new JsonArray();
            animationFiles.add("endbound_ember:animation/xingying.animation.json");
            model.add("animation", animationFiles);
            JsonArray models = new JsonArray();
            models.add(model);
            JsonObject pack = new JsonObject();
            pack.addProperty("pack_name", "Endbound Ember - 星荧");
            pack.addProperty("version", "1.0.0");
            pack.add("model_list", models);
            write(root, "assets/endbound_ember/maid_model.json", pack);

            JsonObject metadata = new JsonObject();
            JsonObject info = new JsonObject();
            info.addProperty("pack_format", 34);
            info.addProperty("description", "Endbound Ember Xingying maid model");
            metadata.add("pack", info);
            write(root, "pack.mcmeta", metadata);
        } catch (IOException exception) {
            throw new IllegalStateException("无法安装星荧女仆模型包", exception);
        }
    }

    private static void copy(Path root, String source, String target) throws IOException {
        Path destination = root.resolve("assets/endbound_ember/" + target);
        Files.createDirectories(destination.getParent());
        try (var stream = SorceressMaidModelPack.class.getResourceAsStream("/assets/endbound_ember/" + source)) {
            if (stream == null) throw new IOException("Missing Xingying resource: " + source);
            Files.copy(stream, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void write(Path root, String name, JsonObject json) throws IOException {
        Path destination = root.resolve(name);
        Files.createDirectories(destination.getParent());
        Files.writeString(destination, json.toString(), StandardCharsets.UTF_8);
    }
}
