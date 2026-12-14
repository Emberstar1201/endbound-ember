package com.emberstar.endbounember.compat.ysm;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.HaloLayers;
import com.emberstar.endbounember.entity.EmberStarSorceress;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.EntityMaidRenderer;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.GeoLayerRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.IGeoEntityRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.util.RenderUtils;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Mob;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

/** Uses YSM's registered TLM renderer; the client-only maid is never added to the level or ticked. */
public final class SorceressYsmRenderer {
    private static final String MAID_MOD_ID = "touhou_little_maid";
    // YSM 2.6.5 用完整的 ZIP 文件名作为已加载模型的 ID。
    private static final String MODEL_PACK_ID = "星荧-内测版1.2.1.zip";
    private static final String MODEL_ROOT_ID = "星荧-内测版1.2";
    private static final String TEXTURE_ID = "default";
    private static final String MODEL_OVERRIDE = "endbound_ember.sorceressYsmModel";

    private final EntityRendererProvider.Context context;
    private final WeakHashMap<EmberStarSorceress, Preview> previews = new WeakHashMap<>();
    private IGeoEntityRenderer<Mob> renderer;
    private Method lookupModel;
    private Method modelReady;
    private Method animationFrame;
    private boolean disabled;

    // #region debug-point sorceress-ysm-stages
    private final Set<String> reportedStages = new HashSet<>();
    private Method modelTable;

    private void report(String stage, Object detail) {
        if (reportedStages.add(stage)) EndboundEmber.LOGGER.info("[Sorceress YSM] {}: {}", stage, detail);
    }

    private void reportMissingModel() {
        if (reportedStages.contains("model-id-miss") || reportedStages.contains("registry-diagnostic-unavailable")) return;
        try {
            if (modelTable == null) modelTable = lookupModel.getDeclaringClass().getMethod(YsmSymbols.CLIENT_MODEL_TABLE);
            var table = (Map<?, ?>) modelTable.invoke(null);
            if (table.isEmpty()) {
                report("registry-empty", "waiting for YSM's client model table");
            } else if (reportedStages.add("model-id-miss")) {
                var keys = table.keySet().stream().map(Object::toString).sorted().toList();
                var related = keys.stream().filter(key -> key.contains("星荧")).toList();
                EndboundEmber.LOGGER.info("[Sorceress YSM] model-id-miss: override={}, candidates=[{}, {}], size={}, related={}, firstKeys={}",
                        System.getProperty(MODEL_OVERRIDE), MODEL_PACK_ID, MODEL_ROOT_ID, keys.size(),
                        related.stream().limit(16).toList(), keys.stream().limit(24).toList());
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            report("registry-diagnostic-unavailable", exception.toString());
        }
    }
    // #endregion

    public static boolean isSupported() {
        var mods = ModList.get();
        return mods.isLoaded(MAID_MOD_ID) && mods.getModContainerById(YsmSymbols.MOD_ID)
                .map(mod -> mod.getModInfo().getVersion().toString())
                .filter(version -> version.equals(YsmSymbols.VERIFIED_VERSION)
                        || version.startsWith(YsmSymbols.VERIFIED_VERSION + "-neoforge+mc1.21.1"))
                .isPresent();
    }

    public SorceressYsmRenderer(EntityRendererProvider.Context context) {
        this.context = context;
    }

    public boolean render(EmberStarSorceress entity, float yaw, float partialTick,
            PoseStack pose, MultiBufferSource buffers, int light) {
        if (disabled || Minecraft.getInstance().player == null || entity.isInvisible()
                || entity.isPassenger() || entity.isVehicle()) {
            // #region debug-point sorceress-ysm-preconditions
            if (!disabled) report("entity-precondition", "noPlayer=" + (Minecraft.getInstance().player == null)
                    + ", invisible=" + entity.isInvisible() + ", passenger=" + entity.isPassenger() + ", vehicle=" + entity.isVehicle());
            // #endregion
            return false;
        }
        try {
            if (renderer == null && !initRenderer()) return false;
            String modelId = findModelId();
            if (modelId == null) {
                // #region debug-point sorceress-ysm-registry
                reportMissingModel();
                // #endregion
                return false;
            }

            Preview preview = previews.computeIfAbsent(entity, Preview::new);
            preview.update(entity);
            var animatable = renderer.getGeoEntity(preview.maid);
            if (!modelId.equals(preview.modelId)) {
                animatable.setYsmModel(modelId, TEXTURE_ID);
                preview.modelId = modelId;
            }
            // #region debug-point sorceress-ysm-readiness
            if (!Boolean.TRUE.equals(modelReady.invoke(animatable))) {
                report("model-not-ready", modelId);
                return false;
            }
            if (animationFrame.invoke(animatable, partialTick) == null) {
                report("frame-null", modelId);
                return false;
            }
            // #endregion

            // Isolate the stack: if foreign render code throws after a push, vanilla can still render this frame.
            PoseStack modelPose = new PoseStack();
            modelPose.last().pose().set(pose.last().pose());
            modelPose.last().normal().set(pose.last().normal());
            renderer.geoRender(preview.maid, yaw, partialTick, modelPose, buffers, light);
            // #region debug-point sorceress-ysm-render
            report("geo-render-returned", modelId);
            // #endregion
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            disabled = true;
            previews.clear();
            EndboundEmber.LOGGER.warn("Could not render the sorceress using the YSM/TLM client bridge; using PlayerModel", exception);
            return false;
        }
    }

    private boolean initRenderer() throws ReflectiveOperationException {
        // TLM's factory is installed by YSM; it may not yet be available during renderer construction.
        var factory = EntityMaidRenderer.YSM_ENTITY_MAID_RENDERER;
        // #region debug-point sorceress-ysm-factory
        if (factory == null) {
            report("factory-missing", "TLM has not received a YSM renderer factory");
            return false;
        }
        var delegate = factory.apply(context);
        if (delegate == null) {
            report("factory-returned-null", "TLM's YSM renderer factory returned no delegate");
            return false;
        }
        // #endregion
        lookupModel = Class.forName(YsmSymbols.CLIENT_MODELS)
                .getMethod(YsmSymbols.CLIENT_MODEL_LOOKUP, String.class);
        var animatedEntity = Class.forName(YsmSymbols.ANIMATABLE_ENTITY);
        modelReady = animatedEntity.getMethod(YsmSymbols.CLIENT_MODEL_READY);
        animationFrame = animatedEntity.getMethod(YsmSymbols.CLIENT_ANIMATION_FRAME, float.class);
        delegate.addGeoLayerRenderer(new Halo(delegate));
        renderer = delegate;
        return true;
    }

    private String findModelId() throws ReflectiveOperationException {
        String override = System.getProperty(MODEL_OVERRIDE);
        if (override != null && !override.isBlank()) return hasModel(override) ? override : null;
        if (hasModel(MODEL_PACK_ID)) return MODEL_PACK_ID;
        return hasModel(MODEL_ROOT_ID) ? MODEL_ROOT_ID : null;
    }

    private boolean hasModel(String id) throws ReflectiveOperationException {
        return ((Optional<?>) lookupModel.invoke(null, id)).isPresent();
    }

    private static final class Preview {
        private final EntityMaid maid;
        private String modelId;
        private int lastTick = Integer.MIN_VALUE;

        private Preview(EmberStarSorceress entity) {
            maid = new EntityMaid(entity.level());
            maid.setIsYsmModel(true);
        }

        private void update(EmberStarSorceress entity) {
            maid.setPos(entity.getX(), entity.getY(), entity.getZ());
            maid.xo = entity.xo;
            maid.yo = entity.yo;
            maid.zo = entity.zo;
            maid.setYRot(entity.getYRot());
            maid.yRotO = entity.yRotO;
            maid.setXRot(entity.getXRot());
            maid.xRotO = entity.xRotO;
            maid.yBodyRot = entity.yBodyRot;
            maid.yBodyRotO = entity.yBodyRotO;
            maid.yHeadRot = entity.yHeadRot;
            maid.yHeadRotO = entity.yHeadRotO;
            maid.setDeltaMovement(entity.getDeltaMovement());
            // 魔女悬停时不会更新落地标志；只让渲染替身视为站在地面，避免 YSM 循环播放跳跃。
            maid.setOnGround(true);
            maid.setPose(entity.getPose());
            maid.setHealth(maid.getMaxHealth() * entity.getHealth() / entity.getMaxHealth());
            maid.hurtTime = entity.hurtTime;
            maid.deathTime = entity.deathTime;
            maid.tickCount = entity.tickCount;
            if (lastTick != entity.tickCount) {
                maid.walkAnimation.update(entity.walkAnimation.speed(), 1.0F);
                lastTick = entity.tickCount;
            }
        }
    }

    private static final class Halo extends GeoLayerRenderer<Mob, IGeoEntityRenderer<Mob>> {
        private Halo(IGeoEntityRenderer<Mob> renderer) {
            super(renderer);
        }

        @Override
        public Halo copy(IGeoEntityRenderer<Mob> renderer) {
            return new Halo(renderer);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Mob maid, float limbSwing,
                float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
            var model = getLocationModel(maid);
            pose.pushPose();
            try {
                if (model != null && !model.headBones().isEmpty()) {
                    RenderUtils.prepMatrixForLocator(pose, model.headBones());
                    pose.translate(0.0D, 0.90D, -0.10D);
                } else {
                    // 星荧有 Head 骨骼，但原包没有声明 Head locator；按模型身高悬浮。
                    pose.translate(0.0D, 2.50D, -0.10D);
                }
                pose.mulPose(Axis.XP.rotationDegrees(-12.0F));
                HaloLayers.render(pose, buffers, age, 1.0F, 255);
            } finally {
                pose.popPose();
            }
        }
    }
}
