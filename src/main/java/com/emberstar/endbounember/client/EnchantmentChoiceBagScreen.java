package com.emberstar.endbounember.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.emberstar.endbounember.item.EnchantmentChoiceBagItem;
import com.emberstar.endbounember.network.EnchantmentChoiceBagPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.neoforge.network.PacketDistributor;

/** 左侧搜索分页，右侧点选目标槽后从列表选附魔；每槽独立输入等级，允许重复。 */
public final class EnchantmentChoiceBagScreen extends Screen {
    private static final int ROWS = 6;
    private static final String PREFIX = "screen.endbound_ember.enchantment_bag.";
    private final boolean offhand;
    private final List<Holder.Reference<Enchantment>> entries = new ArrayList<>();
    private List<Holder.Reference<Enchantment>> filtered = List.of();
    private final ResourceLocation[] selected = new ResourceLocation[EnchantmentChoiceBagItem.BOOK_COUNT];
    private final String[] levels = {"1", "1", "1", "1"};
    private final Button[] rows = new Button[ROWS];
    private final Button[] slots = new Button[EnchantmentChoiceBagItem.BOOK_COUNT];
    private final EditBox[] levelInputs = new EditBox[EnchantmentChoiceBagItem.BOOK_COUNT];
    private EditBox search;
    private Button previous;
    private Button next;
    private Button confirm;
    private int target;
    private int page;
    private int left;
    private int top;
    private int panelWidth;
    private String query = "";
    private boolean submitted;

    public EnchantmentChoiceBagScreen(boolean offhand) {
        super(Component.translatable(PREFIX + "title"));
        this.offhand = offhand;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(460, width - 12);
        left = (width - panelWidth) / 2;
        top = Math.max(4, (height - 238) / 2);
        int columnWidth = (panelWidth - 30) / 2;
        int right = left + columnWidth + 18;
        entries.clear();
        if (minecraft.level != null) {
            minecraft.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders()
                    .filter(holder -> EnchantmentChoiceBagItem.isAllowed(holder.key().location()))
                    .filter(holder -> EnchantmentChoiceBagItem.maxLevel(holder.key().location(), holder.value()) >= 1)
                    .sorted(Comparator.comparing(holder -> holder.key().location().toString()))
                    .forEach(entries::add);
        }
        search = addRenderableWidget(new EditBox(font, left + 8, top + 34, columnWidth, 20,
                Component.translatable(PREFIX + "search")));
        search.setMaxLength(128);
        search.setHint(Component.translatable(PREFIX + "search"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            page = 0;
            filter();
        });
        for (int i = 0; i < ROWS; i++) {
            final int row = i;
            rows[i] = addRenderableWidget(Button.builder(Component.empty(), button -> choose(row))
                    .bounds(left + 8, top + 60 + i * 22, columnWidth, 20).build());
        }
        previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> {
            page--;
            refresh();
        }).bounds(left + 8, top + 194, 24, 20).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), button -> {
            page++;
            refresh();
        }).bounds(left + columnWidth - 16, top + 194, 24, 20).build());
        for (int i = 0; i < slots.length; i++) {
            final int index = i;
            slots[i] = addRenderableWidget(Button.builder(Component.empty(), button -> {
                target = index;
                refresh();
            }).bounds(right, top + 44 + i * 36, columnWidth - 50, 20).build());
            levelInputs[i] = addRenderableWidget(new EditBox(font, right + columnWidth - 46,
                    top + 44 + i * 36, 46, 20, Component.translatable(PREFIX + "level")));
            levelInputs[i].setMaxLength(3);
            levelInputs[i].setFilter(value -> value.matches("[0-9]*"));
            levelInputs[i].setValue(levels[i]);
            levelInputs[i].setResponder(value -> {
                levels[index] = value;
                updateConfirm();
            });
        }
        confirm = addRenderableWidget(Button.builder(Component.translatable(PREFIX + "confirm"), button -> submit())
                .bounds(right, top + 194, columnWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds(right, top + 216, columnWidth, 20).build());
        filter();
    }

    private void filter() {
        String term = query.toLowerCase(Locale.ROOT).trim();
        filtered = entries.stream().filter(holder -> holder.key().location().toString().contains(term)
                || holder.value().description().getString().toLowerCase(Locale.ROOT).contains(term)).toList();
        refresh();
    }

    private Holder.Reference<Enchantment> find(ResourceLocation id) {
        for (var holder : entries) if (holder.key().location().equals(id)) return holder;
        return null;
    }

    private void choose(int row) {
        int index = page * ROWS + row;
        if (index >= filtered.size()) return;
        var holder = filtered.get(index);
        selected[target] = holder.key().location();
        levels[target] = "1";
        levelInputs[target].setValue("1");
        if (target < selected.length - 1) target++;
        refresh();
    }

    private int pageCount() {
        return Math.max(1, (filtered.size() + ROWS - 1) / ROWS);
    }

    private Component description(Holder.Reference<Enchantment> holder) {
        return holder.value().description().copy().append("\n" + holder.key().location())
                .append("\n").append(Component.translatable(PREFIX + "range",
                        EnchantmentChoiceBagItem.maxLevel(holder.key().location(), holder.value())));
    }

    private void refresh() {
        page = Math.max(0, Math.min(page, pageCount() - 1));
        for (int i = 0; i < ROWS; i++) {
            int index = page * ROWS + i;
            rows[i].visible = index < filtered.size();
            if (!rows[i].visible) continue;
            var holder = filtered.get(index);
            rows[i].setMessage(fit(holder.value().description(), rows[i].getWidth() - 10));
            rows[i].setTooltip(Tooltip.create(description(holder)));
        }
        previous.active = page > 0;
        next.active = page + 1 < pageCount();
        for (int i = 0; i < slots.length; i++) {
            var holder = find(selected[i]);
            Component name = holder == null ? Component.translatable(PREFIX + "empty") : holder.value().description();
            slots[i].setMessage(fit(Component.literal((i == target ? "> " : "") + (i + 1) + ". ")
                    .append(name), slots[i].getWidth() - 8));
            slots[i].setTooltip(Tooltip.create(holder == null ? Component.translatable(PREFIX + "empty") : description(holder)));
            int maxLevel = holder == null ? 0 : EnchantmentChoiceBagItem.maxLevel(holder.key().location(), holder.value());
            levelInputs[i].setEditable(maxLevel != 1);
            levelInputs[i].setTooltip(Tooltip.create(holder == null ? Component.translatable(PREFIX + "level")
                    : Component.translatable(PREFIX + "range", maxLevel)));
        }
        updateConfirm();
    }

    private Component fit(Component text, int maxWidth) {
        String value = text.getString();
        return font.width(value) <= maxWidth ? text : Component.literal(
                font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…");
    }

    private int level(int index) {
        try { return Integer.parseInt(levels[index]); }
        catch (NumberFormatException ignored) { return 0; }
    }

    private boolean valid() {
        for (int i = 0; i < selected.length; i++) {
            var holder = find(selected[i]);
            if (holder == null || level(i) < 1
                    || level(i) > EnchantmentChoiceBagItem.maxLevel(selected[i], holder.value())) return false;
        }
        return true;
    }

    private void updateConfirm() {
        if (confirm != null) confirm.active = !submitted && valid();
    }

    private void submit() {
        if (submitted || !valid()) return;
        submitted = true;
        updateConfirm();
        List<EnchantmentChoiceBagPayload.Choice> choices = new ArrayList<>();
        for (int i = 0; i < selected.length; i++) choices.add(new EnchantmentChoiceBagPayload.Choice(selected[i], level(i)));
        PacketDistributor.sendToServer(new EnchantmentChoiceBagPayload.Confirm(offhand, choices));
        onClose();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xD0101714, 0xEE0A0F0D);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left, top, left + panelWidth, top + 238, 0xEE16211B);
        graphics.drawCenteredString(font, title, width / 2, top + 6, 0xFFD9FFE4);
        graphics.drawCenteredString(font, Component.translatable(PREFIX + "hint"), width / 2, top + 20, 0xFFB8C2BA);
        graphics.drawCenteredString(font, Component.translatable(PREFIX + "page", page + 1, pageCount()),
                left + 8 + (panelWidth - 30) / 4, top + 200, 0xFFFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
