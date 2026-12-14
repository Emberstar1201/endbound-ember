package com.emberstar.endbounember.compat;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.ModAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.registries.DeferredItem;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class IlluminationSonnetEvents {
    private IlluminationSonnetEvents() {}

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        DeferredItem<?> sonnet = EndboundEmber.ILLUMINATION_SONNET;
        if (sonnet != null && event.getOriginalStack().is(sonnet.get())
                && event.getOriginalStack().getCount() > event.getCurrentStack().getCount()) {
            ModAdvancements.award(player, "illumination_sonnet");
        }
    }
}
