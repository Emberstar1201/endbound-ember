package com.emberstar.endbounember.client;

import com.emberstar.endbounember.entity.AnahitaSonnetState;
import com.emberstar.endbounember.network.AnahitaSonnetPayload;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 劝勉·十四行诗：决斗前最多选择 4 行的多选界面。
 * <p>两列各 7 行，悬停显示完整效果，确认后把掩码发回服务端并由圣女开始准备。</p>
 */
public final class AnahitaSonnetScreen extends Screen {
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII",
            "VIII", "IX", "X", "XI", "XII", "XIII", "XIV"};
    private static final int ROWS = 7;
    private static final int ROW_HEIGHT = 22;
    private static final int PANEL_HEIGHT = 250;

    private final int entityId;
    private int mask;
    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private Component notice;

    public AnahitaSonnetScreen(int entityId) {
        super(Component.translatable("screen.endbound_ember.sonnet.title"));
        this.entityId = entityId;
    }

    @Override
    protected void init() {
        this.panelWidth = Math.min(440, this.width - 16);
        this.panelLeft = (this.width - this.panelWidth) / 2;
        this.panelTop = Math.max(10, (this.height - PANEL_HEIGHT) / 2);
        int buttonY = this.panelTop + PANEL_HEIGHT - 26;
        this.addRenderableWidget(Button.builder(Component.translatable("screen.endbound_ember.sonnet.confirm"),
                button -> {
                    PacketDistributor.sendToServer(new AnahitaSonnetPayload.Confirm(this.entityId, this.mask));
                    this.onClose();
                }).bounds(this.width / 2 - 100, buttonY, 96, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("screen.endbound_ember.sonnet.cancel"),
                button -> this.onClose()).bounds(this.width / 2 + 4, buttonY, 96, 20).build());
    }

    private int rowWidth() {
        return (this.panelWidth - 36) / 2;
    }

    private int rowLeft(int index) {
        int column = index / ROWS;
        return this.panelLeft + 12 + column * (rowWidth() + 12);
    }

    private int rowTop(int index) {
        return this.panelTop + 50 + (index % ROWS) * ROW_HEIGHT;
    }

    private int selectedCount() {
        return Integer.bitCount(this.mask);
    }

    private void toggle(int line) {
        int bit = 1 << (line - 1);
        if ((this.mask & bit) != 0) {
            this.mask &= ~bit;
            this.notice = null;
        } else if (selectedCount() >= AnahitaSonnetState.MAX_SELECTED) {
            this.notice = Component.translatable("screen.endbound_ember.sonnet.limit");
        } else {
            this.mask |= bit;
            this.notice = null;
        }
    }

    private String fit(String text, int maxWidth) {
        return this.font.width(text) <= maxWidth ? text
                : this.font.plainSubstrByWidth(text, Math.max(0, maxWidth - this.font.width("…"))) + "…";
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, this.width, this.height, 0xC0101714, 0xE00A0F0D);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        int panelRight = this.panelLeft + this.panelWidth;
        int panelBottom = this.panelTop + PANEL_HEIGHT;
        graphics.fill(this.panelLeft, this.panelTop, panelRight, panelBottom, 0xE016211B);
        graphics.fill(this.panelLeft, this.panelTop, panelRight, this.panelTop + 1, 0xFF8CDBA4);
        graphics.fill(this.panelLeft, panelBottom - 1, panelRight, panelBottom, 0xFF8CDBA4);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.panelTop + 9, 0xFFD9FFE4);
        graphics.drawCenteredString(this.font,
                Component.translatable("screen.endbound_ember.sonnet.hint"), this.width / 2,
                this.panelTop + 24, 0xFFB8C2BA);
        graphics.drawCenteredString(this.font,
                Component.translatable("screen.endbound_ember.sonnet.selected", selectedCount()),
                this.width / 2, this.panelTop + 36, selectedCount() > 0 ? 0xFF8CDBA4 : 0xFFAEBBB2);

        Component hovered = null;
        for (int index = 0; index < AnahitaSonnetState.MAX_LINES; index++) {
            int left = rowLeft(index);
            int top = rowTop(index);
            int right = left + rowWidth();
            boolean selected = (this.mask & (1 << index)) != 0;
            boolean hover = mouseX >= left && mouseX < right && mouseY >= top && mouseY < top + ROW_HEIGHT;
            if (selected) {
                graphics.fill(left, top, right, top + ROW_HEIGHT - 2, 0x448CDBA4);
            } else if (hover) {
                graphics.fill(left, top, right, top + ROW_HEIGHT - 2, 0x33FFFFFF);
            }
            int boxX = left + 6;
            int boxY = top + 6;
            graphics.fill(boxX, boxY, boxX + 10, boxY + 10, 0xFF8CDBA4);
            graphics.fill(boxX + 1, boxY + 1, boxX + 9, boxY + 9, 0xFF16211B);
            if (selected) {
                graphics.fill(boxX + 3, boxY + 3, boxX + 7, boxY + 7, 0xFF8CDBA4);
            }
            String label = ROMAN[index] + "  " + Component.translatable(lineKey(index + 1)).getString();
            graphics.drawString(this.font, fit(label, rowWidth() - 26), left + 20, top + 6,
                    selected ? 0xFFFFFFFF : 0xFFD6E2DA, false);
            if (hover) {
                hovered = Component.translatable(lineKey(index + 1))
                        .append(Component.literal("\n"))
                        .append(Component.translatable(lineKey(index + 1) + ".desc"));
            }
        }

        if (this.notice != null) {
            graphics.drawCenteredString(this.font, this.notice, this.width / 2,
                    this.panelTop + PANEL_HEIGHT - 40, 0xFFFF8A80);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        if (hovered != null) {
            graphics.renderTooltip(this.font, this.font.split(hovered, 180), mouseX, mouseY);
        }
    }

    private static String lineKey(int line) {
        return "sonnet.endbound_ember.line." + line;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int index = 0; index < AnahitaSonnetState.MAX_LINES; index++) {
                int left = rowLeft(index);
                int top = rowTop(index);
                if (mouseX >= left && mouseX < left + rowWidth()
                        && mouseY >= top && mouseY < top + ROW_HEIGHT) {
                    toggle(index + 1);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
