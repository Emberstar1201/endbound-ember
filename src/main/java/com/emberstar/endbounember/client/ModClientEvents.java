package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.TaczCompat;
import com.emberstar.endbounember.compat.ysm.SorceressYsmRenderer;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import com.emberstar.endbounember.entity.ModEntities;
import com.emberstar.endbounember.entity.Anahita;
import com.emberstar.endbounember.entity.DrownedGirl;
import com.emberstar.endbounember.entity.HumanGirl;
import com.emberstar.endbounember.entity.Herobrine;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.entity.EmberStarSorceress;
import com.emberstar.endbounember.entity.DawnJudgementThunder;
import com.emberstar.endbounember.network.CompanionHaloPayload;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import net.minecraft.client.gui.components.Button;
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

/** 丧尸娘的客户端模型和渲染器注册。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public class ModClientEvents {
    public static final ModelLayerLocation ZOMBIE_GIRL_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "zombie_girl"), "main");
    public static final ModelLayerLocation DROWNED_GIRL_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "drowned_girl"), "main");
    public static final ModelLayerLocation HUMAN_GIRL_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "human_girl"), "main");
    public static final ModelLayerLocation EMBERSTAR_SORCERESS_LAYER = ModelLayers.PLAYER_SLIM;

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(ZOMBIE_GIRL_LAYER, ZombieGirlModel::createBodyLayer);
        event.registerLayerDefinition(DROWNED_GIRL_LAYER, ZombieGirlModel::createBodyLayer);
        event.registerLayerDefinition(HUMAN_GIRL_LAYER, ZombieGirlModel::createBodyLayer);
        event.registerLayerDefinition(NetherMeteorModel.LAYER, NetherMeteorModel::createBodyLayer);
        event.registerLayerDefinition(QuartzCrossModel.LAYER, QuartzCrossModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.ZOMBIE_GIRL.get(), ZombieGirlRenderer::new);
        event.registerEntityRenderer(ModEntities.DROWNED_GIRL.get(), DrownedGirlRenderer::new);
        event.registerEntityRenderer(ModEntities.HUMAN_GIRL.get(), HumanGirlRenderer::new);
        event.registerEntityRenderer(ModEntities.EMBERSTAR_SORCERESS.get(), EmberStarSorceressRenderer::new);
        event.registerEntityRenderer(ModEntities.ANAHITA.get(), AnahitaRenderer::new);
        event.registerEntityRenderer(ModEntities.DAWN_SWORD_QI.get(), context -> new DawnSwordQiRenderer<>(context,
                entity -> entity.isSoulFire() ? DawnSwordQiRenderer.BLUE_COLOR : DawnSwordQiRenderer.WHITE_COLOR));
        event.registerEntityRenderer(ModEntities.ANAHITA_SWORD_QI.get(), context -> new DawnSwordQiRenderer<>(context,
                entity -> DawnSwordQiRenderer.ANAHITA_COLOR));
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
        private static final ResourceLocation GUI_TEXTURE = ResourceLocation.fromNamespaceAndPath(
                EndboundEmber.MODID, "textures/disenchantment_table_gui.png");

        private DisenchantmentTableScreen(com.emberstar.endbounember.menu.DisenchantmentTableMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
            this.imageWidth = 176;
            this.imageHeight = 166;
            this.inventoryLabelY = 72;
            this.titleLabelX = 8;
            this.titleLabelY = 6;
        }

        @Override
        protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
            int left = (width - imageWidth) / 2;
            int top = (height - imageHeight) / 2;
            graphics.blit(GUI_TEXTURE, left, top, 0, 0, imageWidth, imageHeight, 256, 256);
        }

        @Override
        protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
            graphics.drawString(font, title, titleLabelX, titleLabelY, 0x404040, false);
            graphics.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xFFFFFF, false);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics, mouseX, mouseY, partialTick);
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
            if (TaczCompat.isGun(entity.getMainHandItem())) {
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
            if (entity instanceof DrownedGirl) {
                boolean fullySubmerged = entity.isInWater() && entity.isEyeInFluid(net.minecraft.tags.FluidTags.WATER);
                boolean headAboveWater = entity.isInWater() && !entity.isEyeInFluid(net.minecraft.tags.FluidTags.WATER);
                this.hair.visible = !fullySubmerged;
                this.jacket.visible = !fullySubmerged && !headAboveWater;
                this.rightSleeve.visible = !fullySubmerged && !headAboveWater;
                this.leftSleeve.visible = !fullySubmerged && !headAboveWater;
                this.rightPants.visible = !fullySubmerged && !headAboveWater;
                this.leftPants.visible = !fullySubmerged && !headAboveWater;
            } else {
                this.hair.visible = true;
                this.jacket.visible = true;
                this.rightSleeve.visible = true;
                this.leftSleeve.visible = true;
                this.rightPants.visible = true;
                this.leftPants.visible = true;
            }
        }
    }

    public static class DrownedGirlRenderer extends MobRenderer<DrownedGirl, ZombieGirlModel<DrownedGirl>> {
        public DrownedGirlRenderer(EntityRendererProvider.Context context) {
            super(context, new ZombieGirlModel<DrownedGirl>(context.bakeLayer(DROWNED_GIRL_LAYER)), 0.5F);
            this.addLayer(new ItemInHandLayer<DrownedGirl, ZombieGirlModel<DrownedGirl>>(this, context.getItemInHandRenderer()));
            this.addLayer(new GirlHaloLayer<>(this));
        }
        @Override
        public ResourceLocation getTextureLocation(DrownedGirl entity) {
            return variantTexture(entity.getSkinVariant());
        }
    }

    public static class HumanGirlRenderer extends MobRenderer<HumanGirl, ZombieGirlModel<HumanGirl>> {
        public HumanGirlRenderer(EntityRendererProvider.Context context) {
            super(context, new ZombieGirlModel<HumanGirl>(context.bakeLayer(HUMAN_GIRL_LAYER)), 0.5F);
            this.addLayer(new ItemInHandLayer<HumanGirl, ZombieGirlModel<HumanGirl>>(this, context.getItemInHandRenderer()));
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
            this.addLayer(new ItemInHandLayer<ZombieGirl, ZombieGirlModel<ZombieGirl>>(this, context.getItemInHandRenderer()));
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

        private final SorceressYsmRenderer ysmRenderer;
        private boolean loggedYsmUnavailable;

        public EmberStarSorceressRenderer(EntityRendererProvider.Context context) {
            // 使用 Alex（纤细）模型，贴合星尘魔女的形象设定。
            super(context, new PlayerModel<>(context.bakeLayer(EMBERSTAR_SORCERESS_LAYER), true), 0.5F);
            this.addLayer(new SorceressHaloLayer(this));
            ysmRenderer = ModList.get().isLoaded("touhou_little_maid") && SorceressYsmRenderer.isSupported()
                    ? new SorceressYsmRenderer(context) : null;
        }

        @Override
        public void render(EmberStarSorceress entity, float yaw, float partialTick,
                PoseStack pose, MultiBufferSource buffers, int packedLight) {
            // #region debug-point sorceress-ysm-gate
            if (ysmRenderer == null && !loggedYsmUnavailable
                    && (ModList.get().isLoaded("touhou_little_maid") || ModList.get().isLoaded("yes_steve_model"))) {
                loggedYsmUnavailable = true;
                var version = ModList.get().getModContainerById("yes_steve_model")
                        .map(mod -> mod.getModInfo().getVersion().toString()).orElse("absent");
                EndboundEmber.LOGGER.info("[Sorceress YSM] gate-rejected: TLM={}, YSM={}",
                        ModList.get().isLoaded("touhou_little_maid"), version);
            }
            // #endregion
            if (ysmRenderer == null || !ysmRenderer.render(entity, yaw, partialTick, pose, buffers, packedLight)) {
                super.render(entity, yaw, partialTick, pose, buffers, packedLight);
            } else if (shouldShowName(entity)) {
                renderNameTag(entity, entity.getDisplayName(), pose, buffers, packedLight, partialTick);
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

        private final ZombieGirl girl;
        private Button crankButton;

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
            if (!ModList.get().isLoaded("create")) return;
            this.crankButton = this.addRenderableWidget(Button.builder(crankLabel(), button ->
                    this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId,
                            ZombieGirl.CompanionMenu.TOGGLE_HAND_CRANK))
                    .bounds(this.leftPos + 92, this.topPos + 49, 76, 20).build());
        }

        @Override
        protected void containerTick() {
            super.containerTick();
            if (this.crankButton != null) this.crankButton.setMessage(crankLabel());
        }

        private Component crankLabel() {
            return Component.translatable(this.girl.hasHandCrankJob()
                    ? "gui.endbound_ember.girl.crank.stop" : "gui.endbound_ember.girl.crank.start");
        }

        @Override
        protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
            int left = (this.width - this.imageWidth) / 2;
            int top = (this.height - this.imageHeight) / 2;

            // 1. 面板背景
            graphics.blit(BACKGROUND, left, top, 0, 0, this.imageWidth, this.imageHeight,
                    this.imageWidth, this.imageHeight);

            // 2. 少女活体预览：复用原版 InventoryScreen 的方法，鼠标移动时小人会跟着转头。
            if (this.girl != null && this.girl.isAlive()) {
                InventoryScreen.renderEntityInInventoryFollowsMouse(graphics,
                        left + PREVIEW_X1, top + PREVIEW_Y1, left + PREVIEW_X2, top + PREVIEW_Y2,
                        PREVIEW_SCALE, PREVIEW_Y_OFFSET, (float) mouseX, (float) mouseY, this.girl);
            }

        }

        @Override
        protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
            // 参考截图不带任何文字标签，保持界面纯净，故不绘制标题与物品栏标签。
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            this.renderBackground(graphics, mouseX, mouseY, partialTick);
            super.render(graphics, mouseX, mouseY, partialTick);
            this.renderTooltip(graphics, mouseX, mouseY);
        }
    }
}
