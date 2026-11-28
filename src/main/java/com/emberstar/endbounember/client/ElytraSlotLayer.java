package com.emberstar.endbounember.client;

import com.emberstar.endbounember.compat.ElytraSlotUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.ElytraModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 在玩家模型上渲染 Curios 鞘翅槽中的鞘翅。 */
public final class ElytraSlotLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/elytra.png");

    private final ElytraModel<AbstractClientPlayer> elytraModel;

    public ElytraSlotLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent,
            EntityModelSet modelSet) {
        super(parent);
        this.elytraModel = new ElytraModel<>(modelSet.bakeLayer(ModelLayers.ELYTRA));
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int packedLight, AbstractClientPlayer player,
            float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
            float netHeadYaw, float headPitch) {
        ItemStack stack = ElytraSlotUtil.getElytra(player);
        if (stack.isEmpty()) {
            return;
        }
        // 原版胸甲栏已有鞘翅时由原版 ElytraLayer 渲染，不能在同一位置再画一层。
        if (player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            return;
        }

        PlayerSkin skin = player.getSkin();
        ResourceLocation texture;
        if (skin.elytraTexture() != null) {
            texture = skin.elytraTexture();
        } else if (skin.capeTexture() != null && player.isModelPartShown(PlayerModelPart.CAPE)) {
            texture = skin.capeTexture();
        } else {
            texture = DEFAULT_TEXTURE;
        }

        pose.pushPose();
        // 与原版 ElytraLayer 使用相同的后背偏移和姿态同步，飞行时翼面会正确展开。
        pose.translate(0.0D, 0.0D, 0.125D);
        this.getParentModel().copyPropertiesTo(this.elytraModel);
        this.elytraModel.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        VertexConsumer vertices = ItemRenderer.getArmorFoilBuffer(
                buffers, RenderType.armorCutoutNoCull(texture), stack.hasFoil());
        this.elytraModel.renderToBuffer(pose, vertices, packedLight, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
