package com.emberstar.endbounember.compat.ysm;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.EmberStarSorceress;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 用 YSM 的「是，史蒂夫模型」玩家渲染管线渲染星尘魔女，不再依赖车万女仆（TLM）。
 * <p>
 * 原理：YSM 的玩家渲染器（混淆类 {@code Oo00o00OOooooO0OooooOooO}）从玩家附件里读取
 * 模型 id 与动画状态，然后只绘制 YSM 模型，不会画原版皮肤展开层。这里为每个魔女维护一个
 * 离屏 {@link RemotePlayer} 替身（从不加入世界、从不 tick），把魔女实体的姿态同步过去，
 * 再在替身的玩家附件上选择「星荧」模型并调用 YSM 玩家渲染器完成绘制。
 * <p>
 * 光环沿用 {@code YsmGeoRendererMixin} + {@link YsmHaloRenderer} 的既有管线：给替身戴上
 * 星尘魔女光环物品，YSM 渲染完模型后会自动在正确的头部锚点补画光环，与真实玩家佩戴时一致。
 * <p>
 * YSM 内部符号全部混淆，只能反射访问；任何一步失败都会整体禁用并回退到原版 PlayerModel，
 * 保证游戏不会因兼容层崩溃。
 */
public final class SorceressYsmRenderer {
    // YSM 实测按「模型包文件名（含扩展名）」注册 zip 包（内测版注册名即 星荧-内测版1.2.1.zip），
    // 免费版导出的文件名是 星荧.zip；目录名 星荧 作为其他打包形式的候选。
    private static final String MODEL_PACK_ID = "星荧";
    private static final String MODEL_PACK_ZIP_ID = "星荧.zip";
    // 旧内测版注册名，仅作兜底（免费版优先，规避内测版泄露风险）。
    private static final String MODEL_LEGACY_ID = "星荧-内测版1.2.1.zip";
    private static final String TEXTURE_ID = "default";
    private static final String MODEL_OVERRIDE = "endbound_ember.sorceressYsmModel";

    private final EntityRendererProvider.Context context;
    private final WeakHashMap<EmberStarSorceress, Preview> previews = new WeakHashMap<>();
    private Object ysmRenderer;
    private Method renderEntry;
    private Method attachmentLookup;
    private Method setModel;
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
                EndboundEmber.LOGGER.info("[Sorceress YSM] model-id-miss: override={}, candidates=[{}, {}, {}], size={}, related={}, firstKeys={}",
                        System.getProperty(MODEL_OVERRIDE), MODEL_PACK_ID, MODEL_PACK_ZIP_ID, MODEL_LEGACY_ID, keys.size(),
                        related.stream().limit(16).toList(), keys.stream().limit(24).toList());
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            report("registry-diagnostic-unavailable", exception.toString());
        }
    }
    // #endregion

    /** 只要求 YSM 本体，不再依赖车万女仆。 */
    public static boolean isSupported() {
        var mods = ModList.get();
        return mods.getModContainerById(YsmSymbols.MOD_ID)
                .map(mod -> mod.getModInfo().getVersion().toString())
                .filter(version -> version.equals(YsmSymbols.VERIFIED_VERSION)
                        || version.startsWith(YsmSymbols.VERIFIED_VERSION + "-neoforge+mc1.21.1"))
                .isPresent();
    }

    public SorceressYsmRenderer(EntityRendererProvider.Context context) {
        this.context = context;
    }

    /**
     * 把内置的「星荧」免费版模型包复制到 {@code config/yes_steve_model/custom/}。
     * <p>
     * YSM 只扫描该目录下的模型包文件（zip/7z/ysm），不会读取模组资源；这里在客户端模组
     * 构造阶段尽早复制一次，已存在用户同名文件时不覆盖。复制后若 YSM 已完成首轮扫描，
     * 模型会在下一次资源重载 / 游戏重启后出现。
     */
    public static void exportModelPack() {
        try {
            Path dir = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get()
                    .resolve("yes_steve_model").resolve("custom");
            Path target = dir.resolve("星荧.zip");
            if (java.nio.file.Files.exists(target)) return;
            try (InputStream in = SorceressYsmRenderer.class.getResourceAsStream("/data/endbound_ember/ysm/星荧.zip")) {
                if (in == null) {
                    EndboundEmber.LOGGER.warn("[Sorceress YSM] bundled model pack resource is missing");
                    return;
                }
                java.nio.file.Files.createDirectories(dir);
                java.nio.file.Files.copy(in, target);
                EndboundEmber.LOGGER.info("[Sorceress YSM] exported bundled model pack to {}", target);
            }
        } catch (IOException exception) {
            EndboundEmber.LOGGER.warn("[Sorceress YSM] could not export the bundled model pack", exception);
        }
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
            if (ysmRenderer == null && !initRenderer()) return false;
            String modelId = findModelId();
            if (modelId == null) {
                // #region debug-point sorceress-ysm-registry
                reportMissingModel();
                // #endregion
                return false;
            }

            Preview preview = previews.computeIfAbsent(entity, Preview::new);
            if (preview == null || preview.player == null) return false;
            preview.update(entity);
            Object animatable = ((Optional<?>) attachmentLookup.invoke(null, preview.player)).orElse(null);
            if (animatable == null) {
                report("attachment-missing", "YSM did not create a player animation attachment");
                return false;
            }
            if (!modelId.equals(preview.modelId)) {
                setModel.invoke(animatable, modelId, TEXTURE_ID);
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

            // YSM 玩家渲染器内部会先做根变换与骨骼渲染，再经 LivingRendererMixin 回到
            // EntityRenderer#render（只处理拴绳与名牌，不画原版模型）；替身显示名为空，名牌自然跳过。
            renderEntry.invoke(ysmRenderer, preview.player, yaw, partialTick, pose, buffers, light);
            // #region debug-point sorceress-ysm-render
            report("ysm-render-returned", modelId);
            // #endregion
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            disabled = true;
            previews.clear();
            EndboundEmber.LOGGER.warn("Could not render the sorceress using the YSM player pipeline; using PlayerModel", exception);
            return false;
        }
    }

    private boolean initRenderer() {
        try {
            Class<?> rendererClass = Class.forName(YsmSymbols.PLAYER_RENDERER);
            ysmRenderer = rendererClass.getConstructor(EntityRendererProvider.Context.class).newInstance(context);
            renderEntry = rendererClass.getMethod(YsmSymbols.PLAYER_RENDER_ENTRY,
                    Player.class, float.class, float.class, PoseStack.class, MultiBufferSource.class, int.class);
            attachmentLookup = Class.forName(YsmSymbols.PLAYER_ATTACHMENT)
                    .getMethod(YsmSymbols.PLAYER_ATTACHMENT_LOOKUP, Player.class);
            setModel = Class.forName(YsmSymbols.ANIMATABLE_BASE)
                    .getMethod(YsmSymbols.ANIMATABLE_SET_MODEL, String.class, String.class);
            lookupModel = Class.forName(YsmSymbols.CLIENT_MODELS)
                    .getMethod(YsmSymbols.CLIENT_MODEL_LOOKUP, String.class);
            Class<?> animatedEntity = Class.forName(YsmSymbols.ANIMATABLE_ENTITY);
            modelReady = animatedEntity.getMethod(YsmSymbols.CLIENT_MODEL_READY);
            animationFrame = animatedEntity.getMethod(YsmSymbols.CLIENT_ANIMATION_FRAME, float.class);
            return true;
        } catch (ReflectiveOperationException | LinkageError exception) {
            disabled = true;
            report("init-failed", exception.toString());
            ysmRenderer = null;
            return false;
        }
    }

    private String findModelId() throws ReflectiveOperationException {
        String override = System.getProperty(MODEL_OVERRIDE);
        if (override != null && !override.isBlank()) return hasModel(override) ? override : null;
        if (hasModel(MODEL_PACK_ID)) return MODEL_PACK_ID;
        if (hasModel(MODEL_PACK_ZIP_ID)) return MODEL_PACK_ZIP_ID;
        // 注册名随打包方式变化（zip 名、目录名、版本号后缀等），按表内实际键模糊匹配免费版。
        String fuzzy = fuzzyMatchFreePack();
        if (fuzzy != null) return fuzzy;
        return hasModel(MODEL_LEGACY_ID) ? MODEL_LEGACY_ID : null;
    }

    /** 在 YSM 模型表里找以「星荧」开头且不含「内测」的注册名（免费版各版本通用）。 */
    private String fuzzyMatchFreePack() throws ReflectiveOperationException {
        if (modelTable == null) modelTable = lookupModel.getDeclaringClass().getMethod(YsmSymbols.CLIENT_MODEL_TABLE);
        for (Object key : ((Map<?, ?>) modelTable.invoke(null)).keySet()) {
            String id = String.valueOf(key);
            if (id.startsWith(MODEL_PACK_ID) && !id.contains("内测")) return id;
        }
        return null;
    }

    private boolean hasModel(String id) throws ReflectiveOperationException {
        return ((Optional<?>) lookupModel.invoke(null, id)).isPresent();
    }

    /** 离屏替身：只用于喂给 YSM 的玩家渲染管线，从不加入世界，也从不参与游戏逻辑。 */
    private static final class Preview {
        final RemotePlayer player;
        String modelId;
        private int lastTick = Integer.MIN_VALUE;

        private Preview(EmberStarSorceress entity) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null) {
                player = null;
                return;
            }
            player = new RemotePlayer(level, new GameProfile(UUID.randomUUID(), ""));
            // 光环交给 YsmHaloRenderer：替身佩戴星尘魔女光环后，YSM 渲染完模型会自动补画。
            player.setItemSlot(EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(
                    EndboundEmber.STARDUST_WITCH_HALO.get()));
        }

        private void update(EmberStarSorceress entity) {
            player.setPos(entity.getX(), entity.getY(), entity.getZ());
            player.xo = entity.xo;
            player.yo = entity.yo;
            player.zo = entity.zo;
            player.setYRot(entity.getYRot());
            player.yRotO = entity.yRotO;
            player.setXRot(entity.getXRot());
            player.xRotO = entity.xRotO;
            player.yBodyRot = entity.yBodyRot;
            player.yBodyRotO = entity.yBodyRotO;
            player.yHeadRot = entity.yHeadRot;
            player.yHeadRotO = entity.yHeadRotO;
            player.setDeltaMovement(entity.getDeltaMovement());
            // 魔女悬停时不会更新落地标志；只让渲染替身视为站在地面，避免 YSM 循环播放跳跃。
            player.setOnGround(true);
            player.setPose(entity.getPose());
            player.setHealth(player.getMaxHealth() * entity.getHealth() / entity.getMaxHealth());
            player.hurtTime = entity.hurtTime;
            player.deathTime = entity.deathTime;
            player.tickCount = entity.tickCount;
            if (lastTick != entity.tickCount) {
                player.walkAnimation.update(entity.walkAnimation.speed(), 1.0F);
                lastTick = entity.tickCount;
            }
        }
    }
}
