package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class LunarResourceReload {
    private LunarResourceReload() {}
    @SubscribeEvent public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new SimplePreparableReloadListener<Void>() {
            @Override protected Void prepare(ResourceManager manager, ProfilerFiller profiler) { return null; }
            @Override protected void apply(Void unused, ResourceManager manager, ProfilerFiller profiler) {
                LunarMoonTexture.invalidate();
            }
        });
    }
}
