package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.ModClientEvents.EmberStarSorceressRenderer;
import com.emberstar.endbounember.client.sorceress.SorceressAnimator;
import com.emberstar.endbounember.network.CompanionHaloPayload;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 星荧模型自带光环，不依赖饰品栏，也不额外授予光环饰品的被动效果。 */
public final class SorceressMaidRenderer extends MobRenderer<EntityMaid, PlayerModel<EntityMaid>> {
    private static SorceressMaidRenderer instance;
    private final SorceressAnimator animator;

    private SorceressMaidRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true), 0.5F);
        SorceressAnimator loaded = null;
        try {
            loaded = SorceressAnimator.getInstance();
        } catch (RuntimeException exception) {
            EndboundEmber.LOGGER.warn("星荧女仆模型加载失败，使用与魔女相同的备用皮肤", exception);
        }
        animator = loaded;
    }

    public static void register(EntityRendererProvider.Context context) {
        if (instance == null) NeoForge.EVENT_BUS.addListener(SorceressMaidRenderer::onRender);
        instance = new SorceressMaidRenderer(context);
    }

    private static void onRender(RenderLivingEvent.Pre<?, ?> event) {
        if (event.getEntity() instanceof EntityMaid maid
                && SorceressSoulCharm.MODEL_ID.equals(maid.getModelId())
                && event.getRenderer() != instance) {
            event.setCanceled(true);
            instance.render(maid, maid.getYRot(), event.getPartialTick(), event.getPoseStack(),
                    event.getMultiBufferSource(), event.getPackedLight());
        }
    }

    @Override
    public void render(EntityMaid maid, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light) {
        if (maid.isInvisible()) {
            super.render(maid, yaw, partialTick, pose, buffers, light);
            return;
        }
        if (animator != null) {
            pose.pushPose();
            try {
                pose.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(partialTick, maid.yBodyRotO, maid.yBodyRot)));
                var head = animator.render(maid, partialTick, pose, buffers, light);
                EmberStarSorceressRenderer.renderHeadHalo(animator, head, maid, partialTick, pose, buffers,
                        CompanionHaloPayload.getHalo(maid));
            } finally {
                pose.popPose();
            }
            if (shouldShowName(maid)) renderNameTag(maid, maid.getDisplayName(), pose, buffers, light, partialTick);
        } else {
            super.render(maid, yaw, partialTick, pose, buffers, light);
            pose.pushPose();
            try {
                pose.translate(0, maid.isBaby() ? 1.2 : 2.3, 0);
                EmberStarSorceressRenderer.renderHalo(pose, buffers, maid, partialTick,
                        CompanionHaloPayload.getHalo(maid));
            } finally {
                pose.popPose();
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EntityMaid maid) {
        return EndboundEmber.id("textures/entity/emberstar_sorceress.png");
    }
}
