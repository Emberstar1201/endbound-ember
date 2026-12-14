package com.emberstar.endbounember.client;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Set;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen.ConfigurationSectionScreen;

/**
 * 在配置界面追加模组自定义入口：「游戏配置」分区末尾的 BOSS 战配乐，
 * 以及客户端分区里的 F3 HUD 位置编辑按钮。
 */
public class BossMusicConfigScreen extends ConfigurationSectionScreen {
    /** 位置由拖动界面写入，不在配置文件界面里单独列出。 */
    private static final Set<String> HIDDEN_KEYS = Set.of("fpsHudX", "fpsHudY");

    /** 本分区对应的配置文件，用来判断是否要显示配乐入口 */
    private final ModConfig modConfig;

    public BossMusicConfigScreen(Screen parent, ModConfig.Type type, ModConfig modConfig, Component title) {
        super(parent, type, modConfig, title, (context, key, element) ->
                HIDDEN_KEYS.contains(key) ? null : element);
        this.modConfig = modConfig;
    }

    @Override
    protected Collection<? extends Element> createSyntheticValues() {
        Collection<Element> elements = new ArrayList<>(super.createSyntheticValues());
        if (modConfig.getType() == ModConfig.Type.COMMON) {
            // 只有游戏配置分区需要配乐入口
            addBossMusicEntries(elements, false);
            addBossMusicEntries(elements, true);
        } else if (modConfig.getType() == ModConfig.Type.CLIENT && hasFpsHudSettings()) {
            addFpsHudPositionEntry(elements);
        }
        return elements;
    }

    /** 判断当前是否是包含 F3 HUD 开关的客户端配置顶层分区。 */
    private boolean hasFpsHudSettings() {
        return context.entries().stream().anyMatch(entry -> "fpsHudEnabled".equals(entry.getKey()));
    }

    private void addFpsHudPositionEntry(Collection<Element> elements) {
        Button positionButton = Button.builder(
                Component.translatable("endbound_ember.configuration.fpsHudPosition.button"),
                pressed -> {
                    if (this.minecraft != null) {
                        this.minecraft.setScreen(new FPSHud.PositionScreen(this));
                    }
                })
                .width(Button.DEFAULT_WIDTH)
                .build();
        elements.add(new Element(
                Component.translatable("endbound_ember.configuration.fpsHudPosition"),
                Component.translatable("endbound_ember.configuration.fpsHudPosition.tooltip"),
                positionButton,
                false));
    }

    private void addBossMusicEntries(Collection<Element> elements, boolean anahita) {
        Component boss = anahita ? Component.translatable("entity.endbound_ember.anahita") : Component.literal("Him");
        Button folderButton = Button.builder(
                Component.translatable("endbound_ember.configuration.bossMusic.openFolder"),
                pressed -> BossMusicPack.openImportFolder(anahita))
                .width(Button.DEFAULT_WIDTH)
                .build();
        elements.add(new Element(
                Component.translatable("endbound_ember.configuration.bossMusic.import").append(" - ").append(boss),
                Component.translatable("endbound_ember.configuration.bossMusic.import.tooltip"),
                folderButton,
                false));

        Button playlistButton = Button.builder(
                Component.translatable("endbound_ember.configuration.bossMusic.playlist.button"),
                pressed -> {
                    if (this.minecraft != null) {
                        this.minecraft.setScreen(new BossMusicPlaylistScreen(this, anahita));
                    }
                })
                .width(Button.DEFAULT_WIDTH)
                .build();
        elements.add(new Element(
                Component.translatable("endbound_ember.configuration.bossMusic.playlist").append(" - ").append(boss),
                Component.translatable("endbound_ember.configuration.bossMusic.playlist.tooltip"),
                playlistButton,
                false));
    }
}
