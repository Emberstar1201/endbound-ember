package com.emberstar.endbounember.client;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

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

    private static final int LABEL_COLOR = 0xFF9AA0A6;
    private static final int VALUE_COLOR = 0xFFF2F2F2;
    private static final int SEPARATOR_COLOR = 0xFF555555;

    /** 帧率低于该值显示红色。 */
    private static final int FPS_LOW_THRESHOLD = 30;
    /** 帧率高于该值显示绿色，中间为白色。 */
    private static final int FPS_HIGH_THRESHOLD = 60;
    private static final int FPS_LOW_COLOR = 0xFFFF5555;
    private static final int FPS_MID_COLOR = 0xFFFFFFFF;
    private static final int FPS_HIGH_COLOR = 0xFF55FF55;

    private static final Segment SEPARATOR = new Segment(" | ", SEPARATOR_COLOR);

    // ===== 帧率采样 =====

    /** 采样窗口约 10 秒（每个客户端 tick 采一次，20 tick/秒）。 */
    private static final int SAMPLE_WINDOW = 200;
    private static final int[] SAMPLES = new int[SAMPLE_WINDOW];
    private static final int[] SORT_SCRATCH = new int[SAMPLE_WINDOW];
    private static int sampleCursor;
    private static int sampleCount;

    private static int maxFps;
    private static int onePercentLowFps;
    private static float avgFps;

    // ===== 系统信息（由后台线程刷新，渲染线程只读） =====

    private static final ScheduledExecutorService SYSTEM_SAMPLER = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "endbound-ember-system-monitor");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private static volatile String cpuText = "--";
    private static volatile String gpuText = "--";
    private static volatile String memoryText = "--";
    /** 信息栏当前是否可见；后台线程据此决定要不要做开销较大的查询。 */
    private static volatile boolean samplingActive;
    private static boolean samplerStarted;

    private static final com.sun.management.OperatingSystemMXBean SYSTEM_BEAN = resolveSystemBean();

    private FPSHud() {
    }

    private static boolean visible;

    public static void toggleVisibility() {
        visible = !visible;
    }

    public static void resetVisibility() {
        visible = false;
    }

    private static boolean isVisible(Minecraft minecraft) {
        return visible && minecraft.player != null && Config.FPS_HUD_ENABLED.get()
                && !minecraft.options.hideGui && !minecraft.getDebugOverlay().showDebugScreen();
    }

    // ==================== 采样 ====================

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) recordSample(minecraft.getFps());

        if (!Config.FPS_HUD_ENABLED.get()) resetVisibility();
        boolean active = minecraft.screen instanceof PositionScreen || isVisible(minecraft);
        samplingActive = active;
        if (active) startSampler();
    }

    private static void recordSample(int fps) {
        // 启动、切换世界时可能出现 0 或负数，直接丢弃
        if (fps <= 0) return;
        SAMPLES[sampleCursor] = fps;
        sampleCursor = (sampleCursor + 1) % SAMPLE_WINDOW;
        if (sampleCount < SAMPLE_WINDOW) {
            sampleCount++;
        }
        recomputeStats();
    }

    /** 每一 tick 重算一次统计量（约 20 次/秒），避免随帧率放大开销。 */
    private static void recomputeStats() {
        if (sampleCount == 0) {
            maxFps = 0;
            onePercentLowFps = 0;
            avgFps = 0.0F;
            return;
        }

        System.arraycopy(SAMPLES, 0, SORT_SCRATCH, 0, sampleCount);
        Arrays.sort(SORT_SCRATCH, 0, sampleCount);

        long sum = 0L;
        for (int index = 0; index < sampleCount; index++) {
            sum += SORT_SCRATCH[index];
        }
        maxFps = SORT_SCRATCH[sampleCount - 1];
        avgFps = (float) sum / sampleCount;

        // 1% 最低帧：取窗口内最慢的 1% 样本求平均，比单点最小值更能反映卡顿
        int lowCount = Math.max(1, Math.round(sampleCount * 0.01F));
        long lowSum = 0L;
        for (int index = 0; index < lowCount; index++) {
            lowSum += SORT_SCRATCH[index];
        }
        onePercentLowFps = Math.round((float) lowSum / lowCount);
    }

    // ==================== 渲染 ====================

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isVisible(minecraft) || minecraft.screen instanceof PositionScreen) return;
        GuiGraphics graphics = event.getGuiGraphics();
        drawReadout(graphics, minecraft, Config.FPS_HUD_X.get(), Config.FPS_HUD_Y.get(), false);
    }

    private static Bounds drawReadout(GuiGraphics graphics, Minecraft minecraft, int horizontal, int vertical,
            boolean shadow) {
        Font font = minecraft.font;
        List<List<Segment>> rows = buildRows(minecraft);
        int width = 0;
        for (List<Segment> row : rows) {
            int rowWidth = 0;
            for (Segment segment : row) rowWidth += font.width(segment.text());
            width = Math.max(width, rowWidth);
        }
        int rowStep = font.lineHeight + ROW_GAP;
        int height = rows.size() * rowStep - ROW_GAP;
        float scale = Math.min(1.0F, Math.max(1, graphics.guiWidth() - 2 * MARGIN - 1) / (float) width);
        int drawWidth = Mth.ceil(width * scale);
        int drawHeight = Mth.ceil(height * scale);
        int roomX = Math.max(0, graphics.guiWidth() - 2 * MARGIN - drawWidth - 1);
        int roomY = Math.max(0, graphics.guiHeight() - 2 * MARGIN - drawHeight);
        int x = MARGIN + Math.round(roomX * (horizontal / (float) Config.FPS_HUD_POSITION_SCALE));
        int y = MARGIN + Math.round(roomY * (vertical / (float) Config.FPS_HUD_POSITION_SCALE));

        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        for (int index = 0; index < rows.size(); index++) {
            int offset = 0;
            for (Segment segment : rows.get(index)) {
                graphics.drawString(font, segment.text(), offset, index * rowStep, segment.color(), shadow);
                offset += font.width(segment.text());
            }
        }
        graphics.pose().popPose();
        return new Bounds(x, y, drawWidth, drawHeight, roomX, roomY);
    }

    private static List<List<Segment>> buildRows(Minecraft minecraft) {
        List<Segment> segments = new ArrayList<>(11);

        int currentFps = minecraft.getFps();
        addMetric(segments, label("fps"), currentFps, fpsColor(currentFps));
        segments.add(SEPARATOR);
        addMetric(segments, label("one_percent_low"), onePercentLowFps, fpsColor(onePercentLowFps));
        segments.add(SEPARATOR);
        addMetric(segments, label("average"), Math.round(avgFps), fpsColor(Math.round(avgFps)));
        segments.add(SEPARATOR);
        addMetric(segments, label("maximum"), maxFps, fpsColor(maxFps));
        List<Segment> fps = segments;

        segments = new ArrayList<>(8);
        addText(segments, label("cpu"), LABEL_COLOR);
        addText(segments, cpuText, VALUE_COLOR);
        segments.add(SEPARATOR);
        addText(segments, label("gpu"), LABEL_COLOR);
        addText(segments, gpuText, VALUE_COLOR);
        segments.add(SEPARATOR);
        addText(segments, label("memory"), LABEL_COLOR);
        addText(segments, memoryText, VALUE_COLOR);

        return List.of(segments, fps);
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

    // ==================== 系统信息采样 ====================

    private static void startSampler() {
        if (samplerStarted) return;
        samplerStarted = true;
        SYSTEM_SAMPLER.scheduleWithFixedDelay(FPSHud::sampleSystem, 0L, 1000L, TimeUnit.MILLISECONDS);
    }

    /** 在后台线程执行：每秒刷新一次 CPU / 内存 / GPU，渲染线程只读结果。 */
    private static void sampleSystem() {
        if (!samplingActive) {
            cpuText = "--";
            gpuText = "--";
            memoryText = "--";
            return;
        }
        cpuText = readCpuPercent();
        memoryText = readMemoryPercent();
        gpuText = readGpuPercent();
    }

    private static com.sun.management.OperatingSystemMXBean resolveSystemBean() {
        try {
            java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean sunBean) {
                return sunBean;
            }
        } catch (Throwable ignored) {
            // 精简版 JRE 或安全策略可能屏蔽该扩展
        }
        return null;
    }

    private static String readCpuPercent() {
        if (SYSTEM_BEAN == null) return "--";
        try {
            // getCpuLoad() 是整个系统的负载（0~1），负数或 NaN 表示当前平台不可用
            double load = SYSTEM_BEAN.getCpuLoad();
            if (load < 0.0D || Double.isNaN(load)) return "--";
            return String.format(Locale.ROOT, "%.0f%%", load * 100.0D);
        } catch (Throwable t) {
            return "--";
        }
    }

    private static String readMemoryPercent() {
        if (SYSTEM_BEAN == null) return "--";
        try {
            long total = SYSTEM_BEAN.getTotalMemorySize();
            long free = SYSTEM_BEAN.getFreeMemorySize();
            if (total <= 0L) return "--";
            return String.format(Locale.ROOT, "%.0f%%", 100.0D * (total - free) / total);
        } catch (Throwable t) {
            return "--";
        }
    }

    /** nvidia-smi 连续失败达到该次数后不再尝试，避免每秒拉起一个必然失败的进程。 */
    private static final int GPU_FAILURE_LIMIT = 3;
    private static int gpuFailures;
    private static boolean gpuSupported = true;

    /**
     * GPU 占用率：Java 标准库没有可移植的查询方式，这里只探测 NVIDIA 驱动提供的 nvidia-smi。
     * 其他显卡或未安装驱动的机器显示 "--"。
     */
    private static String readGpuPercent() {
        if (!gpuSupported) return "--";
        try {
            ProcessBuilder builder = new ProcessBuilder("nvidia-smi",
                    "--query-gpu=utilization.gpu",
                    "--format=csv,noheader,nounits");
            builder.redirectErrorStream(true);
            Process process = builder.start();
            try {
                if (!process.waitFor(800L, TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly();
                    return "--";
                }
                if (process.exitValue() != 0) {
                    markGpuFailure();
                    return "--";
                }
                String line;
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream()))) {
                    line = reader.readLine();
                }
                if (line == null || line.isBlank()) return "--";
                // 多卡时只取第一张卡
                String value = line.trim().split(",")[0].trim();
                gpuFailures = 0;
                return String.format(Locale.ROOT, "%.0f%%", Double.parseDouble(value));
            } finally {
                process.destroyForcibly();
            }
        } catch (Throwable t) {
            markGpuFailure();
            return "--";
        }
    }

    private static void markGpuFailure() {
        if (gpuFailures < GPU_FAILURE_LIMIT) {
            gpuFailures++;
        }
        if (gpuFailures >= GPU_FAILURE_LIMIT) {
            gpuSupported = false;
        }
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
            // 不调用原版 renderBackground：它会整屏模糊世界并再盖一层背景纹理，读数会跟着发虚。
            // 这里只铺一层半透明深色，保证读数在明亮地形上也清晰可读。
            graphics.fill(0, 0, this.width, this.height, 0x66000000);
            bounds = drawReadout(graphics, this.minecraft, this.horizontal, this.vertical, true);
            boolean highlighted = this.dragging || bounds.contains(mouseX, mouseY);
            graphics.renderOutline(bounds.x() - 2, bounds.y() - 2, bounds.width() + 4, bounds.height() + 4,
                    highlighted ? 0xFFFFFFFF : 0x80FFFFFF);
            graphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFFFFFFF);
            graphics.drawCenteredString(this.font, Component.translatable("endbound_ember.fps_hud.position.hint"),
                    this.width / 2, 34, 0xFFA0A0A0);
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
                this.vertical = toNormalized(mouseY - this.dragOffsetY - MARGIN, bounds.roomY());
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
