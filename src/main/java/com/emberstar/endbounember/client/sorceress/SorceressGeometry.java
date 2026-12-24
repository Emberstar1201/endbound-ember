package com.emberstar.endbounember.client.sorceress;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 星荧模型的 Bedrock 几何数据：解析 models/main.json，预计算每个方块的 6 个面顶点（模型单位，16 单位为 1 格）
 * 与归一化 UV，渲染阶段只做矩阵变换与顶点输出。
 * <p>
 * 坐标系：Y 向上，-Z 为正面；每个面的顶点顺序为「左上、左下、右下、右上」（从外侧看逆时针），
 * 保证法线朝外且与原模型贴图方向一致。
 */
final class SorceressGeometry {
    /** 贴图裁剪为 1024×1024（原图 4000×4000 的左上角），对应 UV 单位空间 0..512。 */
    static final float UV_DENOMINATOR = 512.0F;
    /** ysm.json 中 height_scale = 0.7，Bedrock 16 单位为 1 格。 */
    static final float MODEL_SCALE = 0.7F / 16.0F;

    private static final Map<String, float[][]> FACE_BASES = Map.of(
            "north", new float[][] {{0, 0, -1}, {-1, 0, 0}, {0, 1, 0}},
            "south", new float[][] {{0, 0, 1}, {1, 0, 0}, {0, 1, 0}},
            "east", new float[][] {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}},
            "west", new float[][] {{-1, 0, 0}, {0, 0, 1}, {0, 1, 0}},
            "up", new float[][] {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}},
            "down", new float[][] {{0, -1, 0}, {-1, 0, 0}, {0, 0, -1}});

    private static final String[] FACE_NAMES = {"north", "south", "east", "west", "up", "down"};

    final List<Bone> bones = new ArrayList<>();
    final Map<String, Bone> bonesByName = new HashMap<>();

    static final class Bone {
        final String name;
        final String parentName;
        final float[] pivot;
        final float[] rotation;
        final List<Cube> cubes;
        Bone parent;
        int index;

        Bone(String name, String parentName, float[] pivot, float[] rotation, List<Cube> cubes) {
            this.name = name;
            this.parentName = parentName;
            this.pivot = pivot;
            this.rotation = rotation;
            this.cubes = cubes;
            this.index = -1;
        }
    }

    static final class Cube {
        final boolean hasRotation;
        final float[] pivot;
        final float[] rotation;
        final List<Face> faces;

        Cube(boolean hasRotation, float[] pivot, float[] rotation, List<Face> faces) {
            this.hasRotation = hasRotation;
            this.pivot = pivot;
            this.rotation = rotation;
            this.faces = faces;
        }
    }

    static final class Face {
        /** 4 个顶点 × 3 坐标，顺序：左上、左下、右下、右上 */
        final float[] positions;
        /** 4 个顶点 × 2 归一化 UV，顺序同上 */
        final float[] uvs;
        final float nx;
        final float ny;
        final float nz;

        Face(float[] positions, float[] uvs, float nx, float ny, float nz) {
            this.positions = positions;
            this.uvs = uvs;
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
        }
    }

    private SorceressGeometry() {
    }

    static SorceressGeometry load(String resourcePath) {
        try (InputStream in = SorceressGeometry.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalStateException("找不到星荧模型资源: " + resourcePath);
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            SorceressGeometry geometry = new SorceressGeometry();
            geometry.parse(root);
            return geometry;
        } catch (Exception e) {
            throw new IllegalStateException("加载星荧模型几何失败: " + resourcePath, e);
        }
    }

    private void parse(JsonObject root) {
        JsonArray geometryArray = root.getAsJsonArray("minecraft:geometry");
        JsonArray boneArray = geometryArray.get(0).getAsJsonObject().getAsJsonArray("bones");
        for (JsonElement element : boneArray) {
            JsonObject boneObject = element.getAsJsonObject();
            String name = boneObject.get("name").getAsString();
            String parent = boneObject.has("parent") ? boneObject.get("parent").getAsString() : null;
            float[] pivot = readVec3(boneObject, "pivot", 0.0F, 0.0F, 0.0F);
            float[] rotation = readVec3(boneObject, "rotation", 0.0F, 0.0F, 0.0F);
            List<Cube> cubes = new ArrayList<>();
            if (boneObject.has("cubes")) {
                for (JsonElement cubeElement : boneObject.getAsJsonArray("cubes")) {
                    cubes.add(parseCube(cubeElement.getAsJsonObject()));
                }
            }
            Bone bone = new Bone(name, parent, pivot, rotation, cubes);
            bones.add(bone);
            bonesByName.put(name, bone);
        }
        // 解析父子关系，并按父在前子的顺序重排索引，渲染时顺序遍历即可
        for (Bone bone : bones) {
            if (bone.parentName != null) {
                bone.parent = bonesByName.get(bone.parentName);
            }
        }
        List<Bone> ordered = new ArrayList<>(bones.size());
        for (Bone bone : bones) {
            addInOrder(bone, ordered);
        }
        bones.clear();
        bones.addAll(ordered);
        for (int i = 0; i < bones.size(); i++) {
            bones.get(i).index = i;
        }
    }

    private void addInOrder(Bone bone, List<Bone> ordered) {
        if (bone.index >= 0) {
            return;
        }
        if (bone.parent != null) {
            addInOrder(bone.parent, ordered);
        }
        bone.index = ordered.size(); // 先占位防止循环父级
        ordered.add(bone);
    }

    private Cube parseCube(JsonObject cubeObject) {
        float[] origin = readVec3(cubeObject, "origin", 0.0F, 0.0F, 0.0F);
        float[] size = readVec3(cubeObject, "size", 0.0F, 0.0F, 0.0F);
        float inflate = cubeObject.has("inflate") ? cubeObject.get("inflate").getAsFloat() : 0.0F;
        boolean mirror = cubeObject.has("mirror") && cubeObject.get("mirror").getAsBoolean();
        boolean hasRotation = cubeObject.has("rotation");
        float[] pivot = readVec3(cubeObject, "pivot", 0.0F, 0.0F, 0.0F);
        float[] rotation = readVec3(cubeObject, "rotation", 0.0F, 0.0F, 0.0F);

        List<Face> faces = new ArrayList<>(6);
        JsonElement uvElement = cubeObject.get("uv");
        if (uvElement != null && uvElement.isJsonObject()) {
            JsonObject faceMap = uvElement.getAsJsonObject();
            for (String faceName : FACE_NAMES) {
                JsonElement faceElement = faceMap.get(faceName);
                if (faceElement == null) {
                    continue;
                }
                JsonObject faceObject = faceElement.getAsJsonObject();
                JsonArray uv = faceObject.getAsJsonArray("uv");
                JsonArray uvSize = faceObject.getAsJsonArray("uv_size");
                faces.add(buildFace(faceName, origin, size, inflate, mirror,
                        uv.get(0).getAsFloat(), uv.get(1).getAsFloat(),
                        uvSize.get(0).getAsFloat(), uvSize.get(1).getAsFloat()));
            }
        } else if (uvElement != null && uvElement.isJsonArray()) {
            float u = uvElement.getAsJsonArray().get(0).getAsFloat();
            float v = uvElement.getAsJsonArray().get(1).getAsFloat();
            float w = size[0];
            float h = size[1];
            float d = size[2];
            // 标准盒式展开：中间一行依次为 east / north / west / south，上方两格为 up / down
            float[][] regions = new float[6][];
            regions[0] = new float[] {u + d, v + d, w, h};          // north
            regions[1] = new float[] {u + d + w + d, v + d, w, h};  // south
            regions[2] = new float[] {u, v + d, d, h};              // east
            regions[3] = new float[] {u + d + w, v + d, d, h};      // west
            regions[4] = new float[] {u + d, v, w, d};              // up
            regions[5] = new float[] {u + d + w, v, w, d};          // down
            if (mirror) {
                float[] temp = regions[2];
                regions[2] = regions[3];
                regions[3] = temp;
            }
            for (int i = 0; i < FACE_NAMES.length; i++) {
                float[] region = regions[i];
                faces.add(buildFace(FACE_NAMES[i], origin, size, inflate, mirror,
                        region[0], region[1], region[2], region[3]));
            }
        }
        return new Cube(hasRotation, pivot, rotation, faces);
    }

    private Face buildFace(String faceName, float[] origin, float[] size, float inflate, boolean mirror,
            float u, float v, float uvW, float uvH) {
        float[][] base = FACE_BASES.get(faceName);
        float[] normal = base[0];
        float[] right = base[1];
        float[] up = base[2];

        float x0 = origin[0] - inflate;
        float y0 = origin[1] - inflate;
        float z0 = origin[2] - inflate;
        float x1 = origin[0] + size[0] + inflate;
        float y1 = origin[1] + size[1] + inflate;
        float z1 = origin[2] + size[2] + inflate;

        float[] cubeCenter = {(x0 + x1) * 0.5F, (y0 + y1) * 0.5F, (z0 + z1) * 0.5F};
        float[] half = {(x1 - x0) * 0.5F, (y1 - y0) * 0.5F, (z1 - z0) * 0.5F};
        float faceCenterX = cubeCenter[0] + normal[0] * half[0];
        float faceCenterY = cubeCenter[1] + normal[1] * half[1];
        float faceCenterZ = cubeCenter[2] + normal[2] * half[2];
        float halfRight = Math.abs(right[0]) * half[0] + Math.abs(right[1]) * half[1] + Math.abs(right[2]) * half[2];
        float halfUp = Math.abs(up[0]) * half[0] + Math.abs(up[1]) * half[1] + Math.abs(up[2]) * half[2];

        // 顶点顺序：左上 / 左下 / 右下 / 右上（从外侧看逆时针）
        float[] signsR = {-1.0F, -1.0F, 1.0F, 1.0F};
        float[] signsU = {1.0F, -1.0F, -1.0F, 1.0F};
        float[][] texCoords = mirror
                ? new float[][] {{u + uvW, v}, {u + uvW, v + uvH}, {u, v + uvH}, {u, v}}
                : new float[][] {{u, v}, {u, v + uvH}, {u + uvW, v + uvH}, {u + uvW, v}};

        float[] positions = new float[12];
        float[] uvs = new float[8];
        for (int i = 0; i < 4; i++) {
            float r = signsR[i] * halfRight;
            float t = signsU[i] * halfUp;
            positions[i * 3] = faceCenterX + right[0] * r + up[0] * t;
            positions[i * 3 + 1] = faceCenterY + right[1] * r + up[1] * t;
            positions[i * 3 + 2] = faceCenterZ + right[2] * r + up[2] * t;
            uvs[i * 2] = texCoords[i][0] / UV_DENOMINATOR;
            uvs[i * 2 + 1] = texCoords[i][1] / UV_DENOMINATOR;
        }
        return new Face(positions, uvs, normal[0], normal[1], normal[2]);
    }

    private static float[] readVec3(JsonObject object, String key, float defX, float defY, float defZ) {
        if (!object.has(key)) {
            return new float[] {defX, defY, defZ};
        }
        JsonArray array = object.getAsJsonArray(key);
        return new float[] {array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()};
    }
}
