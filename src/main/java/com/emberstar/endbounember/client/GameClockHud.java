package com.emberstar.endbounember.client;

import java.util.Locale;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * 右下角的游戏内时钟：把当天游戏刻换算成 24 小时制的时:分:秒。
 * 原版一天 24000 刻对应 24 小时，刻度 0 为早上 6 点，1 刻约等于 3.6 游戏内秒。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class GameClockHud {
    private static final long TICKS_PER_DAY = 24000L;
    private static final long SECONDS_PER_DAY = 86400L;
    /** 游戏刻 0 对应的时钟秒数（06:00:00）。 */
    private static final long DAWN_OFFSET = 6L * 3600L;
    private static final int MARGIN = 4;
    private static final int COLOR = 0xFFFFFFFF;

    private GameClockHud() {
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!Config.CLOCK_HUD_ENABLED.get() || minecraft.player == null || minecraft.level == null
                || minecraft.options.hideGui || minecraft.screen != null) {
            return;
        }

        long dayTicks = Math.floorMod(minecraft.level.getDayTime(), TICKS_PER_DAY);
        long seconds = Math.floorMod(Math.round(dayTicks * (double) SECONDS_PER_DAY / TICKS_PER_DAY) + DAWN_OFFSET,
                SECONDS_PER_DAY);
        String time = String.format(Locale.ROOT, "%02d:%02d:%02d",
                seconds / 3600L, seconds % 3600L / 60L, seconds % 60L);
        String text = Component.translatable("endbound_ember.fps_hud.clock",
                Math.floorDiv(minecraft.level.getDayTime(), TICKS_PER_DAY), time).getString();

        GuiGraphics graphics = event.getGuiGraphics();
        int x = graphics.guiWidth() - minecraft.font.width(text) - MARGIN;
        int y = graphics.guiHeight() - minecraft.font.lineHeight - MARGIN;
        graphics.drawString(minecraft.font, text, x, y, COLOR, true);
    }
}