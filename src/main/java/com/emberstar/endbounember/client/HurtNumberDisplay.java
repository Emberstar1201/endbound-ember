package com.emberstar.endbounember.client;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.DamageNumberPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * 伤害飘字显示：
 * 服务端在 LivingDamageEvent.Post 后广播 DamageNumberPayload；
 * 客户端收到后创建 FloatingNumber，逐帧在实体头顶向上漂 + 淡出。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class HurtNumberDisplay {
    private static final int NORMAL_COLOR = 0xFFFFFFFF;
    private static final int CRIT_COLOR = 0xFFFF5555;
    private static final int ENVIRONMENT_COLOR = 0xFFAAAAAA;

    /** 飘字总存活时间（tick，Minecraft 20 tick/s）。 */
    private static final long LIFETIME_TICKS = 18L;
    /** 每 tick 向上漂多少屏幕像素。 */
    private static final float RISE_PER_TICK = 1.2F;
    /** 暴击文字额外放大倍率。 */
    private static final float CRIT_SCALE = 1.3F;

    private static final java.util.List<FloatingNumber> ACTIVE = new java.util.ArrayList<>();

    private HurtNumberDisplay() {
    }

    public static void spawn(DamageNumberPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!Config.DAMAGE_NUMBERS_ENABLED.get()) return;
        Entity target = minecraft.level == null ? null : minecraft.level.getEntity(payload.targetId());
        if (target == null) return;
        ACTIVE.add(new FloatingNumber(target, payload.amount(), payload.flags(),
                minecraft.gui.getGuiTicks()));
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        GuiGraphics graphics = event.getGuiGraphics();
        long now = minecraft.gui.getGuiTicks();

        java.util.Iterator<FloatingNumber> it = ACTIVE.iterator();
        while (it.hasNext()) {
            FloatingNumber number = it.next();
            long age = now - number.bornTick();
            if (age < 0 || age > LIFETIME_TICKS || number.entity().isRemoved()) {
                it.remove();
                continue;
            }
            draw(graphics, minecraft, number, age);
        }
    }

    private static void draw(GuiGraphics graphics, Minecraft minecraft, FloatingNumber number, long age) {
        float progress = (float) age / LIFETIME_TICKS;
        float alpha = 1.0F - progress;
        if (alpha <= 0) return;

        Entity target = number.entity();
        double worldX = target.getX();
        double worldY = target.getY() + target.getBbHeight() + 0.3;
        double worldZ = target.getZ();

        int[] screenPos = new int[2];
        if (!project(minecraft, worldX, worldY, worldZ, screenPos)) return;

        float riseY = progress * RISE_PER_TICK * LIFETIME_TICKS;
        int drawY = Math.round(screenPos[1] - riseY);

        int color = colorFor(number.flags(), alpha);
        String text = formatAmount(number.amount(), number.flags());
        float scale = (number.flags() & DamageNumberPayload.FLAG_CRIT) != 0 ? CRIT_SCALE : 1.0F;

        graphics.pose().pushPose();
        graphics.pose().translate(screenPos[0], drawY, 500);
        graphics.pose().scale(scale, scale, 1.0F);
        int textWidth = minecraft.font.width(text);
        graphics.drawString(minecraft.font, text, -textWidth / 2, 0, color, true);
        graphics.pose().popPose();
    }

    /**
     * 世界坐标 → GUI 屏幕坐标：基于 Camera 位置/旋转 + FOV 透视投影。
     */
    private static boolean project(Minecraft minecraft, double worldX, double worldY, double worldZ, int[] out) {
        var camera = minecraft.gameRenderer.getMainCamera();
        var camPos = camera.getPosition();
        double relX = worldX - camPos.x;
        double relY = worldY - camPos.y;
        double relZ = worldZ - camPos.z;

        double yRot = Math.toRadians(camera.getYRot());
        double xRot = Math.toRadians(camera.getXRot());

        double cosY = Math.cos(-yRot);
        double sinY = Math.sin(-yRot);
        double rx = relX * cosY + relZ * sinY;
        double rz = -relX * sinY + relZ * cosY;
        double cosX = Math.cos(-xRot);
        double sinX = Math.sin(-xRot);
        double ry = relY * cosX - rz * sinX;
        rz = relY * sinX + rz * cosX;

        if (rz <= 0.05) return false;

        int guiW = minecraft.getWindow().getGuiScaledWidth();
        int guiH = minecraft.getWindow().getGuiScaledHeight();

        // FOV 读 Camera 当前值；1.21.1 GameRenderer.getFov 是 private，用 70° 兜底（大多数玩家默认值）
        double fovDegrees = 70.0;
        try {
            var cameraField = camera.getClass().getDeclaredField("fov");
            cameraField.setAccessible(true);
            fovDegrees = cameraField.getFloat(camera);
        } catch (Exception ignored) {
            // 反射失败（版本变更）就用 70°，足够跑通
        }
        double fovRad = Math.toRadians(fovDegrees);
        double tanFovHalf = Math.tan(fovRad / 2);

        double sx = rx / (rz * tanFovHalf * (guiW / (double) guiH));
        double sy = ry / (rz * tanFovHalf);

        if (sx < -1.5 || sx > 1.5 || sy < -1.5 || sy > 1.5) return false;

        out[0] = (int) ((sx + 1) * 0.5 * guiW);
        out[1] = (int) ((1 - sy) * 0.5 * guiH);
        return true;
    }

    private static int colorFor(int flags, float alpha) {
        int base;
        if ((flags & DamageNumberPayload.FLAG_CRIT) != 0) base = CRIT_COLOR;
        else if ((flags & DamageNumberPayload.FLAG_ENVIRONMENT) != 0) base = ENVIRONMENT_COLOR;
        else base = NORMAL_COLOR;
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        return (base & 0x00FFFFFF) | (a << 24);
    }

    private static String formatAmount(float amount, int flags) {
        return "-" + Math.round(amount);
    }

    private record FloatingNumber(Entity entity, float amount, int flags, long bornTick) {
    }
}
