package com.emberstar.endbounember.client;

import com.emberstar.endbounember.network.SorceressDialoguePayload;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** 星尘魔女对话界面：下方居中对话框，左键点击推进；选项浮于右侧。 */
public final class SorceressDialogueScreen extends Screen {
    private static final String KEY = "screen.endbound_ember.sorceress.";
    private static final int TEXT_LINE_HEIGHT = 12;
    private static final int OPTION_LINE_HEIGHT = 11;
    private static final int OPTION_GAP = 4;
    private static final int PANEL_MAX_WIDTH = 580;
    private static final int OPTION_MAX_WIDTH = 300;
    private static final int BOX_PADDING_X = 14;
    private static final int BOX_PADDING_TOP = 12;
    private static final int BOX_PADDING_BOTTOM = 22;
    private static final int COLOR_PANEL_SHADOW = 0x66000000;
    private static final int COLOR_PANEL = 0xD0131024;
    private static final int COLOR_BORDER = 0xB08E7CE0;
    private static final int COLOR_ACCENT = 0xFFE8C87A;
    private static final int COLOR_TEXT = 0xFFEDE7FF;
    private static final int COLOR_HINT = 0xFF9E95CC;
    private static final int COLOR_OPTION = 0xB8181430;
    private static final int COLOR_OPTION_HOVER = 0xE8322A5C;
    private static final int COLOR_OPTION_PENDING = 0x70181430;
    private static final int COLOR_OPTION_BORDER = 0xC07A6BC8;
    private static final int COLOR_OPTION_BORDER_HOVER = 0xFFFFE0A0;
    private static final int COLOR_OPTION_TEXT = 0xFFE8E2FF;
    private static final int COLOR_OPTION_TEXT_HOVER = 0xFFFFF6D4;
    private static final int COLOR_OPTION_TEXT_PENDING = 0xFF8E88A8;
    private static final int COLOR_NOTICE_BG = 0xE0221230;
    private static final int COLOR_NOTICE_BORDER = 0xFFC98A8A;
    private static final int COLOR_NOTICE_TEXT = 0xFFFFC7C0;

    private final SorceressDialoguePayload.State state;
    private int lineIndex;
    private boolean actionPending;
    private Component notice;

    public SorceressDialogueScreen(SorceressDialoguePayload.State state) {
        super(Component.empty());
        this.state = state;
    }

    /** 失效提示只对当前这次会话令牌生效。 */
    public boolean accepts(String token) {
        return this.state.token().equals(token);
    }

    /** 选项失效时就地提示并恢复可点击。 */
    public void showNotice(Component message) {
        this.notice = message;
        this.actionPending = false;
    }

    private Component currentLine() {
        if (this.state.lines().isEmpty()) return Component.empty();
        return this.state.lines().get(Math.min(this.lineIndex, this.state.lines().size() - 1));
    }

    private boolean onLastLine() {
        return this.lineIndex >= this.state.lines().size() - 1;
    }

    private boolean choicesVisible() {
        return onLastLine() && !this.state.options().isEmpty();
    }

    private String hintKey() {
        if (this.actionPending) return "pending";
        if (choicesVisible()) return "choose";
        if (onLastLine()) return "finish";
        return "continue";
    }

    /** 每次渲染与点击都按当前窗口尺寸重算布局，窗口缩放后无需重建界面。 */
    private Layout layout() {
        int boxWidth = Math.min(PANEL_MAX_WIDTH, Math.max(120, this.width - 48));
        boxWidth = Math.min(boxWidth, Math.max(40, this.width - 8));
        int boxLeft = (this.width - boxWidth) / 2;
        List<FormattedCharSequence> text = this.font.split(currentLine(),
                Math.max(20, boxWidth - BOX_PADDING_X * 2));
        int boxHeight = BOX_PADDING_TOP + Math.max(1, text.size()) * TEXT_LINE_HEIGHT + BOX_PADDING_BOTTOM;
        int boxBottom = Math.min(this.height - 10, Math.round(this.height * 0.82F));
        int boxTop = Math.max(8, boxBottom - boxHeight);
        boxBottom = boxTop + boxHeight;
        int boxRight = boxLeft + boxWidth;

        List<Choice> choices = List.of();
        if (choicesVisible()) {
            int optionWidth = Math.min(OPTION_MAX_WIDTH, Math.max(140, this.width / 2 - 24));
            optionWidth = Math.min(optionWidth, Math.max(80, this.width - 32));
            int margin = Math.max(16, this.width / 24);
            int optionRight = this.width - margin;
            int optionLeft = optionRight - optionWidth;
            List<List<FormattedCharSequence>> wrapped = new ArrayList<>();
            int totalHeight = 0;
            for (var option : this.state.options()) {
                List<FormattedCharSequence> lines = this.font.split(option.label(),
                        Math.max(20, optionWidth - 16));
                wrapped.add(lines);
                totalHeight += Math.max(1, lines.size()) * OPTION_LINE_HEIGHT + 10;
            }
            totalHeight += OPTION_GAP * Math.max(0, wrapped.size() - 1);
            int top = Math.max(8, (this.height - totalHeight) / 2);
            if (top + totalHeight > boxTop - 8) top = Math.max(8, boxTop - 8 - totalHeight);
            List<Choice> built = new ArrayList<>();
            for (int i = 0; i < wrapped.size(); i++) {
                List<FormattedCharSequence> lines = wrapped.get(i);
                int height = Math.max(1, lines.size()) * OPTION_LINE_HEIGHT + 10;
                built.add(new Choice(this.state.options().get(i), lines, optionLeft, top, optionRight, top + height));
                top += height + OPTION_GAP;
            }
            choices = built;
        }
        return new Layout(boxLeft, boxTop, boxRight, boxBottom, text, choices);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 保持透明背景，直接显示游戏画面。
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        Layout layout = layout();

        graphics.fill(layout.boxLeft() - 3, layout.boxTop() - 3,
                layout.boxRight() + 3, layout.boxBottom() + 3, COLOR_PANEL_SHADOW);
        graphics.fill(layout.boxLeft(), layout.boxTop(), layout.boxRight(), layout.boxBottom(), COLOR_PANEL);
        graphics.fill(layout.boxLeft(), layout.boxTop(), layout.boxRight(), layout.boxTop() + 1, COLOR_ACCENT);
        graphics.fill(layout.boxLeft(), layout.boxBottom() - 1, layout.boxRight(), layout.boxBottom(), COLOR_BORDER);
        graphics.fill(layout.boxLeft(), layout.boxTop(), layout.boxLeft() + 1, layout.boxBottom(), COLOR_BORDER);
        graphics.fill(layout.boxRight() - 1, layout.boxTop(), layout.boxRight(), layout.boxBottom(), COLOR_BORDER);

        int textY = layout.boxTop() + BOX_PADDING_TOP;
        for (FormattedCharSequence line : layout.text()) {
            graphics.drawString(this.font, line, layout.boxLeft() + BOX_PADDING_X, textY, COLOR_TEXT, false);
            textY += TEXT_LINE_HEIGHT;
        }

        String hint = Component.translatable(KEY + hintKey()).getString();
        graphics.drawString(this.font, hint, layout.boxRight() - BOX_PADDING_X - this.font.width(hint),
                layout.boxBottom() - 16, COLOR_HINT, false);

        for (Choice choice : layout.choices()) {
            boolean hover = !this.actionPending && choice.contains(mouseX, mouseY);
            int background = this.actionPending ? COLOR_OPTION_PENDING
                    : hover ? COLOR_OPTION_HOVER : COLOR_OPTION;
            int border = this.actionPending ? COLOR_OPTION_BORDER
                    : hover ? COLOR_OPTION_BORDER_HOVER : COLOR_OPTION_BORDER;
            graphics.fill(choice.left(), choice.top(), choice.right(), choice.bottom(), background);
            graphics.fill(choice.left(), choice.top(), choice.right(), choice.top() + 1, border);
            graphics.fill(choice.left(), choice.bottom() - 1, choice.right(), choice.bottom(), border);
            graphics.fill(choice.left(), choice.top(), choice.left() + 1, choice.bottom(), border);
            graphics.fill(choice.right() - 1, choice.top(), choice.right(), choice.bottom(), border);
            graphics.fill(choice.left() + 2, choice.top() + 2, choice.left() + 4, choice.bottom() - 2, border);
            int color = this.actionPending ? COLOR_OPTION_TEXT_PENDING
                    : hover ? COLOR_OPTION_TEXT_HOVER : COLOR_OPTION_TEXT;
            int y = choice.top() + 5;
            for (FormattedCharSequence line : choice.lines()) {
                graphics.drawString(this.font, line, choice.left() + 10, y, color, false);
                y += OPTION_LINE_HEIGHT;
            }
        }

        if (this.notice != null) drawNotice(graphics);
    }

    private void drawNotice(GuiGraphics graphics) {
        List<FormattedCharSequence> lines = this.font.split(this.notice,
                Math.max(80, Math.min(360, this.width - 64)));
        int maxWidth = 0;
        for (FormattedCharSequence line : lines) maxWidth = Math.max(maxWidth, this.font.width(line));
        int left = (this.width - maxWidth) / 2 - 10;
        int right = (this.width + maxWidth) / 2 + 10;
        int top = 12;
        int bottom = top + Math.max(1, lines.size()) * 11 + 10;
        graphics.fill(left, top, right, bottom, COLOR_NOTICE_BG);
        graphics.fill(left, top, right, top + 1, COLOR_NOTICE_BORDER);
        graphics.fill(left, bottom - 1, right, bottom, COLOR_NOTICE_BORDER);
        int y = top + 6;
        for (FormattedCharSequence line : lines) {
            graphics.drawString(this.font, line, (this.width - this.font.width(line)) / 2, y, COLOR_NOTICE_TEXT, false);
            y += 11;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        Layout layout = layout();
        if (choicesVisible()) {
            if (this.actionPending) return true;
            for (Choice choice : layout.choices()) {
                if (choice.contains(mouseX, mouseY)) {
                    this.actionPending = true;
                    this.notice = null;
                    PacketDistributor.sendToServer(new SorceressDialoguePayload.Action(
                            this.state.token(), this.state.question(), choice.option().action()));
                    return true;
                }
            }
            return true;
        }
        if (!onLastLine()) {
            this.lineIndex++;
            this.notice = null;
            return true;
        }
        onClose();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record Choice(SorceressDialoguePayload.Option option, List<FormattedCharSequence> lines,
                          int left, int top, int right, int bottom) {
        boolean contains(double x, double y) {
            return x >= this.left && x < this.right && y >= this.top && y < this.bottom;
        }
    }

    private record Layout(int boxLeft, int boxTop, int boxRight, int boxBottom,
                          List<FormattedCharSequence> text, List<Choice> choices) {}
}
