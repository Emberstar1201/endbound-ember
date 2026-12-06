package com.emberstar.endbounember.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.network.BossMusicStatePayload;

@EventBusSubscriber(value = Dist.CLIENT)
public final class HerobrineBossMusicClient {
    private static final ResourceLocation HEROBRINE_MUSIC =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "herobrine_boss_music");
    private static final ResourceLocation ANAHITA_MUSIC =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "anahita_boss_music");
    private static ResourceLocation musicId = HEROBRINE_MUSIC;
    private static SimpleSoundInstance instance;
    private static boolean playing;

    private HerobrineBossMusicClient() {}

    public static void startOrResume(int track) {
        ResourceLocation next = track == BossMusicStatePayload.ANAHITA ? ANAHITA_MUSIC : HEROBRINE_MUSIC;
        if (instance != null && !next.equals(musicId)) {
            Minecraft.getInstance().getSoundManager().stop(instance);
            instance = null;
        }
        musicId = next;
        playing = true;
        if (instance != null && MusicChannelControl.isActive(instance)) {
            MusicChannelControl.setPaused(instance, false);
            return;
        }
        instance = SimpleSoundInstance.forMusic(SoundEvent.createVariableRangeEvent(musicId));
        Minecraft.getInstance().getSoundManager().play(instance);
        MusicChannelControl.setPaused(instance, !ClientMusicPlayer.isBossMusicActive());
    }

    public static void pause() {
        playing = false;
        MusicChannelControl.setPaused(instance, true);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        MusicChannelControl.setPaused(instance, true);
        instance = null;
        playing = false;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!playing || instance == null || MusicChannelControl.isActive(instance)) return;
        instance = SimpleSoundInstance.forMusic(SoundEvent.createVariableRangeEvent(musicId));
        Minecraft.getInstance().getSoundManager().play(instance);
        MusicChannelControl.setPaused(instance, !ClientMusicPlayer.isBossMusicActive());
    }

    public static void clear() {
        playing = false;
        instance = null;
    }
}
