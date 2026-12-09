package com.emberstar.endbounember.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.IlluminationSonnetRules;
import com.emberstar.endbounember.network.IlluminationSonnetPayload.Edit;
import com.emberstar.endbounember.network.IlluminationSonnetPayload.Snapshot;
import com.emberstar.endbounember.network.IlluminationSonnetPayload.Trait;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

public final class IlluminationSonnetScreen extends Screen {
    private static final String KEY = "screen.endbound_ember.illumination_sonnet.";
    private static final ResourceLocation DIRT = ResourceLocation.fromNamespaceAndPath(
            EndboundEmber.MODID, "textures/gui/illumination_sonnet.png");
    private static final int TEXTURE_SIZE = 256;
    private static final int BAR_HEIGHT = HeaderAndFooterLayout.DEFAULT_HEADER_AND_FOOTER_HEIGHT;
    private static final int ROW_HEIGHT = 24;
    private static final int CONTROL_HEIGHT = 20;
    private static final int GAP = 4;
    private static final int BACKGROUND_SHADE = 0xC0000000;
    // 叠在全屏暗层上，列表比页眉和页脚略深，泥土纹理仍然可见。
    private static final int LIST_SHADE = 0x40000000;
    private static final int FOREGROUND = 0xFFFFEAD2;

    private Snapshot state;
    private boolean pending;
    private Integer submittedCap;
    private String capDraft;
    private int sliderCap;
    private SonnetList list;
    private CapSlider capSlider;
    private EditBox capInput;
    private Button apply;
    private Button unlimited;

    private IlluminationSonnetScreen(Snapshot state) {
        super(Component.translatable("item.endbound_ember.illumination_sonnet"));
        this.state = state;
        this.sliderCap = Math.max(0, state.cap());
    }

    public static void accept(Snapshot state) {
        Minecraft minecraft = Minecraft.getInstance();
        if (state.open()) {
            minecraft.setScreen(new IlluminationSonnetScreen(state));
        } else if (minecraft.screen instanceof IlluminationSonnetScreen screen) {
            screen.updateSnapshot(state);
        }
    }

    private void updateSnapshot(Snapshot snapshot) {
        // 只有实际确认了上限的回包清除草稿；词条回包只刷新生效状态。
        if (this.submittedCap != null && this.submittedCap == snapshot.cap()) this.capDraft = null;
        if (this.capDraft == null) this.sliderCap = Math.max(0, snapshot.cap());
        this.state = snapshot;
        this.pending = false;
        this.submittedCap = null;
        if (this.list != null) this.list.refreshSnapshot();
    }

    @Override
    protected void init() {
        double scroll = this.list == null ? 0 : this.list.getScrollAmount();
        this.list = this.addRenderableWidget(new SonnetList());
        this.list.populate();
        this.list.setScrollAmount(scroll);

        int doneWidth = Math.min(200, Math.max(1, this.width - 12));
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                .bounds((this.width - doneWidth) / 2, this.height - (BAR_HEIGHT + CONTROL_HEIGHT) / 2,
                        doneWidth, CONTROL_HEIGHT).build());
    }

    private void addCapControls(SonnetList list) {
        int width = list.getRowWidth();
        this.capSlider = new CapSlider(width);
        this.capInput = new CapEditBox(Math.min(68, width));
        this.capInput.setMaxLength(6);
        this.capInput.setFilter(value -> value.chars().allMatch(c -> c >= '0' && c <= '9'));
        this.capInput.setValue(capText());

        int applyWidth = widthFor(text("apply"), 54);
        int unlimitedWidth = widthFor(text("unlimited"), 62);
        this.apply = Button.builder(text("apply"), button -> {
            int cap = parseCap(this.capInput.getValue());
            if (cap >= 0) submit(Optional.empty(), false, cap);
        }).size(applyWidth, CONTROL_HEIGHT).build();
        this.unlimited = Button.builder(text("unlimited"), button -> submit(Optional.empty(), false, -1))
                .size(unlimitedWidth, CONTROL_HEIGHT).tooltip(Tooltip.create(text("remove_cap"))).build();
        this.capInput.setResponder(value -> {
            // EditBox 的光标移动也会调用 responder；只有内容变化才成为草稿。
            if (this.capDraft == null && value.equals(capText())) return;
            this.capDraft = value;
            int cap = parseCap(value);
            if (cap >= 0 && cap != this.sliderCap) {
                this.sliderCap = cap;
                this.capSlider.syncFromInput();
            }
            refreshCapControls();
        });

        list.addRow(new ControlsRow(this.capSlider));
        if (this.capInput.getWidth() + applyWidth + unlimitedWidth + 2 * GAP <= width) {
            list.addRow(new ControlsRow(this.capInput, this.apply, this.unlimited));
        } else {
            list.addRow(new ControlsRow(this.capInput));
            if (applyWidth + unlimitedWidth + GAP <= width) {
                list.addRow(new ControlsRow(this.apply, this.unlimited));
            } else {
                this.apply.setWidth(Math.min(width, applyWidth));
                this.unlimited.setWidth(Math.min(width, unlimitedWidth));
                list.addRow(new ControlsRow(this.apply));
                list.addRow(new ControlsRow(this.unlimited));
            }
        }
        refreshCapControls();
    }

    private int widthFor(Component label, int minimum) {
        return Math.max(minimum, this.font.width(label) + 12);
    }

    private String capText() {
        return this.capDraft != null ? this.capDraft : this.state.cap() < 0 ? "" : Integer.toString(this.state.cap());
    }

    private void refreshCapControls() {
        if (this.capInput == null) return;
        this.capSlider.active = !this.pending;
        this.capInput.active = !this.pending;
        this.apply.active = !this.pending && parseCap(this.capInput.getValue()) >= 0;
        this.unlimited.active = !this.pending && this.state.cap() != -1;
    }

    private void submit(Optional<ResourceLocation> trait, boolean suppress, int cap) {
        if (this.pending || !this.state.available() || !this.state.holding() || !this.state.editable()) return;
        this.pending = true;
        this.submittedCap = trait.isEmpty() ? cap : null;
        refreshCapControls();
        this.list.refreshTraitButtons();
        PacketDistributor.sendToServer(new Edit(this.state.revision(), trait, suppress, cap));
    }

    private static int parseCap(String value) {
        try {
            int cap = Integer.parseInt(value);
            return cap >= 0 && cap <= IlluminationSonnetRules.MAX_CAP ? cap : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    // 半条滑道留给 0–100，接下来四分之一给 100–1000，余下用于高值。
    private static double sliderPosition(int cap) {
        if (cap <= 100) return 0.5 * cap / 100;
        if (cap <= 1_000) return 0.5 + 0.25 * (cap - 100) / 900;
        return 0.75 + 0.25 * (cap - 1_000) / (IlluminationSonnetRules.MAX_CAP - 1_000);
    }

    private static int sliderValue(double position) {
        if (position <= 0.5) return (int) Math.round(position * 200);
        if (position <= 0.75) return 100 + (int) Math.round((position - 0.5) * 3_600);
        return 1_000 + (int) Math.round((position - 0.75) * 4 * (IlluminationSonnetRules.MAX_CAP - 1_000));
    }

    private final class CapSlider extends AbstractSliderButton {
        private CapSlider(int width) {
            super(0, 0, width, CONTROL_HEIGHT, Component.empty(), sliderPosition(sliderCap));
            this.setTooltip(Tooltip.create(text("cap_slider_hint")));
            updateMessage();
        }

        private void syncFromInput() {
            this.value = sliderPosition(sliderCap);
            updateMessage();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (!super.mouseClicked(mouseX, mouseY, button)) return false;
            // 未设上限时滑块从 0 起步；即使点在原位，也应填入 0。
            if (parseCap(capInput.getValue()) != sliderCap) applyValue();
            return true;
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            return this.active && super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }

        @Override
        protected void updateMessage() {
            this.setMessage(text("cap_slider", sliderCap));
        }

        @Override
        protected void applyValue() {
            // 先更新数字，避免 EditBox 的回调把正在拖动的滑块重新定位。
            sliderCap = sliderValue(this.value);
            capInput.setValue(Integer.toString(sliderCap));
        }
    }

    private final class CapEditBox extends EditBox {
        private CapEditBox(int width) {
            super(font, 0, 0, width, CONTROL_HEIGHT, text("set_cap"));
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
            // 1.21.1 的 EditBox 只处理点击定位；六位数字可在输入框内直接扩展选区。
            if (!this.active) return;
            int offset = Math.max(0, Mth.floor(mouseX) - this.getX() - 4);
            this.setCursorPosition(font.plainSubstrByWidth(this.getValue(), offset).length());
        }
    }

    private final class SonnetList extends ContainerObjectSelectionList<Row> {
        private final int rowWidth;
        private final List<TraitRow> traitRows = new ArrayList<>();
        private boolean available;
        private boolean holding;
        private boolean editable;

        private SonnetList() {
            super(IlluminationSonnetScreen.this.minecraft, IlluminationSonnetScreen.this.width,
                    Math.max(1, IlluminationSonnetScreen.this.height - 2 * BAR_HEIGHT), BAR_HEIGHT, ROW_HEIGHT);
            // 给原版滚动条及其两侧留出空间。
            this.rowWidth = Math.max(2, Math.min(310, this.getWidth() - 36) & ~1);
        }

        @Override
        public int getRowWidth() {
            return this.rowWidth;
        }

        @Override
        public int getRowLeft() {
            // 原版绘制起点比行命中区晚 2 px；对齐最右侧按钮的完整点击范围。
            return super.getRowLeft() - 2;
        }

        private void addRow(Row row) {
            this.addEntry(row);
        }

        private void populate() {
            double scroll = this.getScrollAmount();
            this.mouseReleased(0, 0, 0);
            if (this.getFocused() != null) this.getFocused().setFocused(null);
            this.setFocused(null);
            this.clearEntries();
            this.traitRows.clear();
            capSlider = null;
            capInput = null;
            apply = null;
            unlimited = null;
            this.available = state.available();
            this.holding = state.holding();
            this.editable = state.editable();
            if (!this.available || !this.holding) {
                addNotice(text(this.holding ? "unavailable" : "not_holding"));
            } else {
                this.addRow(new LabelRow(() -> text("cap", state.cap() < 0 ? text("unlimited") : state.cap())));
                if (this.editable) addCapControls(this);
                for (Trait trait : state.traits()) {
                    TraitRow row = new TraitRow(trait, this.rowWidth);
                    this.traitRows.add(row);
                    this.addRow(row);
                }
                if (this.traitRows.isEmpty()) addNotice(text("no_traits"));
            }
            this.setScrollAmount(scroll);
        }

        private void addNotice(Component notice) {
            for (var line : font.split(notice, this.rowWidth)) {
                this.addRow(new Row() {
                    @Override
                    void draw(GuiGraphics graphics, int left, int top, int width, boolean hovered) {
                        graphics.drawCenteredString(font, line, left + width / 2, top + 6, FOREGROUND);
                    }
                });
            }
        }

        private void refreshSnapshot() {
            if (this.available != state.available() || this.holding != state.holding()
                    || this.editable != state.editable() || this.traitRows.size() != state.traits().size()) {
                this.populate();
                return;
            }
            for (int i = 0; i < this.traitRows.size(); i++) {
                if (!this.traitRows.get(i).trait.id().equals(state.traits().get(i).id())) {
                    this.populate();
                    return;
                }
            }
            // 普通回包原地更新，不重建控件、滚动列表或输入框选区。
            for (int i = 0; i < this.traitRows.size(); i++) {
                this.traitRows.get(i).refresh(state.traits().get(i));
            }
            if (capInput != null) {
                String value = capText();
                if (!capInput.getValue().equals(value)) capInput.setValue(value);
                if (capDraft == null) capSlider.syncFromInput();
                refreshCapControls();
            }
        }

        private void refreshTraitButtons() {
            this.traitRows.forEach(TraitRow::refreshActive);
        }

        @Override
        protected void renderListBackground(GuiGraphics graphics) {
            graphics.fill(this.getX(), this.getY(), this.getRight(), this.getBottom(), LIST_SHADE);
        }

        @Override
        public void setScrollAmount(double scroll) {
            super.setScrollAmount(scroll);
            // 滚轮之后即使还没渲染下一帧，命中位置也必须与列表一致。
            for (int i = 0; i < this.getItemCount(); i++) {
                this.getEntry(i).position(this.getRowLeft(), this.getRowTop(i), this.rowWidth);
            }
        }

        @Override
        protected void updateScrollingState(double mouseX, double mouseY, int button) {
            boolean canScroll = this.scrollbarVisible() && this.isMouseOver(mouseX, mouseY);
            super.updateScrollingState(mouseX, mouseY, canScroll ? button : -1);
            if (canScroll && button == 0 && mouseX >= this.getScrollbarPosition()
                    && mouseX < this.getScrollbarPosition() + SCROLLBAR_WIDTH) {
                // 滚动条不属于任何行；不要把拖动发给之前获得焦点的滑条/输入框。
                this.setDragging(false);
            }
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int button) {
            if (button != 0) return false;
            boolean handled = this.isDragging() && super.mouseReleased(mouseX, mouseY, button);
            this.setDragging(false);
            super.updateScrollingState(mouseX, mouseY, -1);
            return handled;
        }
    }

    private abstract static class Row extends ContainerObjectSelectionList.Entry<Row> {
        @Override
        public List<? extends AbstractWidget> children() {
            return List.of();
        }

        @Override
        public List<? extends AbstractWidget> narratables() {
            return this.children();
        }

        void position(int left, int top, int width) {}

        void draw(GuiGraphics graphics, int left, int top, int width, boolean hovered) {}

        @Override
        public final void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                int mouseX, int mouseY, boolean hovered, float partialTick) {
            this.draw(graphics, left, top, width, hovered);
            for (AbstractWidget widget : this.children()) widget.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    private final class LabelRow extends Row {
        private final java.util.function.Supplier<Component> label;

        private LabelRow(java.util.function.Supplier<Component> label) {
            this.label = label;
        }

        @Override
        void draw(GuiGraphics graphics, int left, int top, int width, boolean hovered) {
            graphics.drawCenteredString(font, fit(this.label.get().getString(), width), left + width / 2, top + 6, FOREGROUND);
        }
    }

    private static final class ControlsRow extends Row {
        private final List<AbstractWidget> controls;

        private ControlsRow(AbstractWidget... controls) {
            this.controls = List.of(controls);
        }

        @Override
        public List<AbstractWidget> children() {
            return this.controls;
        }

        @Override
        void position(int left, int top, int width) {
            int totalWidth = this.controls.stream().mapToInt(AbstractWidget::getWidth).sum() + (this.controls.size() - 1) * GAP;
            int x = left + (width - totalWidth) / 2;
            for (AbstractWidget widget : this.controls) {
                widget.setPosition(x, top);
                x += widget.getWidth() + GAP;
            }
        }
    }

    private final class TraitRow extends Row {
        private final Button action;
        private final List<Button> controls;
        private Trait trait;
        private String name;
        private String status;
        private Component tooltip;

        private TraitRow(Trait trait, int width) {
            int actionWidth = Math.max(widthFor(text("suppress"), 56), widthFor(text("restore"), 56));
            this.action = Button.builder(Component.empty(), button ->
                    submit(Optional.of(this.trait.id()), !this.trait.suppressed(), state.cap()))
                    .size(Math.min(actionWidth, Math.max(1, width / 2)), CONTROL_HEIGHT).build();
            this.controls = List.of(this.action);
            this.refresh(trait);
        }

        private void refresh(Trait trait) {
            this.trait = trait;
            Component fullName = Component.translatableWithFallback(trait.translationKey(), trait.id().toString());
            String statusKey = trait.suppressed() ? "suppressed" : "normal";
            Component actionLabel = Component.translatableWithFallback(KEY + (trait.suppressed() ? "restore" : "suppress"),
                    trait.suppressed() ? "Restore" : "Suppress");
            this.name = fullName.getString();
            this.status = text(statusKey, Component.empty()).getString().strip();
            this.action.setMessage(actionLabel);
            this.refreshActive();

            String effectKey = KEY + "trait_effect." + trait.id().getNamespace() + "." + trait.id().getPath();
            Component effect = Language.getInstance().has(effectKey)
                    ? Component.translatable(effectKey) : text("trait_generic");
            MutableComponent details = text(statusKey, fullName).append("\n").append(text("trait_action", actionLabel))
                    .append("\n").append(effect);
            if (trait.suppressed()) details.append("\n").append(text("trait_restore_note"));
            this.tooltip = details;
            this.action.setTooltip(Tooltip.create(details));
        }

        private void refreshActive() {
            this.action.active = state.editable() && !pending;
        }

        @Override
        public List<Button> children() {
            return this.controls;
        }

        @Override
        void position(int left, int top, int width) {
            this.action.setPosition(left + width - this.action.getWidth(), top);
        }

        @Override
        void draw(GuiGraphics graphics, int left, int top, int width, boolean hovered) {
            int statusWidth = Math.min(font.width(this.status), width / 3);
            int statusX = this.action.getX() - GAP - statusWidth;
            graphics.drawString(font, fit(this.name, statusX - left - GAP), left, top + 6, FOREGROUND);
            graphics.drawString(font, fit(this.status, statusWidth), statusX, top + 6,
                    this.trait.suppressed() ? 0xFFFFB087 : 0xFFD2D2D2);
            // 悬停范围由原版列表裁剪；不依赖按钮是否可用。
            if (hovered) setTooltipForNextRenderPass(this.tooltip);
        }
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    private String fit(String label, int maxWidth) {
        if (this.font.width(label) <= maxWidth) return label;
        int remaining = maxWidth - this.font.width("…");
        return remaining < 0 ? "" : this.font.plainSubstrByWidth(label, remaining) + "…";
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        for (int y = 0; y < this.height; y += TEXTURE_SIZE) {
            for (int x = 0; x < this.width; x += TEXTURE_SIZE) {
                graphics.blit(DIRT, x, y, 0, 0, Math.min(TEXTURE_SIZE, this.width - x),
                        Math.min(TEXTURE_SIZE, this.height - y), TEXTURE_SIZE, TEXTURE_SIZE);
            }
        }
        graphics.fill(0, 0, this.width, this.height, BACKGROUND_SHADE);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        boolean notice = this.pending || this.state.available() && this.state.holding() && !this.state.editable();
        int maxWidth = this.width - 12;
        graphics.drawCenteredString(this.font, fit(this.title.getString(), maxWidth), this.width / 2,
                notice ? 6 : (BAR_HEIGHT - this.font.lineHeight) / 2, FOREGROUND);
        if (notice) {
            graphics.drawCenteredString(this.font, fit(text(this.pending ? "pending" : "read_only").getString(), maxWidth),
                    this.width / 2, 18, 0xFFD2D2D2);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
