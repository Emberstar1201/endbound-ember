package com.emberstar.endbounember.client;

import java.util.ArrayList;
import java.util.List;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.DamageNumberPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class HurtNumberDisplay {
    private static final int NORMAL_COLOR = 0xFFFFFF;
    private static final int CRIT_COLOR = 0xFF5555;
    private static final int ENVIRONMENT_COLOR = 0xAAAAAA;
    private static final int LIFETIME_TICKS = 18;
    private static final double RISE_BLOCKS = 0.55D;
    private static final float TEXT_SCALE = 0.025F;
    private static final List<FloatingNumber> ACTIVE = new ArrayList<>();

    private HurtNumberDisplay() {
    }

    public static void spawn(DamageNumberPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!Config.DAMAGE_NUMBERS_ENABLED.get() || minecraft.level == null) return;
        Entity target = minecraft.level.getEntity(payload.targetId());
        if (target == null) return;
        int flags = payload.flags();
        boolean crit = (flags & DamageNumberPayload.FLAG_CRIT) != 0;
        int color = crit ? CRIT_COLOR : (flags & DamageNumberPayload.FLAG_ENVIRONMENT) != 0
                ? ENVIRONMENT_COLOR : NORMAL_COLOR;
        ACTIVE.add(new FloatingNumber(target, "-" + Math.round(payload.amount()), color,
                crit ? TEXT_SCALE * 1.3F : TEXT_SCALE, minecraft.gui.getGuiTicks()));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        if (!Config.DAMAGE_NUMBERS_ENABLED.get()) {
            ACTIVE.clear();
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        int now = minecraft.gui.getGuiTicks();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = minecraft.renderBuffers().bufferSource();
        var iterator = ACTIVE.iterator();
        boolean drawn = false;
        while (iterator.hasNext()) {
            FloatingNumber number = iterator.next();
            Entity target = number.entity();
            int age = now - number.bornTick();
            if (age < 0 || age >= LIFETIME_TICKS || target.level() != minecraft.level) {
                iterator.remove();
                continue;
            }

            if (minecraft.options.hideGui) continue;
            float progress = (age + partialTick) / LIFETIME_TICKS;
            int alpha = Math.min(255, (int) ((1.0F - progress) * 510));
            if (alpha < 4) continue; // Font 会把接近零的 alpha 当成不透明。

            // 使用世界渲染的相机和实体插值，不再手算 FOV 或投影。
            Vec3 pos = (target.isRemoved() ? target.position() : target.getPosition(partialTick)).subtract(camera);
            pose.pushPose();
            pose.translate(pos.x, pos.y + target.getBbHeight() + 0.3D + progress * RISE_BLOCKS, pos.z);
            pose.mulPose(event.getCamera().rotation());
            float scale = number.scale();
            pose.scale(scale, -scale, scale);
            minecraft.font.drawInBatch(number.text(), -minecraft.font.width(number.text()) / 2.0F, 0,
                    (alpha << 24) | number.color(), true, pose.last().pose(), buffers,
                    Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            pose.popPose();
            drawn = true;
        }
        if (drawn) buffers.endLastBatch();
    }

    private record FloatingNumber(Entity entity, String text, int color, float scale, int bornTick) {
    }
}
