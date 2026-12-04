package com.emberstar.endbounember.client;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * 鞘翅滑翔转向侧倾视觉（GPLv3，参考 Do a Barrel Roll 3.7.3）。
 *
 * <p>飞行时将水平转向输入累积为连续滚转角，允许镜头完整旋转 360 度；
 * 停止转向后保持当前滚转，退出滑翔时平滑回正。</p>
 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class ElytraRollClient {
    private static final float TURN_GAIN = 2.0F;
    private static final float RETURN_SMOOTHING = 0.04F;

    private static LocalPlayer trackedPlayer;
    private static ClientLevel trackedLevel;
    private static float lastYaw;
    private static float previousRoll;
    private static float previousTurnInput;
    private static float roll;
    private static boolean wasFallFlying;

    private ElytraRollClient() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!Config.ELYTRA_ROLL_ENABLED.get()) {
            reset();
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || !player.isAlive() || player.isSpectator()) {
            reset();
            return;
        }
        if (player != trackedPlayer || minecraft.level != trackedLevel) {
            reset();
            trackedPlayer = player;
            trackedLevel = minecraft.level;
            lastYaw = player.getYRot();
        }
        if (minecraft.isPaused()) {
            return;
        }

        previousRoll = roll;
        float yaw = player.getYRot();
        float yawDelta = Mth.wrapDegrees(yaw - lastYaw);
        lastYaw = yaw;
        boolean fallFlying = player.isFallFlying();

        float turnInput = fallFlying && wasFallFlying ? yawDelta * TURN_GAIN : 0.0F;
        if (fallFlying && wasFallFlying) {
            roll += (turnInput + previousTurnInput) * 0.5F;
        } else if (!fallFlying) {
            roll = Mth.lerp(RETURN_SMOOTHING, roll, 0.0F);
            if (Math.abs(roll) < 0.01F) {
                roll = 0.0F;
            }
        }
        previousTurnInput = turnInput;
        wasFallFlying = fallFlying;
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && event.getCamera().getEntity() == minecraft.player) {
            event.setRoll(event.getRoll() + getRoll(minecraft.player, (float) event.getPartialTick()));
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    public static float getRoll(AbstractClientPlayer player, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player != trackedPlayer || player != minecraft.player || minecraft.level != trackedLevel
                || !player.isAlive() || player.isSpectator()) {
            return 0.0F;
        }
        return Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), previousRoll, roll);
    }

    private static void reset() {
        trackedPlayer = null;
        trackedLevel = null;
        lastYaw = 0.0F;
        previousRoll = 0.0F;
        previousTurnInput = 0.0F;
        roll = 0.0F;
        wasFallFlying = false;
    }
}
