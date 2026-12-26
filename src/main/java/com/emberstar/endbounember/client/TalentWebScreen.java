package com.emberstar.endbounember.client;

import com.emberstar.endbounember.item.TalentWeb;
import com.emberstar.endbounember.network.TalentWebPayload;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class TalentWebScreen extends Screen {
    private static final String TEXT = TalentWebTree.TEXT;
    private static final int NODE_SIZE = 24;
    private static final long DOUBLE_CLICK_MS = 350L;
    private static final int SLOT_W = 64;
    private static final int SLOT_H = 18;

    private final List<NodeButton> nodeButtons = new ArrayList<>();
    private final List<Button> schemeButtons = new ArrayList<>();
    private long unlocked = TalentWeb.CORE_BIT;
    private long[] schemes = new long[TalentWeb.MAX_SCHEMES];
    private int current;
    private int count = 1;
    // 等待服务器同步实际点数，避免显示写死的初始值。
    private int totalPoints;
    private boolean synced;
    private boolean schemePanelOpen;
    private int lastNode = -1;
    private long lastClickTime;
    private double scale = 0.5;
    private int centerX;
    private int centerY;

    TalentWebScreen() {
        super(Component.translatable(TEXT + "title"));
    }

    @Override
    protected void init() {
        nodeButtons.clear();
        schemeButtons.clear();
        lastNode = -1;
        centerX = width / 2;
        centerY = height / 2;
        // 参考图节点半径约 398 像素，按屏幕可用空间等比缩放以完整显示整张天赋网。
        scale = Math.max(0.28, Math.min(1.0,
                Math.min((height - 56) / 800.0, (width - 32) / 800.0)));
        for (TalentWebTree.Node node : TalentWebTree.nodes()) {
            nodeButtons.add(addRenderableWidget(new NodeButton(node)));
        }
        addRenderableWidget(Button.builder(Component.translatable(TEXT + "reset"),
                b -> send(TalentWebPayload.ACTION_RESET, 0))
                .bounds(8, height - 26, 68, 18).build());
        addRenderableWidget(Button.builder(Component.translatable(TEXT + "new_page"), b -> {
            schemePanelOpen = !schemePanelOpen;
            rebuildSchemeButtons();
        }).bounds(80, height - 26, 76, 18).build());
        rebuildSchemeButtons();
    }

    private void send(int action, int value) {
        if (synced) PacketDistributor.sendToServer(new TalentWebPayload.Request(action, value));
    }

    void sync(long unlocked, int current, int count, long[] schemes, int points) {
        this.unlocked = unlocked | TalentWeb.CORE_BIT;
        this.current = current;
        this.count = Math.max(1, count);
        this.schemes = schemes.clone();
        this.totalPoints = points;
        this.synced = true;
        for (NodeButton button : nodeButtons) button.updateTooltip();
        rebuildSchemeButtons();
    }

    /** 方案面板：已有方案可点击切回，空槽位显示加号用于新建方案。 */
    private void rebuildSchemeButtons() {
        for (Button button : schemeButtons) removeWidget(button);
        schemeButtons.clear();
        if (!schemePanelOpen) return;
        int top = height - 32 - 5 * (SLOT_H + 2);
        for (int i = 0; i < TalentWeb.MAX_SCHEMES; i++) {
            final int slot = i;
            int column = i / 5;
            int row = i % 5;
            int x = 8 + column * (SLOT_W + 4);
            int y = top + row * (SLOT_H + 2);
            Component label;
            if (i < count) {
                label = Component.translatable(TEXT + (i == current ? "scheme_current" : "scheme"), i + 1);
            } else {
                label = Component.literal("+");
            }
            Button button = Button.builder(label, b -> {
                if (slot < count) send(TalentWebPayload.ACTION_SWITCH, slot);
                else send(TalentWebPayload.ACTION_CREATE, 0);
            }).bounds(x, y, SLOT_W, SLOT_H).build();
            schemeButtons.add(addRenderableWidget(button));
        }
    }

    private boolean isUnlocked(TalentWebTree.Node node) {
        return node.index() == TalentWeb.CORE_NODE || (unlocked & (1L << node.index())) != 0;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
        boolean handled = super.mouseClicked(mouseX, mouseY, mouseButton);
        if (!handled || mouseButton != 0 || !(getFocused() instanceof NodeButton button) || !synced) {
            return handled;
        }
        TalentWebTree.Node node = button.node;
        if (isUnlocked(node) || TalentWeb.remaining(unlocked, totalPoints) < TalentWeb.COST
                || TalentWeb.finalTalentLimitReached(unlocked, node.index())) {
            lastNode = -1;
            return handled;
        }
        long now = Util.getMillis();
        // 只有连续左键点击同一未解锁节点才会发送请求；扣点仍由服务端校验。
        if (lastNode == node.index() && now - lastClickTime <= DOUBLE_CLICK_MS) {
            lastNode = -1;
            send(TalentWebPayload.ACTION_UNLOCK, node.index());
        } else {
            lastNode = node.index();
            lastClickTime = now;
        }
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 1.21.1 的模糊作用于已绘制的画面，必须在文字、连线和按钮之前执行。
        renderBlurredBackground(partialTick);
        graphics.fill(0, 0, width, height, 0x40000000);
        drawLinks(graphics);
        // 标题移动到右上角，避免遮挡最上方的节点。
        graphics.drawString(font, title, width - font.width(title) - 8, 8, 0xFFF3E9FF);
        Component points = synced
                ? Component.translatable(TEXT + "points", TalentWeb.remaining(unlocked, totalPoints))
                : Component.translatable(TEXT + "loading");
        graphics.drawString(font, points, width - font.width(points) - 8, height - font.lineHeight - 8, 0xFFFFFFFF);
        if (synced) {
            Component scheme = Component.translatable(TEXT + "scheme_label", current + 1, count);
            graphics.drawString(font, scheme, 8, schemePanelOpen ? height - 146 : height - 40, 0xFFD9CFF0);
        }
    }

    private void drawLinks(GuiGraphics graphics) {
        for (int[] edge : TalentWebTree.edges()) {
            TalentWebTree.Node a = TalentWebTree.node(edge[0]);
            TalentWebTree.Node b = TalentWebTree.node(edge[1]);
            int x1 = nodeX(a), y1 = nodeY(a), x2 = nodeX(b), y2 = nodeY(b);
            float dx = x2 - x1, dy = y2 - y1;
            float length = (float) Math.sqrt(dx * dx + dy * dy);
            if (length < 1.0F) continue;
            // 旋转坐标后填充 1 像素高矩形，得到任意方向的白色细线。
            graphics.pose().pushPose();
            graphics.pose().translate((x1 + x2) / 2.0F, (y1 + y2) / 2.0F, 0.0F);
            graphics.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
            graphics.fill((int) (-length / 2.0F), 0, (int) (length / 2.0F), 1, 0xFFFFFFFF);
            graphics.pose().popPose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int nodeX(TalentWebTree.Node node) {
        return centerX + (int) Math.round(node.x() * scale);
    }

    private int nodeY(TalentWebTree.Node node) {
        return centerY + (int) Math.round(node.y() * scale);
    }

    private final class NodeButton extends Button {
        private final TalentWebTree.Node node;

        private NodeButton(TalentWebTree.Node node) {
            super(nodeX(node) - NODE_SIZE / 2, nodeY(node) - NODE_SIZE / 2, NODE_SIZE, NODE_SIZE,
                    node.title(), button -> {}, DEFAULT_NARRATION);
            this.node = node;
            updateTooltip();
        }

        private void updateTooltip() {
            Component status;
            if (isUnlocked(node)) {
                status = Component.translatable(TEXT + "unlocked");
            } else if (!synced) {
                status = Component.translatable(TEXT + "loading");
            } else if (TalentWeb.finalTalentLimitReached(unlocked, node.index())) {
                status = Component.translatable(TEXT + "final_limit", TalentWeb.MAX_FINAL_TALENTS);
            } else {
                status = Component.translatable(TEXT + (TalentWeb.remaining(unlocked, totalPoints) >= TalentWeb.COST
                        ? "double_click" : "not_enough_points"), TalentWeb.COST);
            }
            setTooltip(Tooltip.create(node.title().copy().append("\n")
                    .append(node.description())
                    .append("\n").append(status)));
        }

        @Override
        public void renderString(GuiGraphics graphics, Font font, int color) {
            int x = getX() + (NODE_SIZE - 16) / 2;
            int y = getY() + (NODE_SIZE - 16) / 2;
            if (node.effect() != null) {
                graphics.blit(x, y, 0, 16, 16, minecraft.getMobEffectTextures().get(node.effect()));
            } else if (!node.icon().isEmpty()) {
                graphics.renderItem(node.icon(), x, y);
            }
            if (!isUnlocked(node)) {
                // 遮罩放在图标之上，锁定时也能悬停查看效果。
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 250);
                graphics.fill(getX(), getY(), getX() + NODE_SIZE, getY() + NODE_SIZE, 0x80000000);
                graphics.pose().popPose();
            }
        }
    }
}
