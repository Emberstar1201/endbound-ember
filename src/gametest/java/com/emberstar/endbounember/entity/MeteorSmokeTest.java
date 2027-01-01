package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.IrisCompat;
import com.emberstar.endbounember.world.meteor.MeteorEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in visual regression in the existing disposable compatibility-test world. */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class MeteorSmokeTest {
    private static int ticks;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("endbound.meteorSmokeTest")) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        ticks++;
        mc.player.setYRot(0); mc.player.yRotO = 0;
        mc.player.setXRot(-60); mc.player.xRotO = -60;
        if (ticks == 80) mc.getSingleplayerServer().execute(() -> {
            com.emberstar.endbounember.world.meteor.MeteorConfig.SPORADIC_CHANCE.set(0.0);
            com.emberstar.endbounember.world.meteor.MeteorConfig.SHOWER_CHANCE.set(0.0);
            var server = mc.getSingleplayerServer();
            var source = server.createCommandSourceStack().withPermission(4).withSuppressedOutput();
            for (String command : new String[]{"time set midnight", "weather clear", "gamerule doDaylightCycle false",
                    "gamemode spectator @a", "tp @a 0 200 0 0 -60", "effect clear @a", "embermoon end", "embermeteor end"})
                server.getCommands().performPrefixedCommand(source, command);
        });
        if (ticks == 140 || ticks == 220 || ticks == 300 || ticks == 380) {
            int stage = (ticks - 140) / 80;
            mc.getSingleplayerServer().execute(() -> {
            var level = mc.getSingleplayerServer().overworld();
            for (var player : level.players()) {
                if (stage < 3) MeteorEvents.emit(level, player, true, 0, seedFor(stage), 0);
                else for (int i = 0; i < 3; i++) MeteorEvents.emit(level, player, true, i * 5, seedFor(i), i);
            }
            });
        }
        if (ticks == 130 || ticks == 160 || ticks == 244 || ticks == 324 || ticks == 404 || ticks == 410) {
            Screenshot.grab(mc.gameDirectory, "meteor-diverse-" + IrisCompat.isShaderPackInUse() + "-" + ticks + ".png", mc.getMainRenderTarget(), m -> {});
            EndboundEmber.LOGGER.info("METEOR_SMOKE_CAPTURE: tick={}, shaders={}", ticks, IrisCompat.isShaderPackInUse());
        }
        if (ticks == 450) {
            EndboundEmber.LOGGER.info("METEOR_SMOKE_COMPLETE: shaders={}", IrisCompat.isShaderPackInUse());
            mc.stop();
        }
    }
    private static long seedFor(int kind) {
        var random = net.minecraft.util.RandomSource.create(123);
        for (int i = 0; i < 1000; i++) {
            long seed = random.nextLong();
            if (com.emberstar.endbounember.world.meteor.MeteorAppearance.fromSeed(seed).kind() == kind) return seed;
        }
        throw new IllegalStateException("No meteor appearance for " + kind);
    }
}
