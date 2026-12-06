package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.EternalSparkMarkPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class EternalSparkMarkRenderer {
    private static final RenderType MARK = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(
            EndboundEmber.MODID, "textures/lmprint/firestar_never_die.png"));
    private static final float HALF_SIZE = 0.28F;

    private EternalSparkMarkRenderer() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        Vec3 camera = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = event.getPoseStack();
        var buffers = minecraft.renderBuffers().bufferSource();
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !living.isAlive()
                    || !EternalSparkMarkPayload.isMarkedOnClient(living)
                    || (living == event.getCamera().getEntity() && minecraft.options.getCameraType().isFirstPerson())
                    || !living.shouldRender(camera.x, camera.y, camera.z)
                    || !event.getFrustum().isVisible(living.getBoundingBox().inflate(HALF_SIZE + 0.55D))) continue;

            // 插值跟随实体，图标朝向镜头；保留深度测试，不会穿墙显示。
            Vec3 pos = living.getPosition(partialTick).subtract(camera);
            pose.pushPose();
            pose.translate(pos.x, pos.y + living.getBbHeight() + 0.55D, pos.z);
            pose.mulPose(event.getCamera().rotation());
            VertexConsumer vertices = buffers.getBuffer(MARK);
            vertex(vertices, pose.last(), -HALF_SIZE, -HALF_SIZE, 0.0F, 1.0F);
            vertex(vertices, pose.last(), HALF_SIZE, -HALF_SIZE, 1.0F, 1.0F);
            vertex(vertices, pose.last(), HALF_SIZE, HALF_SIZE, 1.0F, 0.0F);
            vertex(vertices, pose.last(), -HALF_SIZE, HALF_SIZE, 0.0F, 0.0F);
            pose.popPose();
        }
        buffers.endBatch(MARK);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, float x, float y, float u, float v) {
        vertices.addVertex(pose.pose(), x, y, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }
}
