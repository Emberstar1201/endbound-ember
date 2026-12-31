package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.client.LunarClient;
import com.emberstar.endbounember.client.LunarMoonTexture;
import com.emberstar.endbounember.compat.IrisCompat;
import com.emberstar.endbounember.world.lunar.LunarEventType;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Opt-in visual checks in a disposable quick-play world; excluded from the published JAR. */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class LunarIrisSmokeTest {
    private static int ticks, stage;
    private static final String[] EVENTS = {"none", "blood", "harvest", "blue", "super", "super_blood", "super_harvest", "super_blue", "blood", "none"};

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("endbound.lunarSmokeTest")) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        ticks++;
        // Keep before/after moon size captures comparable, including when the test window has focus.
        mc.player.setYRot(0);
        mc.player.setXRot(-85);
        mc.player.yRotO = 0;
        mc.player.xRotO = -85;
        if (ticks == 100 || ticks > 100 && (ticks - 100) % 100 == 0) {
            if (stage >= EVENTS.length) {
                EndboundEmber.LOGGER.info("LUNAR_SMOKE_PASS: completed sky/texture checks; Iris shaders active={}", IrisCompat.isShaderPackInUse());
                mc.stop();
                return;
            }
            String next = EVENTS[stage];
            int selectedStage = stage;
            mc.getSingleplayerServer().execute(() -> {
                var server = mc.getSingleplayerServer();
                if (server == null) return;
                var commands = server.getCommands();
                var source = server.createCommandSourceStack().withPermission(4).withSuppressedOutput();
                commands.performPrefixedCommand(source, "time set midnight");
                commands.performPrefixedCommand(source, "weather clear");
                if (selectedStage == 0) commands.performPrefixedCommand(source, "effect clear @a minecraft:night_vision");
                commands.performPrefixedCommand(source, "gamerule doDaylightCycle false");
                commands.performPrefixedCommand(source, "gamemode spectator @a");
                commands.performPrefixedCommand(source, "tp @a 0 200 0 0 -85");
                commands.performPrefixedCommand(source, next.equals("none") ? "embermoon end" : "embermoon start " + next);
                if (selectedStage == 8) commands.performPrefixedCommand(source, "effect give @a minecraft:night_vision 600 0 true");
            });
        }
        if (ticks >= 150 && (ticks - 150) % 100 == 0) {
            try {
                if (!LunarClient.current().id.equals(EVENTS[stage])) throw new IllegalStateException("Moon state did not synchronize");
                checkGlState();
                Screenshot.grab(mc.gameDirectory, "lunar-" + stage + "-" + EVENTS[stage] + ".png", mc.getMainRenderTarget(), message -> {});
                EndboundEmber.LOGGER.info("LUNAR_SMOKE_STAGE: {} {}, Iris shaders active={}", stage, EVENTS[stage], IrisCompat.isShaderPackInUse());
                stage++;
            } catch (RuntimeException error) {
                EndboundEmber.LOGGER.error("LUNAR_SMOKE_FAIL", error);
                mc.stop();
            }
        }
    }

    private static void checkGlState() {
        LunarMoonTexture.invalidate();
        int[] before = state();
        float[] color = RenderSystem.getShaderColor().clone();
        ResourceLocation original = ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png");
        ResourceLocation selected = LunarMoonTexture.select(original);
        if (!Arrays.equals(before, state()) || !Arrays.equals(color, RenderSystem.getShaderColor()))
            throw new IllegalStateException("Moon texture upload leaked GL state");
        if (LunarClient.current() != LunarEventType.NONE && LunarClient.current() != LunarEventType.SUPER
                && selected.equals(original)) throw new IllegalStateException("Colored moon texture was not generated");
    }

    private static int[] state() {
        return new int[]{GlStateManager._getActiveTexture(), GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D),
                GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING),
                GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT),
                GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH), GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS),
                GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS), GL11.glGetInteger(GL11.GL_DEPTH_WRITEMASK)};
    }
}
