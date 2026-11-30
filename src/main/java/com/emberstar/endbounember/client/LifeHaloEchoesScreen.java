package com.emberstar.endbounember.client;

import java.util.List;

import com.emberstar.endbounember.network.LifeHaloSkillPayload;
import com.emberstar.endbounember.network.LifeHaloStatePayload.EchoEntry;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 生命回响列表：显示最近 100 条，分页和滚动共用同一可见行计算。 */
public final class LifeHaloEchoesScreen extends Screen {
    private static final int ROW_HEIGHT = 28;
    private static final int LIST_TOP = 36;
    private static final int PAGE_SIZE = 8;
    private final List<EchoEntry> echoes;
    private int page;
    private int scroll;
    private Button previous;
    private Button next;

    public LifeHaloEchoesScreen(List<EchoEntry> echoes) {
        super(Component.translatable("endbound_ember.life_halo.echoes.title"));
        this.echoes = echoes.stream().limit(100).toList();
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(100, Math.max(40, (width - 32) / 3));
        int gap = 6;
        int left = (width - buttonWidth * 3 - gap * 2) / 2;
        previous = addRenderableWidget(Button.builder(
                Component.translatable("endbound_ember.life_halo.echoes.previous"), button -> {
                    page = Math.max(0, page - 1);
                    scroll = 0;
                }).bounds(left, height - 26, buttonWidth, 20).build());
        next = addRenderableWidget(Button.builder(
                Component.translatable("endbound_ember.life_halo.echoes.next"), button -> {
                    page = Math.min(pageCount() - 1, page + 1);
                    scroll = 0;
                }).bounds(left + buttonWidth + gap, height - 26, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("endbound_ember.life_halo.echoes.close"),
                button -> onClose()).bounds(left + (buttonWidth + gap) * 2, height - 26, buttonWidth, 20).build());
        updateButtons();
    }

    private int pageCount() {
        return Math.max(1, (echoes.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    private int pageStart() {
        return page * PAGE_SIZE;
    }

    private int pageEnd() {
        return Math.min(echoes.size(), pageStart() + PAGE_SIZE);
    }

    private int listLeft() {
        return Math.max(6, width / 2 - 240);
    }

    private int visibleRows() {
        return Math.min(PAGE_SIZE, Math.max(0, (height - 72 - LIST_TOP) / ROW_HEIGHT));
    }

    private int listBottom() {
        return LIST_TOP + visibleRows() * ROW_HEIGHT;
    }

    private void updateButtons() {
        previous.active = page > 0;
        next.active = page + 1 < pageCount();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, pageEnd() - pageStart() - visibleRows())));
    }

    private String fit(Component component, int maxWidth) {
        String text = component.getString();
        return font.width(text) <= maxWidth ? text
                : font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101714, 0xE00A0F0D);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, fit(title, width - 12), width / 2, 14, 0xFFD9FFE4);
        updateButtons();
        Component hovered = null;
        if (echoes.isEmpty()) {
            int y = LIST_TOP + 12;
            for (var line : font.split(Component.translatable("endbound_ember.life_halo.echoes.empty"),
                    Math.max(1, width - 24))) {
                graphics.drawCenteredString(font, line, width / 2, y, 0xFFB8C2BA);
                y += font.lineHeight + 2;
            }
        } else {
            int left = listLeft();
            int right = width - left;
            int maxWidth = Math.max(1, right - left - 16);
            graphics.fill(left, LIST_TOP, right, listBottom(), 0x66202B24);
            for (int row = 0; row < visibleRows() && scroll + row < pageEnd() - pageStart(); row++) {
                EchoEntry echo = echoes.get(pageStart() + scroll + row);
                int y = LIST_TOP + row * ROW_HEIGHT;
                Component location = Component.translatable("endbound_ember.life_halo.echoes.location",
                        echo.dimension(), echo.x(), echo.y(), echo.z());
                if (mouseX >= left && mouseX < right && mouseY >= y && mouseY < y + ROW_HEIGHT) {
                    graphics.fill(left + 2, y, right - 2, y + ROW_HEIGHT - 1, 0x448CDBA4);
                    hovered = Component.translatable("endbound_ember.life_halo.echoes.entry", echo.name(),
                            echo.dimension(), echo.x(), echo.y(), echo.z());
                }
                graphics.drawString(font, fit(Component.literal(echo.name()), maxWidth), left + 8, y + 3,
                        0xFFFFFFFF, false);
                graphics.drawString(font, fit(location, maxWidth), left + 8, y + 15, 0xFFB8C2BA, false);
            }
        }
        graphics.drawCenteredString(font, fit(Component.translatable("endbound_ember.life_halo.echoes.page",
                page + 1, pageCount()), width - 12), width / 2, height - 57, 0xFFAEBBB2);
        Component hint = Component.translatable("endbound_ember.life_halo.echoes.hint");
        graphics.drawCenteredString(font, fit(hint, width - 12), width / 2, height - 42, 0xFFCAE7C5);
        if (mouseY >= height - 44 && mouseY < height - 30) hovered = hint;
        super.render(graphics, mouseX, mouseY, partialTick);
        if (hovered != null) graphics.renderTooltip(font, font.split(hovered, Math.max(1, width - 24)), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= listLeft() && mouseX < width - listLeft()
                && mouseY >= LIST_TOP && mouseY < listBottom()) {
            int index = pageStart() + scroll + (int) (mouseY - LIST_TOP) / ROW_HEIGHT;
            if (index >= pageStart() && index < pageEnd()) {
                LifeHaloSkillPayload.sendRevival(echoes.get(index).id());
                onClose();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!echoes.isEmpty() && mouseX >= listLeft() && mouseX < width - listLeft()
                && mouseY >= LIST_TOP && mouseY < listBottom()) {
            scroll = Math.max(0, Math.min(scroll - (int) Math.signum(scrollY),
                    Math.max(0, pageEnd() - pageStart() - visibleRows())));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
