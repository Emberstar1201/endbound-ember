package com.emberstar.endbounember.client.sorceress;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.world.entity.LivingEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * 星尘魔女的自研模型渲染器：不依赖 YSM / GeckoLib，仅使用原版渲染接口绘制内嵌的星荧模型并播放待机动画。
 * <p>
 * 每帧流程：根据寿命时间求值各并行动画（眨眼、表情、前发摆动、物理头发等），
 * 逐骨骼累加旋转/位移、累乘缩放，再自父到子计算骨骼矩阵并输出所有方块的逐面顶点。
 */
public final class SorceressAnimator {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            EndboundEmber.MODID, "textures/entity/sorceress_model.png");
    private static final String GEOMETRY_PATH = "/assets/endbound_ember/sorceress/models/main.json";
    private static final String ANIMATION_PATH = "/assets/endbound_ember/sorceress/animations/main.animation.json";

    /** 待机演出的并行动画集，顺序对应 YSM 控制器 parallel.animation_controllers.json。 */
    private static final String[] IDLE_ANIMATIONS = {
            "pre_parallel:blink",
            "pre_parallel:expre",
            "pre_parallel:cloth",
            "pre_parallel:ear",
            "pre_parallel:hair",
            "pre_parallel:hair2",
            "parallel:eyelookat",
            "parallel:hair",
            "parallel:hair2"
    };

    /** 用于定位光环的头部骨骼名与偏移：头 pivot 上方 0.45 格、前方 0.10 格。 */
    private static final String HEAD_BONE = "Head";
    private static final float HALO_HEIGHT_BLOCKS = 0.56F;
    private static final float HALO_FORWARD_BLOCKS = 0.10F;

    /** 除待机演出外按实体状态叠加的动作；权重逐帧渐变，避免切换时突然跳姿。 */
    private static final String[] STATE_ANIMATIONS = {"walk", "run", "jump", "sneak", "swim", "ride", "sit", "sleep"};
    /** 原版步行姿态完成一个完整循环约需 9.43 的 limbSwing，对应动画 1 秒，故乘以 0.106 换算。 */
    private static final double LIMB_SWING_TO_ANIM_SECONDS = 0.106;

    /** 女仆坐姿判定由兼容模块注入，避免客户端渲染器直接依赖车万女仆的类。 */
    private static java.util.function.Predicate<LivingEntity> sittingPose = entity -> false;

    private static SorceressAnimator instance;

    private final SorceressGeometry geometry;
    private final SorceressAnimations.Library animations;
    private final WeakHashMap<LivingEntity, EntityState> states = new WeakHashMap<>();
    private final Matrix4f scratchCubeMatrix = new Matrix4f();
    private final Quaternionf scratchQuaternion = new Quaternionf();
    private final SorceressGeometry.Bone headBone;

    private SorceressAnimator() {
        this.geometry = SorceressGeometry.load(GEOMETRY_PATH);
        this.animations = SorceressAnimations.load(ANIMATION_PATH);
        this.headBone = geometry.bonesByName.get(HEAD_BONE);
    }

    /** 加载内嵌的星荧模型与动画；只应在客户端调用，失败时抛出异常由调用方回退到原版模型。 */
    public static synchronized SorceressAnimator getInstance() {
        if (instance == null) {
            instance = new SorceressAnimator();
        }
        return instance;
    }

    /** 注册女仆坐姿判定；传入的判定应对非女仆实体返回 false。 */
    public static void setSittingPoseProvider(java.util.function.Predicate<LivingEntity> provider) {
        sittingPose = provider;
    }

    private static final class EntityState {
        final SorceressMolang molang = new SorceressMolang();
        final float[] rotation;
        final float[] position;
        final float[] scale;
        final Matrix4f[] matrices;
        final Map<String, Float> stateWeights = new java.util.HashMap<>();
        double lastLifeSeconds = -1.0;
        double airSeconds;
        float headYaw;
        float headPitch;

        EntityState(SorceressGeometry geometry) {
            int count = geometry.bones.size();
            this.rotation = new float[count * 3];
            this.position = new float[count * 3];
            this.scale = new float[count * 3];
            this.matrices = new Matrix4f[count];
            for (int i = 0; i < count; i++) {
                this.matrices[i] = new Matrix4f();
            }
        }
    }

    /**
     * 在当前实体的渲染变换栈中绘制模型。
     *
     * @return 本帧的头部骨骼矩阵（模型空间，单位同模型坐标），供外部定位光环等附属物
     */
    public Matrix4f render(LivingEntity entity, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light) {
        EntityState state = states.computeIfAbsent(entity, e -> new EntityState(geometry));
        double ageTicks = entity.tickCount + partialTick;
        double lifeSeconds = ageTicks / 20.0;
        double dt = state.lastLifeSeconds < 0.0 ? 0.05 : Mth.clamp(lifeSeconds - state.lastLifeSeconds, 0.0, 0.1);
        state.lastLifeSeconds = lifeSeconds;

        updateHeadLook(entity, state, partialTick);

        SorceressMolang molang = state.molang;
        molang.beginFrame(0.0, lifeSeconds, entity.walkAnimation.speed(partialTick) * 5.0,
                (entity.getY() - entity.yo) * 20.0,
                Mth.wrapDegrees(entity.yBodyRot - entity.yBodyRotO) * 20.0,
                state.headYaw, state.headPitch);

        Arrays.fill(state.rotation, 0.0F);
        Arrays.fill(state.position, 0.0F);
        Arrays.fill(state.scale, 1.0F);

        for (String animName : IDLE_ANIMATIONS) {
            SorceressAnimations.Animation animation = animations.get(animName);
            if (animation == null) {
                continue;
            }
            double time = animation.timeAt(lifeSeconds);
            molang.setAnimTime(time);
            for (MolangExpression.Expr statement : animation.timeline) {
                statement.eval(molang);
            }
            for (Map.Entry<String, SorceressAnimations.BoneAnim> entry : animation.bones.entrySet()) {
                SorceressGeometry.Bone bone = geometry.bonesByName.get(entry.getKey());
                if (bone == null) {
                    continue;
                }
                SorceressAnimations.BoneAnim boneAnim = entry.getValue();
                int base = bone.index * 3;
                if (boneAnim.rotation != null) {
                    double[] r = boneAnim.rotation.evaluate(time, molang);
                    state.rotation[base] += (float) r[0];
                    state.rotation[base + 1] += (float) r[1];
                    state.rotation[base + 2] += (float) r[2];
                    molang.recordBoneRotation(entry.getKey(), state.rotation[base], state.rotation[base + 1], state.rotation[base + 2]);
                }
                if (boneAnim.position != null) {
                    double[] p = boneAnim.position.evaluate(time, molang);
                    state.position[base] += (float) p[0];
                    state.position[base + 1] += (float) p[1];
                    state.position[base + 2] += (float) p[2];
                }
                if (boneAnim.scale != null) {
                    double[] s = boneAnim.scale.evaluate(time, molang);
                    state.scale[base] *= (float) s[0];
                    state.scale[base + 1] *= (float) s[1];
                    state.scale[base + 2] *= (float) s[2];
                }
            }
        }
        applyStateAnimations(entity, state, molang, lifeSeconds, partialTick, dt);
        molang.advance(dt);

        computeBoneMatrices(state);
        drawGeometry(state, pose, buffers, light);
        return headBone != null ? state.matrices[headBone.index] : new Matrix4f();
    }

    /**
     * 依据实体当前状态叠加行走、奔跑、跳跃、游泳、骑乘、坐下与睡眠动作。
     * 各动作保留独立权重并在帧间平滑过渡，权重为 0 时不参与计算。
     */
    private void applyStateAnimations(LivingEntity entity, EntityState state, SorceressMolang molang,
            double lifeSeconds, float partialTick, double dt) {
        String target = null;
        float targetWeight = 0.0F;
        if (entity.isSleeping()) {
            target = "sleep";
            targetWeight = 1.0F;
        } else if (sittingPose.test(entity)) {
            target = "sit";
            targetWeight = 1.0F;
        } else if (entity.isPassenger()) {
            target = "ride";
            targetWeight = 1.0F;
        } else if (entity.isSwimming()) {
            target = "swim";
            targetWeight = 1.0F;
        } else if (!entity.onGround() && !entity.isNoGravity()) {
            target = "jump";
            targetWeight = 1.0F;
        } else if (entity.isCrouching()) {
            target = "sneak";
            targetWeight = 1.0F;
        } else {
            // 步态强度取自实际水平速度：普通行走即接近满幅度，停下即回落到纯待机。
            // 客户端远端实体主要由位置插值移动，不能用可能为零的 deltaMovement 决定动作幅度。
            float moving = Mth.clamp(entity.walkAnimation.speed(partialTick), 0.0F, 1.0F);
            if (moving > 0.03F) {
                target = entity.isSprinting() || moving > 0.8F ? "run" : "walk";
                targetWeight = Mth.clamp(moving / 0.32F, 0.0F, 1.0F);
            }
        }
        // 魔女常驻悬浮，只有实际播放跳跃时才推进腾空计时。
        state.airSeconds = "jump".equals(target) ? state.airSeconds + dt : 0.0;

        float fade = Mth.clamp((float) (dt * 12.0), 0.0F, 1.0F);
        for (String name : STATE_ANIMATIONS) {
            float goal = name.equals(target) ? targetWeight : 0.0F;
            float weight = state.stateWeights.getOrDefault(name, 0.0F);
            weight += (goal - weight) * fade;
            if (weight < 0.002F) {
                weight = 0.0F;
            }
            state.stateWeights.put(name, weight);
            if (weight <= 0.0F) {
                continue;
            }
            SorceressAnimations.Animation animation = animations.get(name);
            if (animation == null) {
                continue;
            }
            double time;
            if (name.equals("walk") || name.equals("run")) {
                // 用原版步态相位驱动摆动，落步与移动距离同步，避免固定频率造成的滑步。
                time = entity.walkAnimation.position(partialTick) * LIMB_SWING_TO_ANIM_SECONDS;
            } else if (name.equals("jump")) {
                // 跳跃只播放一次并停在空中姿态，不做循环。
                time = Math.min(state.airSeconds, Math.max(0.0, animation.length - 0.02));
            } else {
                time = lifeSeconds;
            }
            double animTime = name.equals("jump") ? time : animation.timeAt(time);
            molang.setAnimTime(animTime);
            for (MolangExpression.Expr statement : animation.timeline) {
                statement.eval(molang);
            }
            for (Map.Entry<String, SorceressAnimations.BoneAnim> entry : animation.bones.entrySet()) {
                SorceressGeometry.Bone bone = geometry.bonesByName.get(entry.getKey());
                if (bone == null) {
                    continue;
                }
                SorceressAnimations.BoneAnim boneAnim = entry.getValue();
                int base = bone.index * 3;
                if (boneAnim.rotation != null) {
                    double[] r = boneAnim.rotation.evaluate(animTime, molang);
                    state.rotation[base] += (float) r[0] * weight;
                    state.rotation[base + 1] += (float) r[1] * weight;
                    state.rotation[base + 2] += (float) r[2] * weight;
                }
                if (boneAnim.position != null) {
                    double[] p = boneAnim.position.evaluate(animTime, molang);
                    state.position[base] += (float) p[0] * weight;
                    state.position[base + 1] += (float) p[1] * weight;
                    state.position[base + 2] += (float) p[2] * weight;
                }
                if (boneAnim.scale != null) {
                    // 缩放以 1 为基准按权重插值，避免未满权重时整体缩小。
                    double[] s = boneAnim.scale.evaluate(animTime, molang);
                    state.scale[base] *= (float) (1.0D + (s[0] - 1.0D) * weight);
                    state.scale[base + 1] *= (float) (1.0D + (s[1] - 1.0D) * weight);
                    state.scale[base + 2] *= (float) (1.0D + (s[2] - 1.0D) * weight);
                }
            }
        }
    }

    /** 头部骨骼 pivot（模型坐标），用于把光环放在头顶上方。 */
    public float[] headPivot() {
        return headBone != null ? headBone.pivot : new float[] {0.0F, 32.0F, 0.0F};
    }

    public float haloHeightBlocks() {
        return HALO_HEIGHT_BLOCKS;
    }

    public float haloForwardBlocks() {
        return HALO_FORWARD_BLOCKS;
    }

    public static float modelScale() {
        return SorceressGeometry.MODEL_SCALE;
    }

    /** 让魔女的视线与头发偏航跟随最近玩家；没有玩家时缓慢回到正中。 */
    private void updateHeadLook(LivingEntity entity, EntityState state, float partialTick) {
        Player nearest = null;
        double bestDistance = 16.0 * 16.0;
        for (Player player : entity.level().players()) {
            if (!player.isAlive() || player.isSpectator()) {
                continue;
            }
            double distance = player.distanceToSqr(entity);
            if (distance < bestDistance) {
                bestDistance = distance;
                nearest = player;
            }
        }
        float targetYaw = 0.0F;
        float targetPitch = 0.0F;
        if (nearest != null) {
            double dx = nearest.getX() - entity.getX();
            double dz = nearest.getZ() - entity.getZ();
            double dy = nearest.getEyeY() - (entity.getY() + 1.5D);
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            float wantedYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
            targetYaw = Mth.clamp(Mth.wrapDegrees(wantedYaw - entity.getYRot()), -50.0F, 50.0F);
            targetPitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(dy, horizontal)), -30.0F, 30.0F);
        }
        float smooth = 0.25F;
        state.headYaw += (targetYaw - state.headYaw) * smooth;
        state.headPitch += (targetPitch - state.headPitch) * smooth;
    }

    /** 自父到子计算骨骼矩阵：M = parentM * T(pivot) * T(pos) * R * S * T(-pivot)。 */
    private void computeBoneMatrices(EntityState state) {
        List<SorceressGeometry.Bone> bones = geometry.bones;
        for (int i = 0; i < bones.size(); i++) {
            SorceressGeometry.Bone bone = bones.get(i);
            Matrix4f matrix = state.matrices[i];
            if (bone.parent != null) {
                matrix.set(state.matrices[bone.parent.index]);
            } else {
                matrix.identity();
            }
            float px = bone.pivot[0];
            float py = bone.pivot[1];
            float pz = bone.pivot[2];
            int base = i * 3;
            matrix.translate(px, py, pz);
            matrix.translate(state.position[base], state.position[base + 1], state.position[base + 2]);
            float rx = (bone.rotation[0] + state.rotation[base]) * Mth.DEG_TO_RAD;
            float ry = (bone.rotation[1] + state.rotation[base + 1]) * Mth.DEG_TO_RAD;
            float rz = (bone.rotation[2] + state.rotation[base + 2]) * Mth.DEG_TO_RAD;
            if (rx != 0.0F || ry != 0.0F || rz != 0.0F) {
                // 女仆实现先镜像 X，再将原始角度转为 (-x,-y,+z)。
                // 此处保留源文件顶点坐标，等价变换为 (-x,+y,-z)，旋转顺序仍为 ZYX。
                scratchQuaternion.rotationZYX(-rz, ry, -rx);
                matrix.rotate(scratchQuaternion);
            }
            float sx = state.scale[base];
            float sy = state.scale[base + 1];
            float sz = state.scale[base + 2];
            if (sx != 1.0F || sy != 1.0F || sz != 1.0F) {
                matrix.scale(sx, sy, sz);
            }
            matrix.translate(-px, -py, -pz);
        }
    }

    private void drawGeometry(EntityState state, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        List<SorceressGeometry.Bone> bones = geometry.bones;
        pose.pushPose();
        pose.scale(SorceressGeometry.MODEL_SCALE, SorceressGeometry.MODEL_SCALE, SorceressGeometry.MODEL_SCALE);
        for (int i = 0; i < bones.size(); i++) {
            SorceressGeometry.Bone bone = bones.get(i);
            if (bone.cubes.isEmpty()) {
                continue;
            }
            int base = i * 3;
            // 缩放为 0 的骨骼（如默认隐藏的尾巴/兽耳）整根跳过
            if (state.scale[base] == 0.0F || state.scale[base + 1] == 0.0F || state.scale[base + 2] == 0.0F) {
                continue;
            }
            Matrix4f boneMatrix = state.matrices[i];
            for (SorceressGeometry.Cube cube : bone.cubes) {
                Matrix4f cubeMatrix = boneMatrix;
                if (cube.hasRotation) {
                    scratchCubeMatrix.set(boneMatrix);
                    scratchCubeMatrix.translate(cube.pivot[0], cube.pivot[1], cube.pivot[2]);
                    float rx = cube.rotation[0] * Mth.DEG_TO_RAD;
                    float ry = cube.rotation[1] * Mth.DEG_TO_RAD;
                    float rz = cube.rotation[2] * Mth.DEG_TO_RAD;
                    // 方块局部旋转与骨骼使用同一套坐标转换，避免衣饰、发饰绕错方向。
                    scratchQuaternion.rotationZYX(-rz, ry, -rx);
                    scratchCubeMatrix.rotate(scratchQuaternion);
                    scratchCubeMatrix.translate(-cube.pivot[0], -cube.pivot[1], -cube.pivot[2]);
                    cubeMatrix = scratchCubeMatrix;
                }
                pose.pushPose();
                pose.mulPose(cubeMatrix);
                PoseStack.Pose last = pose.last();
                for (SorceressGeometry.Face face : cube.faces) {
                    for (int v = 0; v < 4; v++) {
                        int pi = v * 3;
                        int ui = v * 2;
                        consumer.addVertex(last, face.positions[pi], face.positions[pi + 1], face.positions[pi + 2])
                                .setColor(255, 255, 255, 255)
                                .setUv(face.uvs[ui], face.uvs[ui + 1])
                                .setOverlay(OverlayTexture.NO_OVERLAY)
                                .setLight(light)
                                .setNormal(last, face.nx, face.ny, face.nz);
                    }
                }
                pose.popPose();
            }
        }
        pose.popPose();
    }
}
