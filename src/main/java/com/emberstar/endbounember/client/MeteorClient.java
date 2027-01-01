package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.MeteorPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

public final class MeteorClient {
    private MeteorClient() {}
    public static void receive(MeteorPayload p) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension() != Level.OVERWORLD || !MeteorVisualConfig.ENABLED.get()) return;
        // Direct creation bypasses vanilla's 32-block particle distance limit. The server bounds traffic.
        var particle = mc.particleEngine.createParticle(EndboundEmber.METEOR.get(), p.x(), p.y(), p.z(), p.vx(), p.vy(), p.vz());
        if (particle instanceof MeteorParticle meteor) meteor.configure(p.appearanceSeed(), p.startsAt());
    }
}
