package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.QuartzCrossEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;

/** 独立细长十字架；小几何保证所有展开 UV 都位于原版 16×16 石英纹理内。 */
public class QuartzCrossModel extends EntityModel<QuartzCrossEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "quartz_cross"), "main");
    private final ModelPart root;

    public QuartzCrossModel(ModelPart root) {
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        // 渲染器不翻转 Y，直接使用正 Y 从地面向上建模，整体放大 4 倍。
        // 立柱 UV 最大 (4, 12)，每侧横臂 UV 最大 (7, 2)，均不越过 16×16。
        mesh.getRoot().addOrReplaceChild("stem", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-0.5F, 0.0F, -0.5F, 1.0F, 11.0F, 1.0F), PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-3.0F, 7.5F, -0.5F, 2.5F, 1.0F, 1.0F), PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(0, 0)
                .addBox(0.5F, 7.5F, -0.5F, 2.5F, 1.0F, 1.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 16, 16);
    }

    @Override
    public void setupAnim(QuartzCrossEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch) { }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int packedLight,
            int packedOverlay, int color) {
        this.root.render(pose, buffer, packedLight, packedOverlay, color);
    }
}
