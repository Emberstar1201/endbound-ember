package com.emberstar.endbounember;

import com.emberstar.endbounember.client.AcceleratorTorchModelHandler;
import com.emberstar.endbounember.client.BossMusicConfigScreen;
import com.emberstar.endbounember.client.ElytraSlotLayer;
import com.emberstar.endbounember.client.FlameParticleProvider;
import com.emberstar.endbounember.client.HaloLayers;
import com.emberstar.endbounember.client.LifeHaloLayers;
import com.emberstar.endbounember.client.TimeHaloLayers;
import com.emberstar.endbounember.client.TimeTurbulenceSkyEffects;
import com.emberstar.endbounember.compat.CuriosCompat;
import com.emberstar.endbounember.compat.ysm.YsmAdapter;
import com.emberstar.endbounember.compat.ysm.YsmHeadCapture;
import com.emberstar.endbounember.compat.ysm.YsmHaloRenderer;
import com.emberstar.endbounember.entity.HerobrineBossMusic;
import com.emberstar.endbounember.item.DawnBreakBowItem;
import com.emberstar.endbounember.network.BossMusicLengthPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = EndboundEmber.MODID, dist = Dist.CLIENT)
// You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public class EndboundEmberClient {
    public EndboundEmberClient(ModContainer container) {
        // Allows NeoForge to create a config screen for this mod's configs.
        // The config screen is accessed by going to the Mods screen > clicking on your mod > clicking on config.
        // Do not forget to add translations for your config options to the en_us.json file.
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (minecraft, parent) -> new ConfigurationScreen(container, parent,
                        (screen, type, config, title) -> new BossMusicConfigScreen(screen, type, config, title)));
        container.getEventBus().addListener(AcceleratorTorchModelHandler::onModifyBakingResult);
    }

    @SubscribeEvent
    static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        registerFlameParticle(event, EndboundEmber.ACCELERATOR_FLAME.get(), "accelerator_flame_64");
        registerFlameParticle(event, EndboundEmber.FLAME_OF_THE_TORCH_0.get(), "flame_of_the_torch_0_64");
        registerFlameParticle(event, EndboundEmber.FLAME_OF_THE_TORCH_1.get(), "flame_of_the_torch_1_64");
    }

    /** 注册火焰粒子：低分辨率贴图由粒子 JSON 决定，高分辨率贴图按资源路径切换。 */
    private static void registerFlameParticle(RegisterParticleProvidersEvent event,
            net.minecraft.core.particles.SimpleParticleType type, String highResolutionTexture) {
        ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, highResolutionTexture);
        event.registerSpriteSet(type, sprites -> new FlameParticleProvider(sprites, texture));
    }

    private static boolean endboundEmber$highResolutionTextures;

    /** 高清贴图开关变化时重建区块，让已放下的加速火把立即换贴图。 */
    @SubscribeEvent
    static void refreshChunksOnTextureToggle(ClientTickEvent.Post event) {
        boolean enabled = Config.HIGH_RESOLUTION_FLAME_PARTICLES.get();
        if (enabled == endboundEmber$highResolutionTextures) {
            return;
        }
        endboundEmber$highResolutionTextures = enabled;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            // 方块贴图烘焙进区块网格，需要重建一次才会使用新的精灵。
            minecraft.levelRenderer.allChanged();
        }
    }

    /** 一次生成一个环；直接校正提供器生成的粒子，避免随机初速与寿命留下内圈。 */
    public static void spawnShockwaveRing(double x, double y, double z, boolean enhanced, double radius) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        int travelTicks = 9;
        double startRadius = 1.0D;
        // FlameParticle / RisingParticle 的阻力是 0.96F、重力为零。
        // 第九次移动到达最大半径，随后移除，避免继续漂出十格。
        double friction = (double) 0.96F;
        double speed = (radius - startRadius) * (1.0D - friction)
                / (1.0D - Math.pow(friction, travelTicks));
        int points = Math.max(24, (int) (radius * 12));
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0D * i / points;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            if (enhanced) {
                spawnShockwaveFlame(minecraft, EndboundEmber.FLAME_OF_THE_TORCH_0.get(),
                        x + dx * startRadius, y, z + dz * startRadius, dx * speed, dz * speed, travelTicks);
                spawnShockwaveFlame(minecraft, EndboundEmber.FLAME_OF_THE_TORCH_1.get(),
                        x + dx * startRadius, y, z + dz * startRadius, dx * speed, dz * speed, travelTicks);
            } else {
                spawnShockwaveFlame(minecraft, net.minecraft.core.particles.ParticleTypes.FLAME,
                        x + dx * startRadius, y, z + dz * startRadius, dx * speed, dz * speed, travelTicks);
            }
        }
    }

    private static void spawnShockwaveFlame(Minecraft minecraft,
            net.minecraft.core.particles.SimpleParticleType type, double x, double y, double z,
            double vx, double vz, int travelTicks) {
        // 不走 sendParticles 的随机散射分支；提供器构造后再覆盖随机位置、速度和寿命。
        var particle = minecraft.particleEngine.createParticle(type, x, y, z, 0.0D, 0.0D, 0.0D);
        if (particle == null) return;
        particle.setPos(x, y, z);
        particle.setParticleSpeed(vx, 0.0D, vz);
        // Particle.tick 在 age++ >= lifetime 时移除，恰好允许 travelTicks 次移动。
        particle.setLifetime(travelTicks);
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var dawnBow = EndboundEmber.DAWN_BREAK.get();
            ItemProperties.register(dawnBow, ResourceLocation.withDefaultNamespace("pulling"),
                    (stack, level, entity, seed) -> entity != null && entity.getUseItem() == stack ? 1.0F : 0.0F);
            ItemProperties.register(dawnBow, ResourceLocation.withDefaultNamespace("pull"),
                    (stack, level, entity, seed) -> entity != null && entity.getUseItem() == stack
                            ? Math.min(1.0F, (float) entity.getTicksUsingItem() / DawnBreakBowItem.FULL_DRAW_TICKS) : 0.0F);
            // 「模组高清化」开关：开启时已接入的物品改用 64×64 贴图，每帧按配置读取，无需重载资源。
            var highResolution = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "high_resolution");
            for (var item : java.util.List.of(EndboundEmber.LIFE_STAR.get(), EndboundEmber.END_STAR.get(),
                    EndboundEmber.OCEAN_STAR.get(), EndboundEmber.STARLIGHT_STAR.get(),
                    EndboundEmber.DAWN_STAR.get(), EndboundEmber.VOID_STAR.get(), EndboundEmber.DAWN_ARROW.get(), dawnBow)) {
                ItemProperties.register(item, highResolution,
                        (stack, level, entity, seed) -> Config.HIGH_RESOLUTION_FLAME_PARTICLES.get() ? 1.0F : 0.0F);
            }
            for (var block : EndboundEmber.SEAMLESS_GLASS_BLOCKS) {
                // 与原版保持一致：普通玻璃 cutout，染色与遮光玻璃 translucent
                RenderType renderType = block == EndboundEmber.SEAMLESS_GLASS
                        ? RenderType.cutout()
                        : RenderType.translucent();
                ItemBlockRenderTypes.setRenderLayer(block.get(), renderType);
            }
            for (var block : EndboundEmber.SEAMLESS_GLASS_PANE_BLOCKS) {
                // 玻璃板与原版规则一致
                RenderType renderType = block == EndboundEmber.SEAMLESS_GLASS_PANE
                        ? RenderType.cutout()
                        : RenderType.translucent();
                ItemBlockRenderTypes.setRenderLayer(block.get(), renderType);
            }
            for (var block : EndboundEmber.GLASS_SHAPE_CUTOUT_BLOCKS) {
                ItemBlockRenderTypes.setRenderLayer(block.get(), RenderType.cutout());
            }
            for (var block : EndboundEmber.GLASS_SHAPE_TRANSLUCENT_BLOCKS) {
                ItemBlockRenderTypes.setRenderLayer(block.get(), RenderType.translucent());
            }
        });
        EndboundEmber.LOGGER.info("HELLO FROM CLIENT SETUP");
        EndboundEmber.LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
    }

    /**
     * 登录服务器后把本地实际播放的 BOSS 曲目时长告诉服务端。
     * <p>自定义曲目只存在于客户端资源包，服务端读不到，若按自带曲目计时会在中途重播。</p>
     */
    @SubscribeEvent
    static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        PacketDistributor.sendToServer(
                new BossMusicLengthPayload(HerobrineBossMusic.localLoopTicks()));
    }

    /** 为时间乱流维度类型注册纯白天空与巨型时钟的天空特效 */
    @SubscribeEvent
    static void registerDimensionEffects(
            net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
        event.register(EndboundEmber.id("time_turbulence"), new TimeTurbulenceSkyEffects());
    }

    @SubscribeEvent
    static void addPlayerLayers(EntityRenderersEvent.AddLayers event) {
        // YSM 用自建渲染器接管玩家模型，原版 PlayerRenderer 的层不会被执行，
        // 光环改由 YsmGeoRendererMixin 在 YSM 渲染管线内直接绘制，这里不再重复添加
        if (YsmAdapter.isLoaded()) {
            EndboundEmber.LOGGER.info("[光环诊断] 检测到 YSM，光环改由 YSM 渲染管线绘制，跳过原版渲染层");
            return;
        }
        event.getSkins().forEach(skin -> {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer == null) {
                EndboundEmber.LOGGER.warn("[光环诊断] AddLayers: skin={} 的渲染器为 null", skin);
                return;
            }
            renderer.addLayer(new ElytraSlotLayer(renderer, event.getEntityModels()));
            renderer.addLayer(new HaloLayer(renderer));
            EndboundEmber.LOGGER.info("[光环诊断] AddLayers: skin={}, 渲染器={}, 当前层数={}",
                    skin, renderer.getClass().getName(), countLayers(renderer));
        });
    }

    /** 临时诊断：反射读取渲染器的层数量（{@code layers} 为 protected 字段） */
    private static int countLayers(PlayerRenderer renderer) {
        try {
            java.lang.reflect.Field field = net.minecraft.client.renderer.entity.LivingEntityRenderer.class
                    .getDeclaredField("layers");
            field.setAccessible(true);
            return ((java.util.List<?>) field.get(renderer)).size();
        } catch (ReflectiveOperationException error) {
            return -1;
        }
    }

    /**
     * 客户端指令：切换 YSM 光环渲染。
     * <p>
     * 注册在客户端指令分发器上，不需要 OP 权限，也不会发送到服务器。
     */
    @SubscribeEvent
    static void onRegisterClientCommands(net.neoforged.neoforge.client.event.RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("endbound_ember")
                .then(Commands.literal("ysm_halo")
                        .executes(context -> {
                            boolean enabled = YsmHaloRenderer.toggle();
                            context.getSource().sendSuccess(() -> Component.translatable(
                                    enabled
                                            ? "commands.endbound_ember.ysm_halo.enabled"
                                            : "commands.endbound_ember.ysm_halo.disabled"), false);
                            return enabled ? 1 : 0;
                        })));
    }

    /**
     * 每帧实体渲染结束后清空 YSM 头部捕获，保证光环只用本帧的头部矩阵。
     */
    @SubscribeEvent
    static void clearYsmCaptures(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            YsmHeadCapture.clearFrame();
        }
    }

    /**
     * 玩家渲染器层：在 PlayerModel.head 的局部矩阵上绘制光环。
     * 这样会同步头部俯仰、转头以及睡眠、骑乘等由模型应用的姿态。
     * <p>
     * 头部锚点与跟随方式参考 Halo Mod（作者 Azusa_Ke，MIT License，
     * https://github.com/AzusaKe/Halo），许可证全文见 THIRD-PARTY-NOTICES.md。
     */
    private static final class HaloLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        /**
         * 原版头部锚点下的垂直偏移（格）。
         * <p>模型空间的 Y 轴被实体渲染器整体翻转，因此负值才是向上。
         * 头部模型顶端位于 -0.5，这里取 -0.85，让光环悬浮在头顶上方约 0.35 格。
         */
        private static final double VANILLA_HEAD_OFFSET = -0.85D;

        /**
         * 时光光环悬浮在头顶的高度（格）。
         * <p>头部模型顶端位于 -0.5，这里取 -0.72，让光环压在头顶上方约 0.22 格。
         */
        private static final double TIME_HALO_HEAD_OFFSET = -0.72D;
        /** 生命光环与普通头顶光环共用锚点，独立层内部只做竖直浮动与地球自转。 */
        private static final double LIFE_HALO_HEAD_OFFSET = -0.85D;
        /** 生命光环环面倾斜角度；生命层的浮动先于该倾斜应用。 */
        private static final float LIFE_HALO_TILT = -12.0F;
        /**
         * 头顶时钟的后仰角度（度）。
         * <p>环面默认平躺、正面朝上。模型空间的 X 轴旋转会被实体渲染器的 Y 轴翻转取反，
         * 因此这里取负值，世界空间里就变成让环面后仰，第三人称镜头从斜后上方看过去能看到完整表盘与指针。
         */
        private static final float TIME_HALO_TILT = -30.0F;

        private HaloLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int packedLight, AbstractClientPlayer player,
                float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw,
                float headPitch) {
            net.minecraft.world.item.Item halo = activeHalo(player);
            if (halo == null || player.isInvisible() || player.isSpectator()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
                return;
            }

            pose.pushPose();
            if (halo == EndboundEmber.TIME_HALO.get()) {
                // 时光光环戴在头顶：跟随头部姿态，环面后仰一点方便第三人称看清表盘
                getParentModel().head.translateAndRotate(pose);
                pose.translate(0.0D, TIME_HALO_HEAD_OFFSET, 0.0D);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(TIME_HALO_TILT));
                TimeHaloLayers.render(pose, buffers, player, partialTick);
            } else if (halo == EndboundEmber.LIFE_HALO.get()) {
                // 生命光环使用独立两层动画，避免复用星尘层带入星尘、星点或公转逻辑。
                getParentModel().head.translateAndRotate(pose);
                pose.translate(0.0D, LIFE_HALO_HEAD_OFFSET, -0.10D);
                LifeHaloLayers.render(pose, buffers, ageInTicks, 1.0F, 255, LIFE_HALO_TILT);
            } else {
                getParentModel().head.translateAndRotate(pose);
                // 头部模型原点在头部中心，向上移动到皮肤上方并保留原有视觉偏移。
                pose.translate(0.0D, VANILLA_HEAD_OFFSET, -0.10D);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-12.0F));
                HaloLayers.render(pose, buffers, ageInTicks, 1.0F, 255);
            }
            pose.popPose();
        }
    }

    /**
     * 取当前用于渲染的光环物品，没有则返回 {@code null}。
     * <p>饰品栏（Curios）优先：同时戴着头盔栏与饰品栏光环时，以饰品栏中的那一个为准；
     * 饰品栏没有光环时才回退到头盔栏。同一栏内若有多枚光环，按时光、生命、星尘的顺序取第一个。
     */
    private static net.minecraft.world.item.Item activeHalo(Player player) {
        // Curios 为运行时软依赖，仅在已加载时检查饰品栏，避免未安装时链接错误
        if (ModList.get().isLoaded("curios")) {
            if (CuriosCompat.isEquipped(player, EndboundEmber.TIME_HALO.get())) return EndboundEmber.TIME_HALO.get();
            if (CuriosCompat.isEquipped(player, EndboundEmber.LIFE_HALO.get())) return EndboundEmber.LIFE_HALO.get();
            if (CuriosCompat.isEquipped(player, EndboundEmber.STARDUST_WITCH_HALO.get())) return EndboundEmber.STARDUST_WITCH_HALO.get();
        }
        net.minecraft.world.item.ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.is(EndboundEmber.TIME_HALO.get())) return EndboundEmber.TIME_HALO.get();
        if (head.is(EndboundEmber.LIFE_HALO.get())) return EndboundEmber.LIFE_HALO.get();
        if (head.is(EndboundEmber.STARDUST_WITCH_HALO.get())) return EndboundEmber.STARDUST_WITCH_HALO.get();
        return null;
    }
}
