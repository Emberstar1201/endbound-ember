package com.emberstar.endbounember.client;

import java.util.List;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.item.FreeWillSwordLaws;
import com.emberstar.endbounember.network.FreeWillLawPayload;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 剑律十四行诗客户端：H 打开选律盘，右键释放当前剑律（拂晓满能量时自动让给剑气）。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class FreeWillLawClient {
    private static final String CATEGORY = "key.categories.endbound_ember";
    private static final KeyMapping OPEN = new KeyMapping("key.endbound_ember.sword_law", GLFW.GLFW_KEY_H, CATEGORY);

    private FreeWillLawClient() {}

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.player == null) return;
        while (OPEN.consumeClick()) {
            if (FreeWillSwordLaws.available(minecraft.player)) {
                PacketDistributor.sendToServer(new FreeWillLawPayload.Request(FreeWillLawPayload.OPEN));
            }
        }
    }

    public static void open(int selected) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null && minecraft.player != null && FreeWillSwordLaws.available(minecraft.player)) {
            minecraft.setScreen(new LawScreen(selected));
        }
    }

    private static final class LawScreen extends Screen {
        private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII", "XIII", "XIV"};
        private final int selected;
        private int hovered;
        private final Button[] buttons = new Button[FreeWillSwordLaws.COUNT];

        LawScreen(int selected) {
            super(net.minecraft.network.chat.Component.translatable("screen.endbound_ember.sword_law"));
            this.selected = selected;
        }

        @Override
        protected void init() {
            int cx = width / 2, cy = height / 2;
            int radiusX = Math.min(100, width / 2 - 20);
            int radiusY = Math.min(62, height / 2 - 30);
            for (int i = 0; i < buttons.length; i++) {
                double angle = i * Math.PI * 2 / buttons.length - Math.PI / 2;
                int x = cx + (int) Math.round(Math.cos(angle) * radiusX);
                int y = cy + (int) Math.round(Math.sin(angle) * radiusY);
                int law = i + 1;
                net.minecraft.network.chat.Component number = net.minecraft.network.chat.Component.literal(ROMAN[i]);
                if (law == selected) number = number.copy().withStyle(style -> style.withColor(0xFFCF66));
                buttons[i] = addRenderableWidget(Button.builder(number, button -> {
                    PacketDistributor.sendToServer(new FreeWillLawPayload.Request(law));
                    onClose();
                }).bounds(x - 13, y - 9, 26, 18).build());
            }
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.render(graphics, mouseX, mouseY, partialTick);
            hovered = 0;
            for (int i = 0; i < buttons.length; i++) {
                if (buttons[i].isMouseOver(mouseX, mouseY)) {
                    hovered = i + 1;
                    break;
                }
            }
            int center = width / 2;
            int law = hovered != 0 ? hovered : selected;
            graphics.drawCenteredString(font, title, center, height / 2 - 29, 0xFFCF66);
            graphics.drawCenteredString(font, FreeWillSwordLaws.label(law), center, height / 2 - 11, 0xFFFFFF);
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(
                    net.minecraft.network.chat.Component.translatable("endbound_ember.sword_law." + law + ".description"),
                    Math.max(80, width - 40));
            int y = height / 2 + 5;
            for (var line : lines) {
                graphics.drawCenteredString(font, line, center, y, 0xDDDDDD);
                y += font.lineHeight + 2;
            }
        }

        @Override
        public void tick() {
            if (minecraft.player == null || !FreeWillSwordLaws.available(minecraft.player)) {
                onClose();
                return;
            }
            int key = OPEN.getKey().getValue();
            if (key >= 0 && InputConstants.isKeyDown(minecraft.getWindow().getWindow(), key)) return;
            if (hovered != 0) PacketDistributor.sendToServer(new FreeWillLawPayload.Request(hovered));
            onClose();
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
