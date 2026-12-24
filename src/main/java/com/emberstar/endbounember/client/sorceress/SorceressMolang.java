package com.emberstar.endbounember.client.sorceress;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.util.Mth;
import org.lwjgl.stb.STBPerlin;

/**
 * 星荧模型待机演出使用的 Molang 运行环境：变量表、query/ysm 动态量、一阶/二阶平滑滤波与 Perlin 噪声。
 * <p>
 * 一阶/二阶滤波与 {@code ysm.first_order} / {@code ysm.second_order} 保持与万法皆通所用 YSM 实现一致，
 * 这样头发、呆毛等物理链在待机时的手感与原模型一致。
 */
final class SorceressMolang implements MolangExpression.Context {
    private final Map<String, Double> variables = new HashMap<>();
    private final Map<String, FirstOrder> firstOrders = new HashMap<>();
    private final Map<String, SecondOrder> secondOrders = new HashMap<>();
    /** 当前帧各骨骼动画旋转（用于 ysm.bone_rot） */
    private final Map<String, double[]> boneRotations = new HashMap<>();

    /** 本帧动态量 */
    private double animTime;
    private double lifeTime;
    private double groundSpeed;
    private double verticalSpeed;
    private double yawSpeed;
    private double headYaw;
    private double headPitch;

    SorceressMolang() {
        // 星荧默认外观配置：无耳朵 / 无尾巴 / 完整服装 / 默认表情
        variables.put("v.roaming.expre", 0.0);
        variables.put("v.roaming.bs", 0.0);
        variables.put("v.roaming.shoe", 0.0);
        variables.put("v.roaming.tail", 0.0);
        variables.put("v.roaming.ear", 0.0);
    }

    /** 切换当前求值的动画（每个动画有自己的 q.anim_time）。 */
    void setAnimTime(double animTime) {
        this.animTime = animTime;
    }

    void beginFrame(double animTime, double lifeTime, double groundSpeed, double verticalSpeed,
            double yawSpeed, double headYaw, double headPitch) {
        this.animTime = animTime;
        this.lifeTime = lifeTime;
        this.groundSpeed = groundSpeed;
        this.verticalSpeed = verticalSpeed;
        this.yawSpeed = yawSpeed;
        this.headYaw = headYaw;
        this.headPitch = headPitch;
        this.boneRotations.clear();
    }

    /** 帧末推进所有物理滤波（dt 为帧间隔秒数，需已限幅）。 */
    void advance(double dt) {
        if (dt <= 0.0) {
            return;
        }
        for (FirstOrder filter : firstOrders.values()) {
            filter.advance((float) dt);
        }
        for (SecondOrder filter : secondOrders.values()) {
            filter.advance((float) dt);
        }
    }

    void recordBoneRotation(String boneName, double x, double y, double z) {
        boneRotations.put(boneName, new double[] {x, y, z});
    }

    @Override
    public Object getVar(String name) {
        if (name.startsWith("v.")) {
            return variables.get(name);
        }
        return switch (name) {
            case "query.anim_time", "q.anim_time" -> animTime;
            case "query.life_time" -> lifeTime;
            case "query.ground_speed" -> groundSpeed;
            case "query.vertical_speed" -> verticalSpeed;
            case "query.yaw_speed" -> yawSpeed;
            case "query.time_stamp" -> lifeTime;
            case "ysm.head_yaw" -> headYaw;
            case "ysm.head_pitch" -> headPitch;
            case "ysm.input_vertical" -> 0.0;
            default -> null;
        };
    }

    @Override
    public void setVar(String name, double value) {
        variables.put(name, value);
    }

    @Override
    public double randomBetween(double min, double max) {
        if (max <= min) {
            return min;
        }
        return min + ThreadLocalRandom.current().nextDouble() * (max - min);
    }

    @Override
    public Object call(String function, List<Object> args) {
        switch (function) {
            case "math.abs":
                return Math.abs(arg(args, 0));
            case "math.sin":
                return Math.sin(arg(args, 0));
            case "math.cos":
                return Math.cos(arg(args, 0));
            case "math.tan":
                return Math.tan(arg(args, 0));
            case "math.asin":
                return Math.asin(clamp(arg(args, 0), -1.0, 1.0));
            case "math.acos":
                return Math.acos(clamp(arg(args, 0), -1.0, 1.0));
            case "math.atan":
                return Math.atan(arg(args, 0));
            case "math.atan2":
                return Math.atan2(arg(args, 0), arg(args, 1));
            case "math.sqrt":
                return Math.sqrt(Math.max(0.0, arg(args, 0)));
            case "math.pow":
                return Math.pow(arg(args, 0), arg(args, 1));
            case "math.exp":
                return Math.exp(arg(args, 0));
            case "math.log":
                return Math.log(Math.max(1.0e-9, arg(args, 0)));
            case "math.floor":
                return Math.floor(arg(args, 0));
            case "math.ceil":
                return Math.ceil(arg(args, 0));
            case "math.round":
                return (double) Math.round(arg(args, 0));
            case "math.trunc":
                return (double) (long) arg(args, 0);
            case "math.sign":
                return Math.signum(arg(args, 0));
            case "math.mod":
                return mod(arg(args, 0), arg(args, 1));
            case "math.min":
                return Math.min(arg(args, 0), arg(args, 1));
            case "math.max":
                return Math.max(arg(args, 0), arg(args, 1));
            case "math.clamp":
                return clamp(arg(args, 0), arg(args, 1), arg(args, 2));
            case "math.lerp":
                return arg(args, 0) + (arg(args, 1) - arg(args, 0)) * arg(args, 2);
            case "math.random":
                if (args.size() >= 2) {
                    return randomBetween(arg(args, 0), arg(args, 1));
                }
                return ThreadLocalRandom.current().nextDouble();
            case "math.random_integer":
                return randomInteger(arg(args, 0), arg(args, 1));
            case "ysm.first_order":
                return firstOrder(String.valueOf(args.get(0)), arg(args, 1), args.size() > 2 ? arg(args, 2) : 1.0);
            case "ysm.second_order":
                return secondOrder(String.valueOf(args.get(0)), arg(args, 1),
                        args.size() > 2 ? arg(args, 2) : 1.0,
                        args.size() > 3 ? arg(args, 3) : 0.8,
                        args.size() > 4 ? arg(args, 4) : 1.0);
            case "ysm.perlin_noise":
                return perlinNoise(args);
            case "ysm.bone_rot": {
                String bone = String.valueOf(args.get(0));
                double[] rot = boneRotations.get(bone);
                return rot != null ? rot.clone() : new double[] {0.0, 0.0, 0.0};
            }
            default:
                return 0.0;
        }
    }

    private static double arg(List<Object> args, int index) {
        if (index >= args.size()) {
            return 0.0;
        }
        return MolangExpression.number(args.get(index));
    }

    private static double clamp(double value, double min, double max) {
        return value < min ? min : Math.min(value, max);
    }

    private static double mod(double value, double divisor) {
        if (divisor == 0.0) {
            return 0.0;
        }
        double result = value % divisor;
        return result < 0.0 ? result + Math.abs(divisor) : result;
    }

    private static double randomInteger(double min, double max) {
        int lo = (int) Math.round(Math.min(min, max));
        int hi = (int) Math.round(Math.max(min, max));
        if (lo == hi) {
            return lo;
        }
        return ThreadLocalRandom.current().nextInt(lo, hi + 1);
    }

    private double firstOrder(String key, double target, double rate) {
        FirstOrder filter = firstOrders.get(key);
        if (filter == null) {
            filter = new FirstOrder((float) target, (float) rate);
            firstOrders.put(key, filter);
        } else {
            filter.set((float) target, (float) rate);
        }
        return filter.value;
    }

    private double secondOrder(String key, double target, double frequency, double damping, double extra) {
        SecondOrder filter = secondOrders.get(key);
        if (filter == null) {
            filter = new SecondOrder((float) target, (float) frequency, (float) damping, (float) extra);
            secondOrders.put(key, filter);
        } else {
            filter.set((float) target, (float) frequency, (float) damping, (float) extra);
        }
        return filter.position;
    }

    private static double perlinNoise(List<Object> args) {
        int seed = (int) arg(args, 0);
        float x = (float) arg(args, 1);
        float y = (float) arg(args, 2);
        float z = (float) arg(args, 3);
        return STBPerlin.stb_perlin_noise3_seed(x, y, z, 0, 0, 0, seed);
    }

    /** YSM 一阶低通滤波：输出按 dt / rate 向目标逼近。 */
    private static final class FirstOrder {
        private float target;
        private float rate;
        private float value;

        FirstOrder(float target, float rate) {
            this.target = target;
            this.rate = rate;
        }

        void set(float target, float rate) {
            this.target = target;
            this.rate = rate;
        }

        void advance(float dt) {
            if (rate <= 1.0e-5F) {
                value = target;
                return;
            }
            float factor = Mth.clamp(dt / rate, 0.0F, 1.0F);
            value = (1.0F - factor) * value + factor * target;
        }
    }

    /** YSM 二阶弹簧阻尼滤波：与 ysm.second_order 的实现逐行一致。 */
    private static final class SecondOrder {
        private float target;
        private float frequency;
        private float damping;
        private float extra;
        private float previousTarget;
        private float position;
        private float velocity;

        SecondOrder(float target, float frequency, float damping, float extra) {
            this.target = target;
            this.frequency = Mth.clamp(frequency, 0.0F, 5.0F);
            this.damping = Mth.clamp(damping, 0.0F, 1.0F);
            this.extra = extra;
        }

        void set(float target, float frequency, float damping, float extra) {
            this.target = target;
            this.frequency = Mth.clamp(frequency, 0.0F, 5.0F);
            this.damping = Mth.clamp(damping, 0.0F, 1.0F);
            this.extra = extra;
        }

        void advance(float dt) {
            if (frequency <= 1.0e-5F) {
                position = target;
                return;
            }
            float k = damping / (float) Math.PI / frequency;
            float inverseK2 = 1.0F / ((float) (Math.PI * 2) * frequency) / ((float) (Math.PI * 2) * frequency);
            float w = extra * damping / 2.0F / (float) Math.PI / frequency;
            float targetVelocity = (target - previousTarget) / dt;
            previousTarget = target;
            float omega0 = (float) Math.sqrt(4.0F * inverseK2 + k * k) - k;
            int steps = omega0 <= 1.0e-5F ? 1 : Math.max(1, (int) Math.ceil(dt / omega0));
            float h = dt / steps;
            float vel = velocity;
            float pos = position;
            for (int i = 0; i < steps; i++) {
                pos += h * vel;
                vel += h * (w * targetVelocity + target - pos - k * vel) / inverseK2;
            }
            position = pos;
            velocity = vel;
        }
    }
}
