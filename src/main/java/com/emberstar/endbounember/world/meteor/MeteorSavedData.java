package com.emberstar.endbounember.world.meteor;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class MeteorSavedData extends SavedData {
    public long rolledDay = -1, showerDay = -1, lastShowerDay = -100000;
    public static MeteorSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(MeteorSavedData::new, MeteorSavedData::load, null),
                "endbound_ember_meteors");
    }
    public boolean roll(long day, double chance, int cooldown, double roll) {
        if (day <= rolledDay) return false;
        select(day, day - lastShowerDay >= cooldown && roll < chance);
        return showerDay == day;
    }
    public void select(long day, boolean shower) {
        rolledDay = Math.max(rolledDay, day);
        showerDay = shower ? day : -1;
        if (shower) lastShowerDay = Math.max(lastShowerDay, day);
        setDirty();
    }
    public static MeteorSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new MeteorSavedData();
        if (tag.contains("RolledDay")) data.rolledDay = tag.getLong("RolledDay");
        if (tag.contains("ShowerDay")) data.showerDay = tag.getLong("ShowerDay");
        if (tag.contains("LastShowerDay")) data.lastShowerDay = tag.getLong("LastShowerDay");
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("RolledDay", rolledDay);
        tag.putLong("ShowerDay", showerDay);
        tag.putLong("LastShowerDay", lastShowerDay);
        return tag;
    }
}
