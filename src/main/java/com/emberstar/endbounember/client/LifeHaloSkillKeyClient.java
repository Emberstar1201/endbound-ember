package com.emberstar.endbounember.client;

import org.lwjgl.glfw.GLFW;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.LifeHaloSkillPayload;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/** 生命光环主动技能键；默认绑定小键盘 4/5，可在控制设置中独立修改。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class LifeHaloSkillKeyClient {
    public static final KeyMapping DEW_KEY = new KeyMapping(
            "key.endbound_ember.life_halo_dew", GLFW.GLFW_KEY_KP_4, "key.categories.endbound_ember");
    public static final KeyMapping ECHOES_KEY = new KeyMapping(
            "key.endbound_ember.life_halo_echoes", GLFW.GLFW_KEY_KP_5, "key.categories.endbound_ember");

    private LifeHaloSkillKeyClient() {
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(DEW_KEY);
        event.register(ECHOES_KEY);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        if (minecraft.screen != null) {
            while (DEW_KEY.consumeClick()) { }
            while (ECHOES_KEY.consumeClick()) { }
            return;
        }
        boolean wearsHalo = minecraft.player.getItemBySlot(EquipmentSlot.HEAD).is(EndboundEmber.LIFE_HALO.get())
                || ModList.get().isLoaded("curios")
                        && com.emberstar.endbounember.compat.CuriosCompat.isEquipped(
                                minecraft.player, EndboundEmber.LIFE_HALO.get());
        while (DEW_KEY.consumeClick()) {
            if (wearsHalo) LifeHaloSkillPayload.send(LifeHaloSkillPayload.DEW_REVIVAL);
        }
        while (ECHOES_KEY.consumeClick()) {
            if (wearsHalo) LifeHaloSkillPayload.send(LifeHaloSkillPayload.OPEN_ECHOES);
        }
    }
}
