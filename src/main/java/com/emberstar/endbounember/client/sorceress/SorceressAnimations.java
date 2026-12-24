package com.emberstar.endbounember.client.sorceress;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 星荧模型的 Bedrock 动画库：解析 main.animation.json 中待机演出用到的 pre_parallel / parallel 动画。
 * <p>
 * 骨骼通道支持两种写法：固定的逐分量 Molang 表达式（如 {@code ["v.HairSO", 0, "v.HairYawSO"]}），
 * 或按时间排列的关键帧（线性插值）。动画旋转/位移与模型基础姿态相加，缩放做乘法叠加。
 */
final class SorceressAnimations {
    private SorceressAnimations() {
    }

    static final class Library {
        private final Map<String, Animation> animations;

        private Library(Map<String, Animation> animations) {
            this.animations = animations;
        }

        Animation get(String name) {
            return animations.get(name);
        }
    }

    static final class Animation {
        final String name;
        final boolean loop;
        final float length;
        final Map<String, BoneAnim> bones = new LinkedHashMap<>();
        final List<MolangExpression.Expr> timeline = new ArrayList<>();

        Animation(String name, boolean loop, float length) {
            this.name = name;
            this.loop = loop;
            this.length = length;
        }

        /** 按循环/限幅规则求当前动画时间（秒）。 */
        double timeAt(double lifeSeconds) {
            if (loop && length > 0.0F) {
                return lifeSeconds % length;
            }
            if (length > 0.0F) {
                return Math.min(lifeSeconds, length);
            }
            return lifeSeconds;
        }
    }

    static final class BoneAnim {
        Channel rotation;
        Channel position;
        Channel scale;
    }

    static final class Keyframe {
        final float time;
        final MolangExpression.Expr[] components;

        Keyframe(float time, MolangExpression.Expr[] components) {
            this.time = time;
            this.components = components;
        }
    }

    static final class Channel {
        private final MolangExpression.Expr[] fixed;
        private final Keyframe[] keyframes;

        private Channel(MolangExpression.Expr[] fixed, Keyframe[] keyframes) {
            this.fixed = fixed;
            this.keyframes = keyframes;
        }

        double[] evaluate(double time, MolangExpression.Context ctx) {
            if (fixed != null) {
                return new double[] {
                        MolangExpression.number(fixed[0].eval(ctx)),
                        MolangExpression.number(fixed[1].eval(ctx)),
                        MolangExpression.number(fixed[2].eval(ctx))};
            }
            int count = keyframes.length;
            if (count == 0) {
                return new double[3];
            }
            if (count == 1 || time <= keyframes[0].time) {
                return evaluateKeyframe(keyframes[0], ctx);
            }
            if (time >= keyframes[count - 1].time) {
                return evaluateKeyframe(keyframes[count - 1], ctx);
            }
            for (int i = 0; i < count - 1; i++) {
                Keyframe a = keyframes[i];
                Keyframe b = keyframes[i + 1];
                if (time <= b.time) {
                    double[] va = evaluateKeyframe(a, ctx);
                    double[] vb = evaluateKeyframe(b, ctx);
                    float span = b.time - a.time;
                    double f = span <= 0.0F ? 1.0 : (time - a.time) / span;
                    return new double[] {
                            va[0] + (vb[0] - va[0]) * f,
                            va[1] + (vb[1] - va[1]) * f,
                            va[2] + (vb[2] - va[2]) * f};
                }
            }
            return evaluateKeyframe(keyframes[count - 1], ctx);
        }

        private static double[] evaluateKeyframe(Keyframe frame, MolangExpression.Context ctx) {
            return new double[] {
                    MolangExpression.number(frame.components[0].eval(ctx)),
                    MolangExpression.number(frame.components[1].eval(ctx)),
                    MolangExpression.number(frame.components[2].eval(ctx))};
        }
    }

    static Library load(String resourcePath) {
        try (InputStream in = SorceressAnimations.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalStateException("找不到星荧动画资源: " + resourcePath);
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject animationMap = root.getAsJsonObject("animations");
            Map<String, Animation> animations = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : animationMap.entrySet()) {
                animations.put(entry.getKey(), parseAnimation(entry.getKey(), entry.getValue().getAsJsonObject()));
            }
            return new Library(animations);
        } catch (Exception e) {
            throw new IllegalStateException("加载星荧动画失败: " + resourcePath, e);
        }
    }

    private static Animation parseAnimation(String name, JsonObject object) {
        boolean loop = object.has("loop") && object.get("loop").getAsBoolean();
        float length = object.has("animation_length") ? object.get("animation_length").getAsFloat() : 0.0F;
        Animation animation = new Animation(name, loop, length);
        if (object.has("timeline") && object.get("timeline").isJsonObject()) {
            parseTimeline(object.getAsJsonObject("timeline"), animation);
        }
        if (object.has("bones") && object.get("bones").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("bones").entrySet()) {
                JsonObject boneObject = entry.getValue().getAsJsonObject();
                BoneAnim boneAnim = new BoneAnim();
                if (boneObject.has("rotation")) {
                    boneAnim.rotation = parseChannel(boneObject.get("rotation"), false);
                }
                if (boneObject.has("position")) {
                    boneAnim.position = parseChannel(boneObject.get("position"), false);
                }
                if (boneObject.has("scale")) {
                    boneAnim.scale = parseChannel(boneObject.get("scale"), true);
                }
                animation.bones.put(entry.getKey(), boneAnim);
            }
        }
        return animation;
    }

    private static void parseTimeline(JsonObject timeline, Animation animation) {
        List<Map.Entry<String, JsonElement>> entries = new ArrayList<>(timeline.entrySet());
        entries.sort(Comparator.comparingDouble(e -> parseTime(e.getKey())));
        for (Map.Entry<String, JsonElement> entry : entries) {
            JsonElement value = entry.getValue();
            if (value.isJsonArray()) {
                for (JsonElement statement : value.getAsJsonArray()) {
                    if (statement.isJsonPrimitive()) {
                        animation.timeline.addAll(MolangExpression.compileProgram(statement.getAsString()));
                    }
                }
            } else if (value.isJsonPrimitive()) {
                animation.timeline.addAll(MolangExpression.compileProgram(value.getAsString()));
            }
        }
    }

    private static Channel parseChannel(JsonElement element, boolean scale) {
        if (element.isJsonArray() || element.isJsonPrimitive()) {
            return new Channel(parseComponents(element, scale), null);
        }
        JsonObject keyframeMap = element.getAsJsonObject();
        List<Keyframe> frames = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : keyframeMap.entrySet()) {
            float time = parseTime(entry.getKey());
            JsonElement value = entry.getValue();
            if (value.isJsonObject()) {
                JsonObject keyObject = value.getAsJsonObject();
                JsonElement components = keyObject.has("post") ? keyObject.get("post")
                        : keyObject.has("pre") ? keyObject.get("pre") : null;
                frames.add(new Keyframe(time, components != null ? parseComponents(components, scale) : zeroComponents()));
            } else {
                frames.add(new Keyframe(time, parseComponents(value, scale)));
            }
        }
        frames.sort(Comparator.comparingDouble(frame -> frame.time));
        return new Channel(null, frames.toArray(new Keyframe[0]));
    }

    private static MolangExpression.Expr[] parseComponents(JsonElement element, boolean scale) {
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            MolangExpression.Expr[] out = new MolangExpression.Expr[3];
            for (int i = 0; i < 3; i++) {
                out[i] = i < array.size() ? parsePrimitive(array.get(i), 0.0) : MolangExpression.constant(0.0);
            }
            return out;
        }
        MolangExpression.Expr scalar = parsePrimitive(element, 0.0);
        if (scale) {
            return new MolangExpression.Expr[] {scalar, scalar, scalar};
        }
        return new MolangExpression.Expr[] {scalar, MolangExpression.constant(0.0), MolangExpression.constant(0.0)};
    }

    private static MolangExpression.Expr parsePrimitive(JsonElement element, double fallback) {
        if (element == null || element.isJsonNull()) {
            return MolangExpression.constant(fallback);
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String text = element.getAsString();
            if (text.isBlank()) {
                return MolangExpression.constant(fallback);
            }
            return MolangExpression.compileExpression(text);
        }
        return MolangExpression.constant(element.getAsDouble());
    }

    private static MolangExpression.Expr[] zeroComponents() {
        return new MolangExpression.Expr[] {
                MolangExpression.constant(0.0), MolangExpression.constant(0.0), MolangExpression.constant(0.0)};
    }

    private static float parseTime(String key) {
        return Float.parseFloat(key.trim());
    }
}
