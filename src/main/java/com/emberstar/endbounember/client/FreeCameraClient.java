package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class FreeCameraClient {
    public static final KeyMapping TOGGLE_KEY = new KeyMapping(
            "key.endbound_ember.free_camera", GLFW.GLFW_KEY_F6, "key.categories.endbound_ember");

    /** 自由视角下镜头相对原 FOV 放宽的比例，进入/退出时平滑过渡。 */
    private static final double FREE_CAMERA_FOV_BOOST = 0.08D;
    /** 进入时 FOV 放开的过渡时长（tick）。 */
    private static final int FOV_ENTER_TICKS = 6;
    /** 退出时相机飞回玩家视角的最短/最长过渡时长（tick）。 */
    private static final int RETURN_MIN_TICKS = 5;
    private static final int RETURN_MAX_TICKS = 14;

    private static CameraEntity camera;
    private static LocalPlayer owner;
    private static ClientLevel level;
    private static Entity previousCamera;
    private static CameraType previousCameraType;
    private static boolean previousHideGui;

    /** 退出时先让独立相机平滑飞回角色视角，再归还控制权。 */
    private static boolean returning;
    private static int returnTicks;
    private static int returnDuration;
    private static Vec3 returnStartPos = Vec3.ZERO;
    private static float returnStartYRot;
    private static float returnStartXRot;

    /** 自由飞行速度（格/tick），用指数平滑让起停带一点惯性。 */
    private static Vec3 velocity = Vec3.ZERO;
    private static int enterTicks;
    private static float fovBlend;
    private static float fovBlendPrev;

    private FreeCameraClient() {
    }

    public static boolean isActive() {
        return camera != null;
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_KEY);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (camera != null && (minecraft.player != owner || minecraft.level != level
                || !owner.isAlive() || minecraft.getCameraEntity() != camera)) {
            resetImmediately(minecraft);
        }
        while (TOGGLE_KEY.consumeClick()) {
            if (camera == null) {
                if (minecraft.player != null && minecraft.level != null
                        && minecraft.screen == null && minecraft.player.isAlive()
                        && minecraft.getCameraEntity() == minecraft.player) {
                    enable(minecraft);
                }
            } else if (!returning) {
                startReturn();
            }
        }
        if (camera == null || minecraft.isPaused()) return;
        if (returning) {
            tickReturn(minecraft);
        } else {
            tickFreeFlight(minecraft);
        }
    }

    private static void enable(Minecraft minecraft) {
        owner = minecraft.player;
        level = minecraft.level;
        previousCamera = minecraft.getCameraEntity();
        previousCameraType = minecraft.options.getCameraType();
        previousHideGui = minecraft.options.hideGui;
        camera = new CameraEntity(level);
        // 从屏幕当前的实际镜头出发，第三人称切换时也不会突然跳到角色眼睛。
        var current = minecraft.gameRenderer.getMainCamera();
        camera.setPos(current.getPosition());
        camera.setYRot(current.getYRot());
        camera.setXRot(current.getXRot());
        camera.xo = camera.getX();
        camera.yo = camera.getY();
        camera.zo = camera.getZ();
        camera.xRotO = camera.getXRot();
        camera.yRotO = camera.getYRot();
        returning = false;
        returnTicks = 0;
        velocity = Vec3.ZERO;
        enterTicks = 0;
        fovBlend = 0.0F;
        fovBlendPrev = 0.0F;
        minecraft.gameMode.stopDestroyBlock();
        if (owner.isUsingItem()) minecraft.gameMode.releaseUsingItem(owner);
        minecraft.options.setCameraType(CameraType.FIRST_PERSON);
        minecraft.options.hideGui = true;
        minecraft.setCameraEntity(camera);
    }

    private static void tickFreeFlight(Minecraft minecraft) {
        // 相机不加入世界实体列表，由客户端单独推进，绝不向服务器发送相机位置。
        camera.xo = camera.getX();
        camera.yo = camera.getY();
        camera.zo = camera.getZ();

        Vec3 desiredVelocity = Vec3.ZERO;
        if (minecraft.screen == null && minecraft.isWindowActive()) {
            var options = minecraft.options;
            double forward = (options.keyUp.isDown() ? 1 : 0) - (options.keyDown.isDown() ? 1 : 0);
            double sideways = (options.keyRight.isDown() ? 1 : 0) - (options.keyLeft.isDown() ? 1 : 0);
            double vertical = (options.keyJump.isDown() ? 1 : 0) - (options.keyShift.isDown() ? 1 : 0);
            if (forward != 0.0D || sideways != 0.0D || vertical != 0.0D) {
                double yaw = Math.toRadians(camera.getYRot());
                Vec3 direction = camera.getLookAngle().scale(forward)
                        .add(Math.cos(yaw) * -sideways, vertical, Math.sin(yaw) * -sideways);
                if (direction.lengthSqr() > 1.0D) direction = direction.normalize();
                desiredVelocity = direction.scale(options.keySprint.isDown() ? 1.5D : 0.5D);
            }
        }
        // 指数趋近目标速度：起步柔和、松键后滑行减速，同时保留逐 tick 渲染插值。
        double response = 1.0D - Math.exp(-1.0D / 2.2D);
        velocity = velocity.add(desiredVelocity.subtract(velocity).scale(response));
        if (desiredVelocity.lengthSqr() == 0.0D && velocity.lengthSqr() < 1.0E-6D) {
            velocity = Vec3.ZERO;
        }
        if (velocity.lengthSqr() > 0.0D) {
            camera.setPos(camera.position().add(velocity));
        }

        fovBlendPrev = fovBlend;
        enterTicks++;
        float progress = Mth.clamp(enterTicks / (float) FOV_ENTER_TICKS, 0.0F, 1.0F);
        // 进入时先快后慢地放宽视野，像镜头轻轻拉开。
        fovBlend = 1.0F - (1.0F - progress) * (1.0F - progress);
    }

    private static void startReturn() {
        returning = true;
        returnTicks = 0;
        returnStartPos = camera.position();
        returnStartYRot = camera.getYRot();
        returnStartXRot = camera.getXRot();
        velocity = Vec3.ZERO;
        // 飞得越远回程略长一些，但避免长距离拖太久。
        ViewPose target = computePlayerViewPose();
        double distance = returnStartPos.distanceTo(target.position());
        returnDuration = Mth.clamp((int) Math.ceil(distance / 35.0D * 20.0D),
                RETURN_MIN_TICKS, RETURN_MAX_TICKS);
    }

    private static void tickReturn(Minecraft minecraft) {
        ViewPose target = computePlayerViewPose();
        fovBlendPrev = fovBlend;
        returnTicks++;
        float progress = Mth.clamp(returnTicks / (float) returnDuration, 0.0F, 1.0F);
        // 平滑的缓入缓出：起步不突兀，落回玩家视角时速度归零。
        float eased = progress * progress * (3.0F - 2.0F * progress);
        camera.xo = camera.getX();
        camera.yo = camera.getY();
        camera.zo = camera.getZ();
        camera.xRotO = camera.getXRot();
        camera.yRotO = camera.getYRot();
        camera.setPos(returnStartPos.scale(1.0F - eased).add(target.position().scale(eased)));
        // 角度取最短旋转方向，避免大幅转向时绕远路。
        float yawDelta = Mth.wrapDegrees(target.yRot() - returnStartYRot);
        camera.setYRot(returnStartYRot + yawDelta * eased);
        camera.setXRot(Mth.lerp(eased, returnStartXRot, target.xRot()));
        fovBlend = 1.0F - eased;
        if (progress >= 1.0F) {
            finishReturn(minecraft);
        }
    }

    private static void finishReturn(Minecraft minecraft) {
        Entity oldCamera = camera;
        camera = null;
        returning = false;
        if (minecraft.getCameraEntity() == oldCamera) {
            minecraft.setCameraEntity(minecraft.player == owner && minecraft.level == level
                    ? previousCamera : minecraft.player);
        }
        minecraft.options.setCameraType(previousCameraType);
        minecraft.options.hideGui = previousHideGui;
        clearState();
    }

    /** 死亡、切换世界、相机被其他逻辑接管时立即恢复，不播放回程动画。 */
    private static void resetImmediately(Minecraft minecraft) {
        Entity oldCamera = camera;
        camera = null;
        returning = false;
        if (oldCamera != null && minecraft.getCameraEntity() == oldCamera) {
            minecraft.setCameraEntity(minecraft.player);
        }
        if (previousCameraType != null) {
            minecraft.options.setCameraType(previousCameraType);
            minecraft.options.hideGui = previousHideGui;
        }
        clearState();
    }

    private static void clearState() {
        owner = null;
        level = null;
        previousCamera = null;
        previousCameraType = null;
        returning = false;
        returnTicks = 0;
        returnDuration = 0;
        velocity = Vec3.ZERO;
        enterTicks = 0;
        fovBlend = 0.0F;
        fovBlendPrev = 0.0F;
    }

    public static void turn(double yaw, double pitch) {
        if (camera == null || returning) return;
        // Entity#turn 已内置原版 0.15 灵敏度换算与上一帧角度同步，与玩家视角手感一致。
        camera.turn(yaw, pitch);
    }

    /** 计算退出动画要回到的镜头姿态，复刻原版第一/第三人称相机位置与碰撞。 */
    private static ViewPose computePlayerViewPose() {
        if (previousCameraType.isFirstPerson()) {
            return new ViewPose(owner.getEyePosition(), owner.getYRot(), owner.getXRot());
        }
        boolean front = previousCameraType == CameraType.THIRD_PERSON_FRONT;
        float viewYRot = front ? owner.getYRot() + 180.0F : owner.getYRot();
        float viewXRot = front ? -owner.getXRot() : owner.getXRot();
        Vec3 eye = owner.getEyePosition();
        Vec3 viewDirection = owner.calculateViewVector(viewXRot, viewYRot);
        float scale = owner.getScale();
        float maxDistance = 4.0F * scale;
        // 与原版 Camera#getMaxZoom 相同的 8 点射线检测，避免回程终点插进方块里。
        for (int i = 0; i < 8; i++) {
            float offsetX = ((i & 1) * 2 - 1) * 0.1F;
            float offsetY = ((i >> 1 & 1) * 2 - 1) * 0.1F;
            float offsetZ = ((i >> 2 & 1) * 2 - 1) * 0.1F;
            Vec3 from = eye.add(offsetX, offsetY, offsetZ);
            Vec3 to = from.add(viewDirection.scale(-maxDistance));
            HitResult hit = level.clip(new ClipContext(from, to,
                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, owner));
            if (hit.getType() != HitResult.Type.MISS) {
                double distanceSqr = hit.getLocation().distanceToSqr(eye);
                if (distanceSqr < (double) (maxDistance * maxDistance)) {
                    maxDistance = (float) Math.sqrt(distanceSqr);
                }
            }
        }
        return new ViewPose(eye.subtract(viewDirection.scale(maxDistance)), viewYRot, viewXRot);
    }

    @SubscribeEvent
    public static void modifyFov(ViewportEvent.ComputeFov event) {
        if (camera == null) return;
        double partial = Mth.clamp(event.getPartialTick(), 0.0D, 1.0D);
        double blend = Mth.lerp(partial, (double) fovBlendPrev, (double) fovBlend);
        if (blend > 0.0001D) {
            event.setFOV(event.getFOV() * (1.0D + FREE_CAMERA_FOV_BOOST * blend));
        }
    }

    @SubscribeEvent
    public static void suppressMovement(MovementInputUpdateEvent event) {
        if (!isActive() || event.getEntity() != owner) return;
        var input = event.getInput();
        input.forwardImpulse = input.leftImpulse = 0.0F;
        input.up = input.down = input.left = input.right = false;
        input.jumping = input.shiftKeyDown = false;
        owner.setSprinting(false);
    }

    @SubscribeEvent
    public static void hideHud(RenderFrameEvent.Pre event) {
        if (isActive()) Minecraft.getInstance().options.hideGui = true;
    }

    @SubscribeEvent
    public static void hideGui(RenderGuiEvent.Pre event) {
        if (isActive()) event.setCanceled(true);
    }

    private record ViewPose(Vec3 position, float yRot, float xRot) {
    }

    private static final class CameraEntity extends Entity {
        private CameraEntity(ClientLevel level) {
            super(EntityType.MARKER, level);
            noPhysics = true;
        }

        @Override
        public boolean isSpectator() {
            return true;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
        }
    }
}
