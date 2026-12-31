package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.sorceress.SorceressAnimator;
import com.emberstar.endbounember.compat.TaczCompat;
import org.joml.Matrix4f;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import com.emberstar.endbounember.entity.AnahitaSwordQiEntity;
import com.emberstar.endbounember.entity.ModEntities;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.HumanGirl;
import com.emberstar.endbounember.entity.Herobrine;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.entity.EmberStarSorceress;
import com.emberstar.endbounember.entity.DawnJudgementThunder;
import com.emberstar.endbounember.network.CompanionHaloPayload;
import com.emberstar.endbounember.network.GirlInteractionPayload;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.model.AnimationUtils;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LightningBoltRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 丧尸娘的客户端模型和渲染器注册。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public class ModClientEvents {
    public static final ModelLayerLocation ZOMBIE_GIRL_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "zombie_girl"), "main");
    public static final ModelLayerLocation HUMAN_GIRL_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "human_girl"), "main");
    public static final ModelLayerLocation EMBERSTAR_SORCERESS_LAYER = ModelLayers.PLAYER_SLIM;

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(ZOMBIE_GIRL_LAYER, ZombieGirlModel::createBodyLayer);
        event.registerLayerDefinition(HUMAN_GIRL_LAYER, ZombieGirlModel::createBodyLayer);
        event.registerLayerDefinition(NetherMeteorModel.LAYER, NetherMeteorModel::createBodyLayer);
        event.registerLayerDefinition(QuartzCrossModel.LAYER, QuartzCrossModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.ZOMBIE_GIRL.get(), ZombieGirlRenderer::new);
        event.registerEntityRenderer(ModEntities.HUMAN_GIRL.get(), HumanGirlRenderer::new);
        event.registerEntityRenderer(ModEntities.EMBERSTAR_SORCERESS.get(), EmberStarSorceressRenderer::new);
        event.registerEntityRenderer(ModEntities.ANAHITA.get(), AnahitaRenderer::new);
        event.registerEntityRenderer(ModEntities.DAWN_SWORD_QI.get(), context -> new DawnSwordQiRenderer<>(context,
                entity -> entity.isSoulFire() ? DawnSwordQiRenderer.BLUE_COLOR : DawnSwordQiRenderer.WHITE_COLOR));
        event.registerEntityRenderer(ModEntities.ANAHITA_SWORD_QI.get(), context -> new DawnSwordQiRenderer<>(context,
                entity -> entity.isDanmaku() && entity.getDanmakuPattern() == AnahitaSwordQiEntity.DANMAKU_FAN
                        ? DawnSwordQiRenderer.DANMAKU_FAN_COLOR : DawnSwordQiRenderer.ANAHITA_COLOR));
        event.registerEntityRenderer(ModEntities.DAWN_ARROW.get(), DawnArrowRenderer::new);
        // 判罚之雷复用原版落雷渲染器，只因实体类型不同而需要显式转型。
        event.registerEntityRenderer(ModEntities.DAWN_JUDGEMENT_THUNDER.get(),
                context -> (EntityRenderer<DawnJudgementThunder>) (EntityRenderer) new LightningBoltRenderer(context));
        event.registerEntityRenderer(ModEntities.HEROBRINE.get(), HerobrineRenderer::new);
        event.registerEntityRenderer(ModEntities.NETHER_METEOR.get(), NetherMeteorRenderer::new);
        event.registerEntityRenderer(ModEntities.QUARTZ_CROSS.get(), QuartzCrossRenderer::new);
        event.registerEntityRenderer(ModEntities.STARDUST_BLACK_HOLE.get(), StardustBlackHoleRenderer::new);
        event.registerBlockEntityRenderer(EndboundEmber.DISPLAY_PEDESTAL_BLOCK_ENTITY.get(),
                DisplayPedestalRenderer::new);
        event.registerBlockEntityRenderer(EndboundEmber.MIXED_VERTICAL_SLAB_BLOCK_ENTITY.get(),
                MixedVerticalSlabRenderer::new);
        event.registerBlockEntityRenderer(EndboundEmber.DOOM_PILLAR_BLOCK_ENTITY.get(),
                DoomPillarRenderer::new);
        event.registerBlockEntityRenderer(EndboundEmber.DISENCHANTMENT_TABLE_BLOCK_ENTITY.get(),
                DisenchantmentTableRenderer::new);
    }

    @SubscribeEvent
    public static void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(EndboundEmber.COMPANION_MENU.get(), CompanionScreen::new);
        event.register(EndboundEmber.DISENCHANTMENT_TABLE_MENU.get(), DisenchantmentTableScreen::new);
    }

    private static class DisenchantmentTableScreen extends AbstractContainerScreen<com.emberstar.endbounember.menu.DisenchantmentTableMenu> {
        // GUI 资源与布局来自 River Quinn（HatanoKawa）的 EnchantmentCustomTable，许可与来源见第三方声明。
        private static final ResourceLocation GUI_TEXTURE = ResourceLocation.fromNamespaceAndPath(
                EndboundEmber.MODID, "textures/gui/disenchantment_table.png");
        private static final ResourceLocation ARROW_TEXTURE = ResourceLocation.fromNamespaceAndPath(
                EndboundEmber.MODID, "textures/gui/left_arrow.png");

        private DisenchantmentTableScreen(com.emberstar.endbounember.menu.DisenchantmentTableMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
            this.imageWidth = 176;
            this.imageHeight = 166;
        }

        @Override
        protected void init() {
            super.init();
            addRenderableWidget(Button.builder(Component.literal("<<"), button -> sendAction(
                            com.emberstar.endbounember.menu.DisenchantmentTableMenu.PREVIOUS_PAGE))
                    .bounds(leftPos + 7, topPos + 43, 26, 18).build());
            addRenderableWidget(Button.builder(Component.literal(">>"), button -> sendAction(
                            com.emberstar.endbounember.menu.DisenchantmentTableMenu.NEXT_PAGE))
                    .bounds(leftPos + 33, topPos + 43, 26, 18).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.endbound_ember.disenchantment.export"),
                            button -> sendAction(com.emberstar.endbounember.menu.DisenchantmentTableMenu.EXPORT_ALL))
                    .bounds(leftPos + 7, topPos + 61, 52, 18).build());
        }

        private void sendAction(int action) {
            // 1.21.1 使用原版容器按钮包，由服务端当前菜单验证距离和操作；不接受客户端生成的结果。
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, action);
        }

        @Override
        protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
            graphics.blit(GUI_TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 176, 166);
            graphics.blit(ARROW_TEXTURE, leftPos + 27, topPos + 12, 0, 0, 12, 9, 12, 9);
        }

        @Override
        protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
            String page = menu.totalPages() == 0 ? "-/-" : (menu.currentPage() + 1) + "/" + menu.totalPages();
            graphics.drawCenteredString(font, page, 35, 33, 0xFFFFFF);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.render(graphics, mouseX, mouseY, partialTick);
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    /**
     * 独立的 Alex 细手模型。
     *
     * 根部 hat 只作为 HumanoidModel 的空占位；真正的头发外层挂在 head 下，
     * 这样 AgeableListModel 的幼年头部渲染会把基础头和头发一起放大，不会错位。
     */
    public static class ZombieGirlModel<T extends ZombieGirl> extends HumanoidModel<T> {
        private final ModelPart hair;
        private final ModelPart jacket;
        private final ModelPart rightSleeve;
        private final ModelPart leftSleeve;
        private final ModelPart rightPants;
        private final ModelPart leftPants;

        public ZombieGirlModel(ModelPart root) {
            super(root);
            this.hair = this.head.getChild("hair");
            this.jacket = this.body.getChild("jacket");
            this.rightSleeve = this.rightArm.getChild("right_sleeve");
            this.leftSleeve = this.leftArm.getChild("left_sleeve");
            this.rightPants = this.rightLeg.getChild("right_pants");
            this.leftPants = this.leftLeg.getChild("left_pants");
        }

        public static LayerDefinition createBodyLayer() {
            MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
            PartDefinition root = mesh.getRoot();
            PartDefinition head = root.getChild("head");
            PartDefinition body = root.getChild("body");

            // AgeableListModel 会把根 hat 当作身体部件，因此根 hat 必须是空占位。
            root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
            head.addOrReplaceChild("hair",
                    CubeListBuilder.create().texOffs(32, 0)
                            .addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F,
                                    CubeDeformation.NONE.extend(0.5F)),
                    PartPose.ZERO);

            PartDefinition rightArm = root.addOrReplaceChild("right_arm",
                    CubeListBuilder.create().texOffs(40, 16)
                            .addBox(-2.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F),
                    PartPose.offset(-5.0F, 2.5F, 0.0F));
            PartDefinition leftArm = root.addOrReplaceChild("left_arm",
                    CubeListBuilder.create().texOffs(32, 48)
                            .addBox(-1.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F),
                    PartPose.offset(5.0F, 2.5F, 0.0F));

            PartDefinition rightLeg = root.getChild("right_leg");
            PartDefinition leftLeg = root.addOrReplaceChild("left_leg",
                    CubeListBuilder.create().texOffs(16, 48)
                            .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                    PartPose.offset(1.9F, 12.0F, 0.0F));

            CubeDeformation overlay = CubeDeformation.NONE.extend(0.25F);
            body.addOrReplaceChild("jacket",
                    CubeListBuilder.create().texOffs(16, 32)
                            .addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, overlay),
                    PartPose.ZERO);
            rightArm.addOrReplaceChild("right_sleeve",
                    CubeListBuilder.create().texOffs(40, 32)
                            .addBox(-2.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, overlay),
                    PartPose.ZERO);
            leftArm.addOrReplaceChild("left_sleeve",
                    CubeListBuilder.create().texOffs(48, 48)
                            .addBox(-1.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, overlay),
                    PartPose.ZERO);
            rightLeg.addOrReplaceChild("right_pants",
                    CubeListBuilder.create().texOffs(0, 32)
                            .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, overlay),
                    PartPose.ZERO);
            leftLeg.addOrReplaceChild("left_pants",
                    CubeListBuilder.create().texOffs(0, 48)
                            .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, overlay),
                    PartPose.ZERO);

            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public void prepareMobModel(T entity, float limbSwing, float limbSwingAmount, float partialTick) {
            this.rightArmPose = HumanoidModel.ArmPose.EMPTY;
            this.leftArmPose = HumanoidModel.ArmPose.EMPTY;
            var stack = entity.getItemInHand(InteractionHand.MAIN_HAND);
            HumanoidArm arm = entity.getMainArm();
            if (entity.isEatingMeal()) {
                super.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
                return;
            }
            if (stack.is(Items.BOW) && entity.isAggressive()) {
                if (arm == HumanoidArm.RIGHT) this.rightArmPose = HumanoidModel.ArmPose.BOW_AND_ARROW;
                else this.leftArmPose = HumanoidModel.ArmPose.BOW_AND_ARROW;
            } else if (stack.getItem() instanceof CrossbowItem) {
                if (entity.isUsingItem()) {
                    if (arm == HumanoidArm.RIGHT) this.rightArmPose = HumanoidModel.ArmPose.CROSSBOW_CHARGE;
                    else this.leftArmPose = HumanoidModel.ArmPose.CROSSBOW_CHARGE;
                } else if (CrossbowItem.isCharged(stack)) {
                    if (arm == HumanoidArm.RIGHT) this.rightArmPose = HumanoidModel.ArmPose.CROSSBOW_HOLD;
                    else this.leftArmPose = HumanoidModel.ArmPose.CROSSBOW_HOLD;
                }
            } else if (stack.is(Items.TRIDENT) && entity.isAggressive()) {
                if (arm == HumanoidArm.RIGHT) this.rightArmPose = HumanoidModel.ArmPose.THROW_SPEAR;
                else this.leftArmPose = HumanoidModel.ArmPose.THROW_SPEAR;
            }
            super.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
        }

        @Override
        public void setupAnim(T entity, float limbSwing, float limbSwingAmount,
                float ageInTicks, float netHeadYaw, float headPitch) {
            this.young = entity.isBaby();
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            if (entity.isEatingMeal()) {
                ModelPart eatingArm = entity.getMainArm() == HumanoidArm.RIGHT ? this.rightArm : this.leftArm;
                float remaining = entity.getMealTicksRemaining(ageInTicks - entity.tickCount);
                int duration = entity.getMealAnimationItem().getUseDuration(entity);
                if (duration <= 0) duration = 32;
                // Same remaining-use-time rhythm as vanilla eating, adapted to the third-person arm.
                float blend = Mth.clamp(Math.min(duration - remaining, remaining) / 4.0F, 0.0F, 1.0F);
                float chew = Math.abs(Mth.cos(remaining / 4.0F * Mth.PI)) * 0.10F;
                eatingArm.xRot = Mth.lerp(blend, eatingArm.xRot, -1.9F + this.head.xRot * 0.5F - chew);
                eatingArm.yRot = Mth.lerp(blend, eatingArm.yRot,
                        this.head.yRot + (entity.getMainArm() == HumanoidArm.RIGHT ? -0.35F : 0.35F));
                eatingArm.zRot = Mth.lerp(blend, eatingArm.zRot,
                        entity.getMainArm() == HumanoidArm.RIGHT ? -0.12F : 0.12F);
            } else if (TaczCompat.isGun(entity.getMainHandItem())) {
                boolean rightHanded = entity.getMainArm() == HumanoidArm.RIGHT;
                if (TaczCompat.isReloading(entity)) {
                    AnimationUtils.animateCrossbowCharge(this.rightArm, this.leftArm, entity, rightHanded);
                    // 枪械换弹不推进原版使用物品计时，单独驱动上弩姿势的辅助臂。
                    ModelPart supportArm = rightHanded ? this.leftArm : this.rightArm;
                    float progress = 0.5F - 0.5F * Mth.cos(ageInTicks * Mth.TWO_PI / 20.0F);
                    supportArm.yRot = Mth.lerp(progress, 0.4F, 0.85F) * (rightHanded ? 1.0F : -1.0F);
                    ModelPart gunArm = rightHanded ? this.rightArm : this.leftArm;
                    supportArm.xRot = Mth.lerp(progress, gunArm.xRot, -Mth.HALF_PI);
                } else {
                    AnimationUtils.animateCrossbowHold(this.rightArm, this.leftArm, this.head, rightHanded);
                }
            } else if (!(entity instanceof HumanGirl)
                    && this.leftArmPose == HumanoidModel.ArmPose.EMPTY
                    && this.rightArmPose == HumanoidModel.ArmPose.EMPTY) {
                AnimationUtils.animateZombieArms(this.leftArm, this.rightArm,
                        entity.isAggressive(), this.attackTime, ageInTicks);
            }

            // 只有溺尸娘使用水下分层渲染；幸存者少女和丧尸娘始终显示完整双层皮肤。
                this.hair.visible = true;
                this.jacket.visible = true;
                this.rightSleeve.visible = true;
                this.leftSleeve.visible = true;
                this.rightPants.visible = true;
                this.leftPants.visible = true;
        }
    }

    /** The meal is display-only; main-hand weapons and off-hand ammunition never leave their slots. */
    private static final class GirlHeldItemLayer<T extends ZombieGirl> extends ItemInHandLayer<T, ZombieGirlModel<T>> {
        private GirlHeldItemLayer(RenderLayerParent<T, ZombieGirlModel<T>> parent, EntityRendererProvider.Context context) {
            super(parent, context.getItemInHandRenderer());
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T girl,
                float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float yaw, float pitch) {
            if (!girl.isEatingMeal()) {
                super.render(pose, buffers, light, girl, limbSwing, limbSwingAmount, partialTick, ageInTicks, yaw, pitch);
                return;
            }
            pose.pushPose();
            if (getParentModel().young) {
                pose.translate(0, 0.75D, 0);
                pose.scale(0.5F, 0.5F, 0.5F);
            }
            HumanoidArm arm = girl.getMainArm();
            renderArmWithItem(girl, girl.getMealAnimationItem(), arm == HumanoidArm.RIGHT
                    ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                    arm, pose, buffers, light);
            pose.popPose();
        }
    }

    public static class HumanGirlRenderer extends MobRenderer<HumanGirl, ZombieGirlModel<HumanGirl>> {
        public HumanGirlRenderer(EntityRendererProvider.Context context) {
            super(context, new ZombieGirlModel<HumanGirl>(context.bakeLayer(HUMAN_GIRL_LAYER)), 0.5F);
            this.addLayer(new GirlHeldItemLayer<>(this, context));
            this.addLayer(new GirlHaloLayer<>(this));
        }
        @Override
        public ResourceLocation getTextureLocation(HumanGirl entity) {
            String name = entity.getSkinVariant() == 0 ? "human_girl.png" : "human_girl_" + entity.getSkinVariant() + ".png";
            return ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "textures/entity/" + name);
        }
    }

    public static class ZombieGirlRenderer extends MobRenderer<ZombieGirl, ZombieGirlModel<ZombieGirl>> {

        public ZombieGirlRenderer(EntityRendererProvider.Context context) {
            super(context, new ZombieGirlModel<ZombieGirl>(context.bakeLayer(ZOMBIE_GIRL_LAYER)), 0.5F);
            this.addLayer(new GirlHeldItemLayer<>(this, context));
            this.addLayer(new GirlHaloLayer<>(this));
        }

        @Override
        public ResourceLocation getTextureLocation(ZombieGirl entity) {
            return variantTexture(entity.getSkinVariant());
        }
    }

    /** 三种少女共用玩家头部挂点，并同步幼年模型的头部变换。 */
    private static final class GirlHaloLayer<T extends ZombieGirl>
            extends net.minecraft.client.renderer.entity.layers.RenderLayer<T, ZombieGirlModel<T>> {
        private GirlHaloLayer(RenderLayerParent<T, ZombieGirlModel<T>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int packedLight,
                T entity, float limbSwing, float limbSwingAmount, float partialTick,
                float ageInTicks, float netHeadYaw, float headPitch) {
            int halo = CompanionHaloPayload.getHalo(entity);
            if (halo == 0 || entity.isInvisible()) return;
            pose.pushPose();
            try {
                // 与 HumanoidModel 继承的 AgeableListModel.renderToBuffer 头部分支一致。
                if (getParentModel().young) {
                    pose.scale(0.75F, 0.75F, 0.75F);
                    pose.translate(0.0D, 1.0D, 0.0D);
                }
                getParentModel().head.translateAndRotate(pose);
                if (halo == 2) {
                    pose.translate(0.0D, -0.72D, 0.0D);
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-30.0F));
                    TimeHaloLayers.render(pose, buffers, entity, partialTick);
                } else if (halo == 3) {
                    pose.translate(0.0D, -0.85D, -0.10D);
                    LifeHaloLayers.render(pose, buffers, ageInTicks, 1.0F, 255, -12.0F);
                } else {
                    pose.translate(0.0D, -0.85D, -0.10D);
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-12.0F));
                    HaloLayers.render(pose, buffers, ageInTicks, 1.0F, 255);
                }
            } finally {
                pose.popPose();
            }
        }
    }

    /** 阿娜希塔的细手模型：使用同步姿态呈现拉弓与普通挥剑动画。 */
    public static class AnahitaModel extends PlayerModel<Anahita> {
        public AnahitaModel(ModelPart root) {
            super(root, true);
        }

        @Override
        public void prepareMobModel(Anahita entity, float limbSwing, float limbSwingAmount, float partialTick) {
            HumanoidModel.ArmPose pose = entity.isCharging() ? HumanoidModel.ArmPose.BOW_AND_ARROW
                    : HumanoidModel.ArmPose.ITEM;
            this.rightArmPose = (entity.isInBattle() || entity.isNpcCombat()) && entity.getMainArm() == HumanoidArm.RIGHT
                    ? pose : HumanoidModel.ArmPose.EMPTY;
            this.leftArmPose = (entity.isInBattle() || entity.isNpcCombat()) && entity.getMainArm() == HumanoidArm.LEFT
                    ? pose : HumanoidModel.ArmPose.EMPTY;
            super.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
        }
    }

    public static class AnahitaRenderer extends MobRenderer<Anahita, AnahitaModel> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
                EndboundEmber.MODID, "textures/entity/anahita.png");
        private static final String[] PASSIVE_NUMERALS = {
                "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII", "XIII", "XIV"
        };

        public AnahitaRenderer(EntityRendererProvider.Context context) {
            super(context, new AnahitaModel(context.bakeLayer(ModelLayers.PLAYER_SLIM)), 0.5F);
            this.addLayer(new AnahitaWeaponLayer(this, context));
        }

        @Override
        public ResourceLocation getTextureLocation(Anahita entity) {
            return TEXTURE;
        }

        @Override
        public void render(Anahita entity, float entityYaw, float partialTick, PoseStack pose,
                MultiBufferSource buffers, int packedLight) {
            super.render(entity, entityYaw, partialTick, pose, buffers, packedLight);
            if (!(entity.isInBattle() || entity.isNpcCombat()) || entity.isInvisible() || !entity.isAlive()) return;

            int activeMask = entity.getActiveDisciplineMask();
            boolean sonnet = activeMask == Anahita.ALL_DISCIPLINES_MASK;
            float age = entity.tickCount + partialTick;
            Font font = this.getFont();
            pose.pushPose();
            pose.translate(0.0D, entity.getBbHeight() * 0.6D, 0.0D);
            pose.mulPose(this.entityRenderDispatcher.cameraOrientation());
            for (int i = 0; i < PASSIVE_NUMERALS.length; i++) {
                boolean active = (activeMask & (1 << i)) != 0;
                int color = sonnet ? 0xFF66B2FF : active ? 0xFFFFE7A8 : 0xFF9B91B8;
                double angle = Math.PI * 2.0D * i / PASSIVE_NUMERALS.length + age * 0.008D;
                float scale = active ? 0.035F : 0.024F;
                String numeral = PASSIVE_NUMERALS[i];
                pose.pushPose();
                pose.translate(Math.cos(angle) * 1.35D, Math.sin(angle) * 1.35D, 0.0D);
                pose.scale(scale, -scale, scale);
                font.drawInBatch(numeral, -font.width(numeral) / 2.0F, -font.lineHeight / 2.0F,
                        color, false, pose.last().pose(), buffers,
                        Font.DisplayMode.NORMAL, 0, active ? LightTexture.FULL_BRIGHT : packedLight);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    /** 仅渲染武器外观，物品从不放入 Boss 的装备槽或战利品。 */
    private static final class AnahitaWeaponLayer extends ItemInHandLayer<Anahita, AnahitaModel> {
        private final ItemStack sword = new ItemStack(EndboundEmber.SWORD_OF_THE_FREE_WILL.get());
        private final ItemStack enhancedSword = new ItemStack(EndboundEmber.SWORD_OF_THE_FREE_WILL_ENHANCED.get());
        private final ItemStack bow = new ItemStack(EndboundEmber.DAWN_BREAK.get());

        private AnahitaWeaponLayer(RenderLayerParent<Anahita, AnahitaModel> parent,
                EntityRendererProvider.Context context) {
            super(parent, context.getItemInHandRenderer());
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int packedLight,
                Anahita entity, float limbSwing, float limbSwingAmount, float partialTick,
                float ageInTicks, float netHeadYaw, float headPitch) {
            if (!(entity.isInBattle() || entity.isNpcCombat())) return;
            HumanoidArm arm = entity.getMainArm();
            ItemStack weapon = entity.isRangedStance() && !entity.isChargingSwordQi()
                    ? this.bow : entity.isEmpowered() ? this.enhancedSword : this.sword;
            this.renderArmWithItem(entity, weapon,
                    arm == HumanoidArm.RIGHT ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                            : ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                    arm, pose, buffers, packedLight);
        }
    }

    public static class EmberStarSorceressRenderer extends MobRenderer<EmberStarSorceress, PlayerModel<EmberStarSorceress>> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
                EndboundEmber.MODID, "textures/entity/emberstar_sorceress.png");
        /** 光环前倾角（Y 轴朝上的模型空间，与玩家光环的 YSM 路径一致）。 */
        private static final float HALO_TILT_DEGREES = -12.0F;

        /** 自研星荧模型渲染器；加载失败时为 null，回退到原版 PlayerModel 皮肤。 */
        private final SorceressAnimator animator;
        private boolean loggedRenderFailure;

        public EmberStarSorceressRenderer(EntityRendererProvider.Context context) {
            // 使用 Alex（纤细）模型作为兜底，贴合星尘魔女的形象设定。
            super(context, new PlayerModel<>(context.bakeLayer(EMBERSTAR_SORCERESS_LAYER), true), 0.5F);
            this.addLayer(new SorceressHaloLayer(this));
            SorceressAnimator loaded = null;
            try {
                loaded = SorceressAnimator.getInstance();
            } catch (RuntimeException exception) {
                EndboundEmber.LOGGER.warn("自研星尘魔女模型加载失败，已回退到原版皮肤模型", exception);
            }
            this.animator = loaded;
        }

        @Override
        public void render(EmberStarSorceress entity, float yaw, float partialTick,
                PoseStack pose, MultiBufferSource buffers, int packedLight) {
            SorceressAnimator model = animator;
            if (model != null && !entity.isInvisible()) {
                try {
                    pose.pushPose();
                    try {
                        // 自定义路径不经过 LivingEntityRenderer 的身体旋转，需将模型 -Z 正面转到实体朝向。
                        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
                        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180.0F - bodyYaw));
                        Matrix4f headMatrix = model.render(entity, partialTick, pose, buffers, packedLight);
                        renderHeadHalo(model, headMatrix, entity, partialTick, pose, buffers, 1);
                    } finally {
                        pose.popPose();
                    }
                    if (shouldShowName(entity)) {
                        renderNameTag(entity, entity.getDisplayName(), pose, buffers, packedLight, partialTick);
                    }
                    return;
                } catch (RuntimeException exception) {
                    if (!loggedRenderFailure) {
                        loggedRenderFailure = true;
                        EndboundEmber.LOGGER.warn("自研星尘魔女模型渲染异常，已回退到原版皮肤模型", exception);
                    }
                }
            }
            super.render(entity, yaw, partialTick, pose, buffers, packedLight);
        }

        /** 把实际佩戴的光环固定在头部骨骼上方，尺寸按世界单位（格）绘制。 */
        public static void renderHeadHalo(SorceressAnimator model, Matrix4f headMatrix,
                LivingEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int halo) {
            if (halo == 0) return;
            float scale = SorceressAnimator.modelScale();
            float[] pivot = model.headPivot();
            pose.pushPose();
            pose.scale(scale, scale, scale);
            pose.mulPose(headMatrix);
            // 模型空间平移：Head 骨骼 pivot + 头顶上方偏移
            pose.translate(pivot[0], pivot[1] + model.haloHeightBlocks() / scale,
                    pivot[2] - model.haloForwardBlocks() / scale);
            // 抵消模型整体缩放，让光环保持原本约 1 格的世界尺寸
            pose.scale(1.0F / scale, 1.0F / scale, 1.0F / scale);
            renderHalo(pose, buffers, entity, partialTick, halo);
            pose.popPose();
        }

        /** 按女仆饰品舱内实际佩戴的光环类型绘制，外观与其它女仆模型保持一致。 */
        public static void renderHalo(PoseStack pose, MultiBufferSource buffers, LivingEntity entity,
                float partialTick, int halo) {
            switch (halo) {
                case 2 -> TimeHaloLayers.render(pose, buffers, entity, partialTick);
                case 3 -> {
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(HALO_TILT_DEGREES));
                    LifeHaloLayers.render(pose, buffers, entity.tickCount + partialTick, 1.0F, 255, -12.0F);
                }
                case 1 -> {
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(HALO_TILT_DEGREES));
                    HaloLayers.render(pose, buffers, entity.tickCount + partialTick, 1.0F, 255);
                }
                default -> {
                }
            }
        }

        @Override
        public ResourceLocation getTextureLocation(EmberStarSorceress entity) {
            return TEXTURE;
        }
    }

    /**
     * Herobrine 的人形模型：复用原版 Steve 比例的烘焙层。
     * <p>远程时双臂摆出拉弓姿势；近战挥击由攻击动画计时驱动。
     */
    public static class HerobrineModel<T extends Herobrine> extends HumanoidModel<T> {
        public HerobrineModel(ModelPart root) {
            super(root);
        }

        @Override
        public void prepareMobModel(T entity, float limbSwing, float limbSwingAmount, float partialTick) {
            this.rightArmPose = HumanoidModel.ArmPose.EMPTY;
            this.leftArmPose = HumanoidModel.ArmPose.EMPTY;
            if (entity.isRangedStance()) {
                this.rightArmPose = HumanoidModel.ArmPose.BOW_AND_ARROW;
                this.leftArmPose = HumanoidModel.ArmPose.BOW_AND_ARROW;
            }
            super.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
        }

        @Override
        public void setupAnim(T entity, float limbSwing, float limbSwingAmount,
                float ageInTicks, float netHeadYaw, float headPitch) {
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            // 近战挥臂：用已同步的攻击动画计时判断，不依赖客户端拿不到的目标
            if (!entity.isRangedStance() && this.attackTime > 0.0F) {
                AnimationUtils.animateZombieArms(this.leftArm, this.rightArm, true,
                        this.attackTime, ageInTicks);
            }
        }
    }

    public static class HerobrineRenderer extends MobRenderer<Herobrine, HerobrineModel<Herobrine>> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
                EndboundEmber.MODID, "textures/entity/herobrine.png");

        public HerobrineRenderer(EntityRendererProvider.Context context) {
            super(context, new HerobrineModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
            this.addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        }

        @Override
        public ResourceLocation getTextureLocation(Herobrine entity) {
            return TEXTURE;
        }

        /**
         * Herobrine 使用自定义死亡动画（升空 → 化烟），这里屏蔽原版依据 deathTime
         * 做的倒地翻转，让模型在升空阶段保持直立。
         */
        @Override
        protected void setupRotations(Herobrine entity, PoseStack poseStack, float ageInTicks,
                float rotationYaw, float partialTick, float scale) {
            int deathTime = entity.deathTime;
            if (deathTime > 0) {
                entity.deathTime = 0;
                super.setupRotations(entity, poseStack, ageInTicks, rotationYaw, partialTick, scale);
                entity.deathTime = deathTime;
                return;
            }
            super.setupRotations(entity, poseStack, ageInTicks, rotationYaw, partialTick, scale);
        }
    }

    /**
     * 星尘魔女头顶光环渲染层。
     * <p>直接挂在实体渲染层中，实体被移除时该层随渲染器一同不再调用，光环自然同步消失。
     */
    private static final class SorceressHaloLayer
            extends net.minecraft.client.renderer.entity.layers.RenderLayer<EmberStarSorceress, PlayerModel<EmberStarSorceress>> {
        /** 与玩家光环保持一致的头部上方悬浮偏移（模型空间 Y 轴翻转，负值向上）。 */
        private static final double HEAD_OFFSET = -0.85D;

        private SorceressHaloLayer(RenderLayerParent<EmberStarSorceress, PlayerModel<EmberStarSorceress>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int packedLight,
                EmberStarSorceress entity, float limbSwing, float limbSwingAmount, float partialTick,
                float ageInTicks, float netHeadYaw, float headPitch) {
            pose.pushPose();
            getParentModel().head.translateAndRotate(pose);
            pose.translate(0.0D, HEAD_OFFSET, -0.10D);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-12.0F));
            HaloLayers.render(pose, buffers, ageInTicks, 1.0F, 255);
            pose.popPose();
        }
    }

    private static ResourceLocation variantTexture(int variant) {
        String name = variant == 0 ? "zombie_girl.png" : "zombie_girl_" + variant + ".png";
        return ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID,
                "textures/entity/" + name);
    }

    /**
     * 少女背包界面。参考车万女仆的容器 GUI 设计，把原本独立的“跟随/停留”和“配置（事件簿、人设与 AI、改名）”
     * 全部收进背包底部页签里，继续沿用现有的灰底 + 立体描边背包风格。
     */
    public static class CompanionScreen extends AbstractContainerScreen<ZombieGirl.CompanionMenu> {
        /** 自定义面板背景，仿照原版玩家背包的灰底 + 立体描边风格。 */
        private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(
                EndboundEmber.MODID, "textures/gui/companion_inventory.png");
        /** 活体预览框：照搬原版玩家背包的预览区域（x 26..75、y 8..78），正好落在背景贴图的黑色预览区上。 */
        private static final int PREVIEW_X1 = 26;
        private static final int PREVIEW_Y1 = 8;
        private static final int PREVIEW_X2 = 75;
        private static final int PREVIEW_Y2 = 78;
        private static final int PREVIEW_SCALE = 30;
        private static final float PREVIEW_Y_OFFSET = 0.0625F;
        /** 面板内部底色，与背景贴图灰底一致；非背包页用它盖住原槽位图案。 */
        private static final int PANEL_COLOR = 0xFFC6C6C6;
        /** 浅灰底上的文字颜色，和原版物品栏标签一致。 */
        private static final int LABEL_COLOR = 0x404040;
        /** 内容区与底部页签之间的分隔线 Y（面板相对坐标）。 */
        private static final int DIVIDER_Y = 215;
        /** 底部页签条：放在背景贴图底部约 32px 的空白区，三个页签等宽排布。 */
        private static final int TAB_Y = 222;
        private static final int TAB_X = 8;
        private static final int TAB_WIDTH = 51;
        private static final int TAB_HEIGHT = 20;
        private static final int TAB_GAP = 4;

        /** 少女背包的三个页签：背包、跟随、配置。 */
        private enum Page {
            INVENTORY("gui.endbound_ember.companion.tab_inventory"),
            FOLLOW("gui.endbound_ember.companion.tab_follow"),
            CONFIG("gui.endbound_ember.companion.tab_config");

            private final String translationKey;

            Page(String translationKey) {
                this.translationKey = translationKey;
            }

            Component label() {
                return Component.translatable(this.translationKey);
            }
        }

        private final ZombieGirl girl;
        /** 当前页签；打开界面默认在背包页，切换到配置子界面再返回时靠这个字段保持原页签。 */
        private Page page = Page.INVENTORY;
        private Button crankButton;
        private Button followButton;
        private Button stayButton;
        private EditBox nameBox;

        public CompanionScreen(ZombieGirl.CompanionMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
            this.girl = menu.getEntity();
            this.imageWidth = ZombieGirl.CompanionMenu.IMAGE_WIDTH;
            this.imageHeight = ZombieGirl.CompanionMenu.IMAGE_HEIGHT;
            // 标题放在右上方的空白区（原版玩家背包的标题也在右上），避开左侧装备列与预览框。
            this.titleLabelX = 97;
            this.titleLabelY = 6;
            this.inventoryLabelY = ZombieGirl.CompanionMenu.PLAYER_INV_Y - 10;
        }

        @Override
        protected void init() {
            super.init();
            // init 会在切页、窗口缩放、从事件簿/配置返回时反复调用，先清掉旧控件引用。
            this.crankButton = null;
            this.followButton = null;
            this.stayButton = null;
            this.nameBox = null;
            // 只有背包页显示并允许操作槽位；其他页签把槽位全部隐藏并禁用。
            this.menu.setSlotsActive(this.page == Page.INVENTORY);

            // 底部页签按钮：当前页签禁用按钮，用原版按钮的禁用色表现“选中”。
            Page[] pages = Page.values();
            for (int i = 0; i < pages.length; i++) {
                Page target = pages[i];
                Button tab = Button.builder(target.label(), button -> this.switchPage(target))
                        .bounds(this.leftPos + TAB_X + i * (TAB_WIDTH + TAB_GAP), this.topPos + TAB_Y,
                                TAB_WIDTH, TAB_HEIGHT)
                        .build();
                tab.active = target != this.page;
                this.addRenderableWidget(tab);
            }

            // 按当前页签创建各自的控件。
            switch (this.page) {
                case INVENTORY -> {
                    if (ModList.get().isLoaded("create")) {
                        this.crankButton = this.addRenderableWidget(Button.builder(crankLabel(), button ->
                                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId,
                                        ZombieGirl.CompanionMenu.TOGGLE_HAND_CRANK))
                                .bounds(this.leftPos + 92, this.topPos + 49, 76, 20).build());
                    }
                }
                case FOLLOW -> {
                    boolean sitting = this.girl != null && this.girl.isOrderedToSit();
                    this.followButton = this.addRenderableWidget(Button.builder(
                                    Component.translatable("gui.endbound_ember.girl.follow"),
                                    button -> this.sendInteraction(GirlInteractionPayload.FOLLOW))
                            .bounds(this.leftPos + 8, this.topPos + 96, 76, 20).build());
                    this.followButton.active = sitting;
                    this.stayButton = this.addRenderableWidget(Button.builder(
                                    Component.translatable("gui.endbound_ember.girl.stay"),
                                    button -> this.sendInteraction(GirlInteractionPayload.STAY))
                            .bounds(this.leftPos + 92, this.topPos + 96, 76, 20).build());
                    this.stayButton.active = !sitting;
                }
                case CONFIG -> {
                    // 事件簿与配置界面沿用原有独立 Screen，并把本界面作为 parent，返回后仍停在配置页签。
                    this.addRenderableWidget(Button.builder(Component.translatable("gui.endbound_ember.girl.events"),
                                    button -> this.minecraft.setScreen(new AiMemoryScreen(this, this.entityId())))
                            .bounds(this.leftPos + 8, this.topPos + 16, 160, 20).build());
                    this.addRenderableWidget(Button.builder(Component.translatable("gui.endbound_ember.girl.persona"),
                                    button -> this.minecraft.setScreen(new AiConfigurationScreen(this, this.entityId())))
                            .bounds(this.leftPos + 8, this.topPos + 40, 160, 20).build());
                    this.nameBox = new EditBox(this.font, this.leftPos + 8, this.topPos + 84, 112, 20,
                            Component.translatable("gui.endbound_ember.girl.name"));
                    this.nameBox.setMaxLength(32);
                    this.nameBox.setHint(Component.translatable("gui.endbound_ember.girl.name"));
                    this.addRenderableWidget(this.nameBox);
                    this.addRenderableWidget(Button.builder(Component.translatable("gui.endbound_ember.girl.rename"),
                                    button -> this.rename())
                            .bounds(this.leftPos + 124, this.topPos + 84, 44, 20).build());
                }
            }
        }

        /** 供可选的背包整理适配判断当前是否停在背包页。 */
        public boolean isInventoryPage() {
            return this.page == Page.INVENTORY;
        }

        /** 切换页签：清掉输入焦点后重建控件，槽位开关和各页按钮会随新页签重新生成。 */
        private void switchPage(Page target) {
            if (this.page == target) return;
            this.page = target;
            this.setFocused(null);
            this.rebuildWidgets();
        }

        private int entityId() {
            return this.girl == null ? -1 : this.girl.getId();
        }

        /** 发送跟随/停留指令，服务端校验归属与距离后修改少女状态。 */
        private void sendInteraction(int action) {
            if (this.girl == null) return;
            PacketDistributor.sendToServer(new GirlInteractionPayload(this.girl.getId(), action, ""));
        }

        /** 发送改名指令并清空输入框。 */
        private void rename() {
            if (this.girl == null || this.nameBox == null || this.nameBox.getValue().isBlank()) return;
            PacketDistributor.sendToServer(new GirlInteractionPayload(this.girl.getId(),
                    GirlInteractionPayload.RENAME, this.nameBox.getValue()));
            this.nameBox.setValue("");
        }

        @Override
        protected void containerTick() {
            super.containerTick();
            if (this.crankButton != null) this.crankButton.setMessage(crankLabel());
            if (this.page == Page.FOLLOW && this.girl != null) {
                // 停留状态走同步实体数据，服务端切换后一个 tick 内就会反映到按钮可用状态上。
                boolean sitting = this.girl.isOrderedToSit();
                if (this.followButton != null) this.followButton.active = sitting;
                if (this.stayButton != null) this.stayButton.active = !sitting;
            }
        }

        private Component crankLabel() {
            return Component.translatable(this.girl.hasHandCrankJob()
                    ? "gui.endbound_ember.girl.crank.stop" : "gui.endbound_ember.girl.crank.start");
        }


        @Override
        protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
            int left = this.leftPos;
            int top = this.topPos;

            // 1. 面板背景：三个页签共用同一张背包风格贴图，保留外边框和底部空白条。
            graphics.blit(BACKGROUND, left, top, 0, 0, this.imageWidth, this.imageHeight,
                    this.imageWidth, this.imageHeight);

            // 2. 非背包页：用面板底色盖住背包页原有的槽位图案，只留下外边框。
            if (this.page != Page.INVENTORY) {
                // 贴图内部区域为面板坐标 x∈[1,173)、y∈[1,248)，边框在高光/阴影线上。
                int innerX2 = left + this.imageWidth - 3;
                int innerY2 = top + this.imageHeight - 3;
                if (this.page == Page.FOLLOW) {
                    // 跟随页保留原预览黑框（贴图坐标 x 26..74、y 8..77），只盖住它四周的区域。
                    graphics.fill(left + 1, top + 1, innerX2, top + PREVIEW_Y1, PANEL_COLOR);
                    graphics.fill(left + 1, top + PREVIEW_Y1, left + PREVIEW_X1, top + PREVIEW_Y2, PANEL_COLOR);
                    graphics.fill(left + PREVIEW_X2, top + PREVIEW_Y1, innerX2, top + PREVIEW_Y2, PANEL_COLOR);
                    graphics.fill(left + 1, top + PREVIEW_Y2, innerX2, innerY2, PANEL_COLOR);
                } else {
                    // 配置页不需要预览框，整块内部区域都盖住。
                    graphics.fill(left + 1, top + 1, innerX2, innerY2, PANEL_COLOR);
                }
                // 内容区与底部页签之间画一条细分隔线，延续原版立体描边风格。
                graphics.fill(left + 8, top + DIVIDER_Y, left + this.imageWidth - 8, top + DIVIDER_Y + 1, 0xFF8B8B8B);
                graphics.fill(left + 8, top + DIVIDER_Y + 1, left + this.imageWidth - 8, top + DIVIDER_Y + 2, 0xFFFFFFFF);
            }

            // 3. 少女活体预览：复用原版 InventoryScreen 的方法，鼠标移动时小人会跟着转头。
            if (this.girl != null && this.girl.isAlive()
                    && (this.page == Page.INVENTORY || this.page == Page.FOLLOW)) {
                InventoryScreen.renderEntityInInventoryFollowsMouse(graphics,
                        left + PREVIEW_X1, top + PREVIEW_Y1, left + PREVIEW_X2, top + PREVIEW_Y2,
                        PREVIEW_SCALE, PREVIEW_Y_OFFSET, (float) mouseX, (float) mouseY, this.girl);
            }
        }

        @Override
        protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
            // 背包页保持无文字标签的纯净风格；只在跟随/配置页绘制信息文字（这里的坐标已经相对面板左上角）。
            if (this.girl == null) return;
            if (this.page == Page.FOLLOW) {
                // 预览框右侧显示名字、好感度与当前状态。
                int x = 84;
                int maxWidth = this.imageWidth - x - 8;
                graphics.drawString(this.font,
                        this.font.plainSubstrByWidth(this.girl.getDisplayName().getString(), maxWidth),
                        x, 16, LABEL_COLOR, false);
                graphics.drawString(this.font, Component.translatable("gui.endbound_ember.affection",
                        this.girl.getAffection()), x, 34, LABEL_COLOR, false);
                graphics.drawString(this.font, Component.translatable(this.girl.isOrderedToSit()
                        ? "gui.endbound_ember.girl.state.staying" : "gui.endbound_ember.girl.state.following"),
                        x, 52, LABEL_COLOR, false);
            } else if (this.page == Page.CONFIG) {
                // 显示当前名字，下方是名字输入框与改名按钮。
                int maxWidth = this.imageWidth - 16;
                graphics.drawString(this.font,
                        this.font.plainSubstrByWidth(this.girl.getDisplayName().getString(), maxWidth),
                        8, 68, LABEL_COLOR, false);
            }
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            // AbstractContainerScreen.render 内部已经调用 renderBackground（含 renderBg），不要再重复画一遍。
            super.render(graphics, mouseX, mouseY, partialTick);
            this.renderTooltip(graphics, mouseX, mouseY);
        }

        @Override
        public void removed() {
            // 关闭界面时释放输入焦点，避免 EditBox 仍持有焦点导致中文输入法候选窗残留。
            this.setFocused(null);
            super.removed();
        }
    }
}
