package com.emberstar.endbounember.client;

import java.util.List;

import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.AnahitaDisciplinePayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class AnahitaDisciplineClient {
    private static final KeyMapping OPEN_KEY = new KeyMapping(
            "key.endbound_ember.anahita_disciplines", GLFW.GLFW_KEY_U, "key.categories.endbound_ember");
    private static final String TEXT = "endbound_ember.anahita_disciplines.";
    private static final String[] NUMERALS = {
            "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII", "XIII", "XIV"
    };
    private static final int ALL_MASK = (1 << NUMERALS.length) - 1;
    private static final double TURN = 2.0 * Math.PI;
    private static final double STEP = TURN / NUMERALS.length;
    private static final double START = -Math.PI / 2.0;
    private static final int ALL_BLUE = 0xFF66B2FF;

    private AnahitaDisciplineClient() {
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_KEY);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        boolean openRequested = false;
        while (OPEN_KEY.consumeClick()) {
            openRequested = true;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (openRequested && minecraft.player != null && minecraft.screen == null) {
            PacketDistributor.sendToServer(new AnahitaDisciplinePayload.Request(-1, 0));
        }
    }

    public static void open(int token, int mask) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.screen == null) {
            minecraft.setScreen(new WheelScreen(token, mask));
        }
    }

    @SubscribeEvent
    public static void renderDisciplines(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        Vec3 cameraPos = event.getCamera().getPosition();
        boolean firstPerson = minecraft.options.getCameraType().isFirstPerson();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = minecraft.renderBuffers().bufferSource();
        Font font = minecraft.font;
        for (Player player : minecraft.level.players()) {
            if (!player.isAlive() || player.isInvisible() || (firstPerson && player == event.getCamera().getEntity())) {
                continue;
            }
            int mask = AnahitaDisciplinePayload.clientMask(player) & ALL_MASK;
            if (mask == 0 || !player.shouldRender(cameraPos.x, cameraPos.y, cameraPos.z)
                    || !event.getFrustum().isVisible(player.getBoundingBox().inflate(1.6, 0.0, 1.6))) {
                continue;
            }
            Vec3 position = player.getPosition(partialTick).subtract(cameraPos);
            pose.pushPose();
            pose.translate(position.x, position.y + player.getBbHeight() * 0.55, position.z);
            for (int i = 0; i < NUMERALS.length; i++) {
                double angle = START + i * STEP + (player.tickCount + partialTick) * 0.008;
                boolean active = (mask & (1 << i)) != 0;
                int color = mask == ALL_MASK ? ALL_BLUE : active ? 0xFFFFE7A8 : 0xFF777184;
                float scale = active ? 0.022F : 0.018F;
                String numeral = NUMERALS[i];
                pose.pushPose();
                pose.translate(Math.cos(angle) * 1.45, 0.0, Math.sin(angle) * 1.45);
                pose.mulPose(event.getCamera().rotation());
                pose.scale(scale, -scale, scale);
                font.drawInBatch(numeral, -font.width(numeral) / 2.0F, -font.lineHeight / 2.0F,
                        color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    private static final class WheelScreen extends Screen {
        private static final int ARC_SEGMENTS = 8;
        private static final double SECTOR_GAP = 0.018;

        private final int token;
        private int mask;
        private int centerX;
        private int centerY;
        private int outerRadius;
        private int innerRadius;

        private WheelScreen(int token, int mask) {
            super(Component.translatable(TEXT + "title"));
            this.token = token;
            this.mask = mask & ALL_MASK;
        }

        @Override
        protected void init() {
            centerX = width / 2;
            centerY = height / 2;
            outerRadius = Math.min(126, Math.max(28, Math.min(width, height - 34) / 2));
            innerRadius = outerRadius * 3 / 5;
            int buttonWidth = Math.min(72, innerRadius * 2);
            addRenderableWidget(Button.builder(Component.translatable(TEXT + "select_all"), button -> mask = ALL_MASK)
                    .bounds(centerX - buttonWidth / 2, centerY - 21, buttonWidth, 16).build());
            addRenderableWidget(Button.builder(Component.translatable(TEXT + "clear"), button -> mask = 0)
                    .bounds(centerX - buttonWidth / 2, centerY - 4, buttonWidth, 16).build());
            addRenderableWidget(Button.builder(Component.translatable(TEXT + "apply"), button -> {
                PacketDistributor.sendToServer(new AnahitaDisciplinePayload.Request(token, mask));
                onClose();
            }).bounds(centerX - buttonWidth / 2, centerY + 13, buttonWidth, 16).build());
        }

        @Override
        public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(0, 0, width, height, 0xBD10121A);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int hovered = sectorAt(mouseX, mouseY);
            VertexConsumer vertices = graphics.bufferSource().getBuffer(RenderType.gui());
            Matrix4f matrix = graphics.pose().last().pose();
            for (int i = 0; i < NUMERALS.length; i++) {
                boolean active = (mask & (1 << i)) != 0;
                int color = active ? 0xFF216984 : 0xFF292F3A;
                if (i == hovered) {
                    color = active ? 0xFF308BA9 : 0xFF465260;
                }
                drawSector(vertices, matrix, i, color);
            }
            graphics.flush();

            double textRadius = (innerRadius + outerRadius) / 2.0;
            for (int i = 0; i < NUMERALS.length; i++) {
                double angle = START + i * STEP;
                int x = centerX + (int) Math.round(Math.cos(angle) * textRadius);
                int y = centerY + (int) Math.round(Math.sin(angle) * textRadius) - font.lineHeight / 2;
                int color = (mask & (1 << i)) != 0 ? 0xFFF4FAFF : 0xFFB1BAC8;
                graphics.drawCenteredString(font, NUMERALS[i], x, y, color);
            }
            graphics.drawCenteredString(font, title, centerX, Math.max(3, centerY - outerRadius - 14), 0xFFF4FAFF);
            graphics.drawCenteredString(font, Component.translatable(TEXT + "selected", Integer.bitCount(mask), NUMERALS.length),
                    centerX, centerY - 34, 0xFFE1E8F0);
            super.render(graphics, mouseX, mouseY, partialTick);

            if (hovered >= 0) {
                String key = TEXT + (hovered == 4 ? "peace_be_with_you" : Integer.toString(hovered + 1));
                graphics.renderComponentTooltip(font, List.of(
                        Component.translatable(TEXT + "entry", NUMERALS[hovered], Component.translatable(key + ".name")),
                        Component.translatable(key + ".description")), mouseX, mouseY);
            }
        }

        private void drawSector(VertexConsumer vertices, Matrix4f matrix, int index, int color) {
            double from = START + (index - 0.5) * STEP + SECTOR_GAP;
            double span = STEP - 2.0 * SECTOR_GAP;
            for (int segment = 0; segment < ARC_SEGMENTS; segment++) {
                double angleA = from + span * segment / ARC_SEGMENTS;
                double angleB = from + span * (segment + 1) / ARC_SEGMENTS;
                vertex(vertices, matrix, angleA, innerRadius, color);
                vertex(vertices, matrix, angleB, innerRadius, color);
                vertex(vertices, matrix, angleB, outerRadius, color);
                vertex(vertices, matrix, angleA, outerRadius, color);
            }
        }

        private void vertex(VertexConsumer vertices, Matrix4f matrix, double angle, int radius, int color) {
            vertices.addVertex(matrix, centerX + (float) (Math.cos(angle) * radius),
                    centerY + (float) (Math.sin(angle) * radius), 0.0F).setColor(color);
        }

        private int sectorAt(double x, double y) {
            double dx = x - centerX;
            double dy = y - centerY;
            double radius = Math.hypot(dx, dy);
            if (radius < innerRadius || radius > outerRadius) {
                return -1;
            }
            double angle = (Math.atan2(dy, dx) - START + STEP / 2.0 + TURN) % TURN;
            int index = (int) (angle / STEP);
            double offset = angle - index * STEP;
            return offset < SECTOR_GAP || offset > STEP - SECTOR_GAP ? -1 : index;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (super.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            int index = sectorAt(mouseX, mouseY);
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && index >= 0) {
                mask ^= 1 << index;
                return true;
            }
            return false;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
