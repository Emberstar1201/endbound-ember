package com.emberstar.endbounember.client;

import java.util.Map;

import com.emberstar.endbounember.mixin.SoundEngineAccessor;
import com.emberstar.endbounember.mixin.SoundManagerAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;

public final class MusicChannelControl {
    private MusicChannelControl() {}

    public static void setPaused(SoundInstance instance, boolean paused) {
        if (instance == null) return;
        Minecraft minecraft = Minecraft.getInstance();
        SoundEngine engine = ((SoundManagerAccessor) minecraft.getSoundManager()).endboundEmber$getSoundEngine();
        Map<SoundInstance, ChannelAccess.ChannelHandle> channels =
                ((SoundEngineAccessor) (Object) engine).endboundEmber$getInstanceToChannel();
        ChannelAccess.ChannelHandle handle = channels.get(instance);
        if (handle == null) return;
        handle.execute(channel -> ((ChannelResumeAccess) (Object) channel).endboundEmber$setIndependentlyPaused(paused));
    }

    public static boolean isActive(SoundInstance instance) {
        if (instance == null) return false;
        SoundEngine engine = ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager())
                .endboundEmber$getSoundEngine();
        ChannelAccess.ChannelHandle handle = ((SoundEngineAccessor) (Object) engine)
                .endboundEmber$getInstanceToChannel().get(instance);
        return handle != null && !handle.isStopped();
    }
}
