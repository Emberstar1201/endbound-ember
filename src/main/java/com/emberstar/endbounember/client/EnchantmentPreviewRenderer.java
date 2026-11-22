package com.emberstar.endbounember.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.network.EnchantmentPreviewClientCache;
import com.emberstar.endbounember.network.EnchantmentPreviewPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;

/** 用服务端预览替换附魔台悬停提示中的单条线索，保留原版需求提示。 */
public final class EnchantmentPreviewRenderer {
    private EnchantmentPreviewRenderer() {
    }

    public static List<Component> tooltipLines(EnchantmentScreen screen, List<Component> vanillaLines,
            int mouseX, int mouseY) {
        if (!Config.BETTER_LUCK_ENCHANTMENT.get()) return vanillaLines;
        Level level = Minecraft.getInstance().level;
        if (level == null || vanillaLines.isEmpty()) return vanillaLines;

        EnchantmentMenu menu = screen.getMenu();
        List<List<EnchantmentPreviewPayload.Entry>> rows = EnchantmentPreviewClientCache.rowsFor(menu.containerId);
        int localMouseX = mouseX - screen.getGuiLeft();
        int localMouseY = mouseY - screen.getGuiTop();
        for (int row = 0; row < 3; row++) {
            int rowTop = 14 + 19 * row;
            // 与原版 isHovering(60, rowTop, 108, 17, mouseX, mouseY) 的边界一致。
            if (localMouseX < 59 || localMouseX >= 169
                    || localMouseY < rowTop - 1 || localMouseY >= rowTop + 18
                    || menu.costs[row] <= 0) continue;
            if (row >= rows.size() || rows.get(row).isEmpty()) return vanillaLines;

            Registry<Enchantment> registry = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
            List<Component> lines = new ArrayList<>();
            for (EnchantmentPreviewPayload.Entry entry : rows.get(row)) {
                Optional<Holder.Reference<Enchantment>> holder = registry.getHolder(entry.enchantment());
                if (holder.isEmpty()) return vanillaLines;
                lines.add(Enchantment.getFullname(holder.get(), entry.level()));
            }
            // 不按可负担性过滤，原版后续行负责显示等级不足、青金石不足等提示。
            lines.addAll(vanillaLines.subList(1, vanillaLines.size()));
            return lines;
        }
        return vanillaLines;
    }
}
