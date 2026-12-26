/*
 * Hardware queries and GPU utilization formatting follow BetterF3 SystemModule.
 * Copyright (c) 2020 - 2024 cominixo / TreyRuffy
 * MIT License — full notice: META-INF/licenses/BetterF3-MIT.txt
 * https://github.com/TreyRuffy/BetterF3
 */
package com.emberstar.endbounember.client;

import com.mojang.blaze3d.platform.GlUtil;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** 由 F3 切换的可拖动性能读数。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class FPSHud {

    // ===== 信息栏位置与外观 =====

    private static final int MARGIN = 6;
    private static final int ROW_GAP = 2;

    private static final int LABEL_COLOR = 0xFFCCCCCC;
    private static final int VALUE_COLOR = 0xFFF2F2F2;

    /** 帧率低于该值显示红色。 */
    private static final int FPS_LOW_THRESHOLD = 30;
    /** 帧率高于该值显示绿色，中间为白色。 */
    private static final int FPS_HIGH_THRESHOLD = 60;
    private static final int FPS_LOW_COLOR = 0xFFFF5555;
    private static final int FPS_MID_COLOR = 0xFFFFFFFF;
    private static final int FPS_HIGH_COLOR = 0xFF55FF55;


    // 独立实现；信息分组参考 BetterF3（TreyRuffy / cominixo，MIT）。
    // 上游：https://github.com/TreyRuffy/BetterF3 ，不加载其代码或 Cloth Config。
    /** 最近 1200 个实际渲染帧，而不是固定秒数或每 tick 重复采集的 FPS。 */
    private static final int SAMPLE_WINDOW = 1200;
    private static final long[] SAMPLES = new long[SAMPLE_WINDOW];
    private static final long[] SORT_SCRATCH = new long[SAMPLE_WINDOW];
    private static int sampleCursor;
    private static int sampleCount;
    private static long lastFrameNanos;
    private static long lastRefreshNanos;
    private static Object sampledLevel;
    private static int onePercentLowFps;
    private static int averageFps;
    private static List<List<Segment>> cachedRows = List.of(List.of(new Segment("FPS --", VALUE_COLOR)));
    private static int performanceRow;
    private static final java.lang.management.OperatingSystemMXBean OPERATING_SYSTEM = ManagementFactory.getOperatingSystemMXBean();
    private static long lastHardwareRefreshNanos;
    private static double cpuLoad = -1.0;
    private static String cpuModel;
    private static String gpuModel;

    private FPSHud() {
    }

    private static boolean visible;
    private static final long SLIDE_DURATION_NANOS = 350_000_000L;
    private static float animationProgress;
    private static long lastAnimationNanos;

    public static void toggleVisibility() {
        updateAnimation(System.nanoTime());
        visible = !visible;
        lastRefreshNanos = 0L;
    }

    private static void updateAnimation(long now) {
        if (lastAnimationNanos != 0L) {
            float step = (now - lastAnimationNanos) / (float) SLIDE_DURATION_NANOS;
            animationProgress = Mth.clamp(animationProgress + (visible ? step : -step), 0.0F, 1.0F);
        }
        lastAnimationNanos = now;
    }

    /** 入场开始即隐藏小地图，退场结束才释放；不触碰小地图自身的开关和配置。 */
    public static boolean shouldHideMinimap() {
        Minecraft minecraft = Minecraft.getInstance();
        return FreeCameraClient.isActive() || isVisible(minecraft) || (isEnabled() && minecraft.level != null
                && minecraft.screen instanceof PositionScreen);
    }

    public static void resetVisibility() {
        visible = false;
        animationProgress = 0.0F;
        lastAnimationNanos = 0L;
        lastFrameNanos = lastRefreshNanos = 0L;
        sampleCount = sampleCursor = 0;
        averageFps = onePercentLowFps = 0;
        cachedRows = List.of(List.of(new Segment("FPS --", VALUE_COLOR)));
    }

    private static boolean isVisible(Minecraft minecraft) {
        return (visible || animationProgress > 0.0F) && minecraft.player != null && isEnabled()
                && !minecraft.options.hideGui && !minecraft.getDebugOverlay().showDebugScreen();
    }

    /** 只让原版渲染循环开启 GPU 计时，不改变其他 HUD 读取到的 F3 状态。 */
    public static boolean needsGpuTiming() {
        Minecraft minecraft = Minecraft.getInstance();
        return isEnabled() && minecraft.level != null
                && (isVisible(minecraft) || minecraft.screen instanceof PositionScreen);
    }

    // ==================== 采样 ====================

    public static boolean isEnabled() {
        return Config.FPS_HUD_ENABLED.get() && !ModList.get().isLoaded("betterf3");
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isEnabled() || minecraft.level == null) {
            resetVisibility();
            return;
        }
        updateAnimation(System.nanoTime());
        boolean active = isEnabled() && minecraft.level != null && !minecraft.isPaused()
                && (isVisible(minecraft) || minecraft.screen instanceof PositionScreen);
        if (!active || sampledLevel != minecraft.level) {
            lastFrameNanos = 0L;
            sampleCount = sampleCursor = 0;
            averageFps = onePercentLowFps = 0;
            sampledLevel = minecraft.level;
        }
        if (!active) return;
        long now = System.nanoTime();
        if (lastFrameNanos != 0L && now > lastFrameNanos) {
            SAMPLES[sampleCursor] = now - lastFrameNanos;
            sampleCursor = (sampleCursor + 1) % SAMPLE_WINDOW;
            sampleCount = Math.min(sampleCount + 1, SAMPLE_WINDOW);
        }
        lastFrameNanos = now;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isEnabled()) resetVisibility();
        if (!(isVisible(minecraft) || minecraft.screen instanceof PositionScreen)) return;
        long now = System.nanoTime();
        if (now - lastRefreshNanos < 250_000_000L) return;
        lastRefreshNanos = now;
        recomputeStats();
        // 型号沿用 BetterF3 SystemModule 的 GlUtil 接口，只获取一次；系统 CPU 每秒采样一次。
        if (cpuModel == null) {
            cpuModel = compactHardwareName(GlUtil.getCpuInfo());
            gpuModel = compactHardwareName(GlUtil.getRenderer());
        }
        if (now - lastHardwareRefreshNanos >= 1_000_000_000L) {
            lastHardwareRefreshNanos = now;
            if (OPERATING_SYSTEM instanceof com.sun.management.OperatingSystemMXBean system) {
                cpuLoad = system.getCpuLoad();
            }
        }
        // 世界查询和文本构建仅每秒四次，渲染线程逐帧只绘制缓存。
        cachedRows = buildRows(minecraft);
    }

    private static void recomputeStats() {
        if (sampleCount == 0) return;
        System.arraycopy(SAMPLES, 0, SORT_SCRATCH, 0, sampleCount);
        Arrays.sort(SORT_SCRATCH, 0, sampleCount);
        double total = 0;
        for (int i = 0; i < sampleCount; i++) total += SORT_SCRATCH[i];
        double averageNanos = total / sampleCount;
        averageFps = (int) Math.round(1_000_000_000.0 / averageNanos);
        // 1% low 定义为最慢 1% 帧耗时的平均值取倒数，不是 FPS 整数的分位数。
        int slowCount = Math.max(1, (int) Math.ceil(sampleCount * 0.01));
        double slowTotal = 0;
        for (int i = sampleCount - slowCount; i < sampleCount; i++) slowTotal += SORT_SCRATCH[i];
        onePercentLowFps = (int) Math.round(1_000_000_000.0 * slowCount / slowTotal);
    }

    // ==================== 渲染 ====================

    @SubscribeEvent
    public static void hideYsmPaperDoll(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        // YSM 2.6.5 的纸娃娃是独立 GUI 层；仅跳过本次绘制，不修改其开关或世界模型渲染。
        var layer = event.getName();
        if (layer.getNamespace().equals("yes_steve_model") && layer.getPath().equals("ysm_extra_player")
                && shouldHideMinimap()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isVisible(minecraft) || minecraft.screen instanceof PositionScreen) return;
        GuiGraphics graphics = event.getGuiGraphics();
        // 独立的时间驱动平滑曲线：不依赖 FPS，开关中途可连续反向，关闭时保留缓存供退场绘制。
        float openness = animationProgress * animationProgress * (3.0F - 2.0F * animationProgress);
        drawReadout(graphics, minecraft, Config.FPS_HUD_X.get(), Config.FPS_HUD_Y.get(), true, openness);
    }

    private static Bounds drawReadout(GuiGraphics graphics, Minecraft minecraft, int horizontal, int vertical,
            boolean shadow, float openness) {
        Font font = minecraft.font;
        List<List<Segment>> rows = cachedRows;
        int split = Math.min(performanceRow, rows.size());
        int leftWidth = 0;
        int rightWidth = 0;
        for (int index = 0; index < rows.size(); index++) {
            int rowWidth = 0;
            for (Segment segment : rows.get(index)) rowWidth += font.width(segment.text());
            if (index < split) leftWidth = Math.max(leftWidth, rowWidth);
            else rightWidth = Math.max(rightWidth, rowWidth);
        }
        // 两栏共享缩放，始终留出中缝；宽屏保持左右靠边，小窗口等比例收缩避免相互覆盖。
        int columnGap = 32;
        int width = leftWidth + columnGap + rightWidth;
        int rowStep = font.lineHeight + ROW_GAP;
        int height = Math.max(split, rows.size() - split) * rowStep + ROW_GAP * 2;
        float scale = Math.min(1.0F, Math.min(
                Math.max(1, graphics.guiWidth() - 2 * MARGIN - 1) / (float) Math.max(1, width),
                Math.max(1, graphics.guiHeight() - 2 * MARGIN - 60) / (float) Math.max(1, height)));
        // 默认布局横向铺开：左栏靠左、右栏靠右；仍保留整组的垂直拖动位置。
        int drawWidth = Math.max(Mth.ceil(width * scale), graphics.guiWidth() - 2 * MARGIN - 1);
        float rightEdge = drawWidth / scale;
        int drawHeight = Mth.ceil(height * scale);
        int roomX = Math.max(0, graphics.guiWidth() - 2 * MARGIN - drawWidth - 1);
        // 顶部预留两行普通 HUD 的空间，避免与连锁挖掘提示等左上角叠层直接重合。
        int topInset = MARGIN + 24;
        int roomY = Math.max(0, graphics.guiHeight() - topInset - MARGIN - drawHeight);
        int x = MARGIN + Math.round(roomX * (horizontal / (float) Config.FPS_HUD_POSITION_SCALE));
        int y = topInset + Math.round(roomY * (vertical / (float) Config.FPS_HUD_POSITION_SCALE));

        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        for (int index = 0; index < rows.size(); index++) {
            boolean right = index >= split;
            int rowIndex = right ? index - split : index;
            int rowWidth = 0;
            for (Segment segment : rows.get(index)) rowWidth += font.width(segment.text());
            int offset = right ? Math.round(rightEdge) - rowWidth : 0;
            // 两栏分别从最近的屏幕边缘滑动，整栏共用位移，避免不同行长导致参差移动。
            float slide = (1.0F - openness) * ((right ? rightWidth : leftWidth) + (MARGIN + 2) / scale);
            graphics.pose().pushPose();
            graphics.pose().translate(right ? slide : -slide, 0, 0);
            // 标题后增加留白；右栏每行按文字实际宽度右对齐，沿用 F3 的阅读方向。
            int rowY = rowIndex * rowStep + (rowIndex == 0 ? 0 : ROW_GAP * 2);
            for (Segment segment : rows.get(index)) {
                graphics.drawString(font, segment.text(), offset, rowY, segment.color(), shadow);
                offset += font.width(segment.text());
            }
            graphics.pose().popPose();
        }
        graphics.pose().popPose();
        return new Bounds(x, y, drawWidth, drawHeight, roomX, roomY);
    }

    private static List<List<Segment>> buildRows(Minecraft minecraft) {
        List<List<Segment>> rows = new ArrayList<>();
        rows.add(List.of(new Segment(label("exploration"), 0xFF80CBC4)));
        if (minecraft.player != null && minecraft.level != null && !minecraft.player.isReducedDebugInfo()) {
            var player = minecraft.player;
            var level = minecraft.level;
            BlockPos pos = player.blockPosition();
            rows.add(row("coordinates", String.format(Locale.ROOT, "%.1f / %.1f / %.1f", player.getX(), player.getY(), player.getZ())));
            rows.add(row("block", pos.getX() + " / " + pos.getY() + " / " + pos.getZ()));
            var direction = player.getDirection();
            rows.add(row("facing", Component.translatable("endbound_ember.fps_hud.direction." + direction.getName()).getString()));
            String biome = level.getBiome(pos).unwrapKey().map(key -> Component.translatable(
                    "biome." + key.location().getNamespace() + "." + key.location().getPath().replace('/', '.')).getString()).orElse("--");
            rows.add(row("biome", biome));
            rows.add(row("light", Component.translatable("endbound_ember.fps_hud.light_values",
                    level.getBrightness(LightLayer.SKY, pos), level.getBrightness(LightLayer.BLOCK, pos)).getString()));
        } else {
            rows.add(row("world", label(minecraft.player == null ? "no_world" : "restricted")));
        }
        performanceRow = rows.size();
        rows.add(List.of(new Segment(label("performance"), 0xFFFFCC80)));
        List<Segment> fps = new ArrayList<>();
        addMetric(fps, label("fps"), minecraft.getFps(), fpsColor(minecraft.getFps()));
        rows.add(List.copyOf(fps));
        rows.add(row("average", Integer.toString(averageFps)));
        rows.add(row("one_percent_low", sampleCount < 100 ? "--" : Integer.toString(onePercentLowFps)));
        Runtime runtime = Runtime.getRuntime();
        long mib = 1024 * 1024;
        rows.add(row("heap", (runtime.totalMemory() - runtime.freeMemory()) / mib + " / "
                + runtime.maxMemory() / mib + " MiB"));
        rows.add(row("cpu", localizedHardwareName(cpuModel)));
        rows.add(row("cpu_load", cpuLoad < 0 ? "--" : Math.round(cpuLoad * 100.0) + "%"));
        rows.add(row("gpu", localizedHardwareName(gpuModel)));
        // 与 BetterF3 一样读取原版 GPU 帧计时占比，而非驱动提供的整卡负载；不支持计时则显示 --。
        double gpuLoad = minecraft.getGpuUtilization();
        rows.add(row("gpu_load", gpuLoad > 0 ? Math.min(100L, Math.round(gpuLoad)) + "%" : "--"));
        return List.copyOf(rows);
    }

    private static String compactHardwareName(String name) {
        // 只清理描述性冗余，不截断型号：HX、X3D、Ti、SUPER、Laptop 等仍有识别意义。
        return name.replaceAll("(?i)\\((?:R|TM)\\)|[®™]", "")
                .replaceAll("(?i)^\\s*\\d+\\s*x\\s+", "")
                .replaceAll("(?i)\\b\\d+(?:st|nd|rd|th)\\s+Gen(?:eration)?\\s*", "")
                .replaceAll("(?i)\\bCore\\s+(?=i[3579]\\b)", "")
                .replaceAll("(?i)\\bGeForce\\s+", "")
                .replaceAll("(?i)\\s+@\\s*\\d+(?:\\.\\d+)?\\s*[GM]Hz\\b", "")
                .replaceAll("(?i)\\s+\\d+[- ]Core\\s+Processor\\b|\\s+(?:CPU|Processor)\\b", "")
                .replaceAll("(?i)\\s+with\\s+Radeon\\b.*$", "")
                .replaceAll("(?i)/(?:PCIe|SSE2)(?:/.*)?$", "")
                .replaceAll("\\s+", " ").trim();
    }

    private static String localizedHardwareName(String model) {
        if (model == null) return "--";
        // 缓存中保留英文厂商标识，构建文本时翻译，切换语言无需重新查询硬件。
        for (String vendor : List.of("Intel", "NVIDIA", "AMD", "Apple")) {
            if (model.regionMatches(true, 0, vendor, 0, vendor.length())
                    && (model.length() == vendor.length() || model.charAt(vendor.length()) == ' ')) {
                return Component.translatable("endbound_ember.fps_hud.vendor." + vendor.toLowerCase(Locale.ROOT)).getString()
                        + model.substring(vendor.length());
            }
        }
        return model;
    }

    /** 读数标签跟随游戏语言，避免玩家看不懂缩写。 */
    private static String label(String name) {
        return Component.translatable("endbound_ember.fps_hud." + name).getString() + " ";
    }

    private static void addMetric(List<Segment> segments, String label, int value, int color) {
        addText(segments, label, LABEL_COLOR);
        addText(segments, Integer.toString(value), color);
    }

    private static void addText(List<Segment> segments, String text, int color) {
        segments.add(new Segment(text, color));
    }

    private static int fpsColor(int fps) {
        if (fps <= 0) return FPS_MID_COLOR;
        if (fps < FPS_LOW_THRESHOLD) return FPS_LOW_COLOR;
        if (fps > FPS_HIGH_THRESHOLD) return FPS_HIGH_COLOR;
        return FPS_MID_COLOR;
    }

    private static List<Segment> row(String key, String value) {
        return List.of(new Segment(label(key), LABEL_COLOR), new Segment(value, VALUE_COLOR));
    }

    /** 信息栏里的一段文字及其颜色。 */
    private record Segment(String text, int color) {
    }

    /** 一次绘制的包围盒；roomX/roomY 是可移动的余量，用于拖动时反算归一化坐标。 */
    private record Bounds(int x, int y, int width, int height, int roomX, int roomY) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= this.x && mouseX < this.x + this.width
                    && mouseY >= this.y && mouseY < this.y + this.height;
        }
    }

    /** 拖动读数调整位置，「保存并退出」写入配置，「取消」直接丢弃改动。 */
    public static final class PositionScreen extends Screen {
        private final Screen parent;
        private int horizontal = Config.FPS_HUD_X.get();
        private int vertical = Config.FPS_HUD_Y.get();
        private Bounds bounds;
        private boolean dragging;
        private int dragOffsetX;
        private int dragOffsetY;

        public PositionScreen(Screen parent) {
            super(Component.translatable("endbound_ember.fps_hud.position.title"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            addRenderableWidget(Button.builder(Component.translatable("endbound_ember.fps_hud.position.save"),
                    button -> saveAndClose())
                    .bounds(this.width / 2 - 154, this.height - 28, 150, 20).build());
            addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                    .bounds(this.width / 2 + 4, this.height - 28, 150, 20).build());
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            // 保持世界画面透明清晰，不绘制遮罩，也不调用原版 renderBackground 的模糊效果。
            bounds = drawReadout(graphics, this.minecraft, this.horizontal, this.vertical, true, 1.0F);
            boolean highlighted = this.dragging || bounds.contains(mouseX, mouseY);
            graphics.renderOutline(bounds.x() - 2, bounds.y() - 2, bounds.width() + 4, bounds.height() + 4,
                    highlighted ? 0xFFFFFFFF : 0x80FFFFFF);
            graphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFFFFFFF);
            graphics.drawCenteredString(this.font, Component.translatable("endbound_ember.fps_hud.position.hint"),
                    this.width / 2, 34, 0xFFA0A0A0);
            graphics.drawCenteredString(this.font, "Layout inspired by BetterF3 — TreyRuffy / cominixo (MIT)",
                    this.width / 2, this.height - 54, 0xFFA0A0A0);
            graphics.drawCenteredString(this.font, "https://github.com/TreyRuffy/BetterF3",
                    this.width / 2, this.height - 43, 0xFFA0A0A0);
            // 只绘制按钮等控件，跳过会再次绘制背景的 super.render
            for (Renderable renderable : this.renderables) {
                renderable.render(graphics, mouseX, mouseY, partialTick);
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0 && bounds != null && bounds.contains(mouseX, mouseY)) {
                this.dragging = true;
                this.dragOffsetX = (int) mouseX - bounds.x();
                this.dragOffsetY = (int) mouseY - bounds.y();
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int button) {
            if (button == 0 && this.dragging) {
                this.dragging = false;
                return true;
            }
            return super.mouseReleased(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            if (this.dragging && bounds != null) {
                // 把鼠标位置换算成 0~SCALE 的归一化坐标，窗口大小变化后位置依然合理
                this.horizontal = toNormalized(mouseX - this.dragOffsetX - MARGIN, bounds.roomX());
                this.vertical = toNormalized(mouseY - this.dragOffsetY - MARGIN - 24, bounds.roomY());
                return true;
            }
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void onClose() {
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }

        private void saveAndClose() {
            Config.saveFpsHudPosition(this.horizontal, this.vertical);
            onClose();
        }

        private static int toNormalized(double offset, int room) {
            if (room <= 0) return 0;
            return Mth.clamp(Math.round((float) (offset / room) * Config.FPS_HUD_POSITION_SCALE),
                    0, Config.FPS_HUD_POSITION_SCALE);
        }
    }
}
