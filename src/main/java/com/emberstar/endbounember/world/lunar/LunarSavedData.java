package com.emberstar.endbounember.world.lunar;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class LunarSavedData extends SavedData {
    public long rolledDay = -1, eventDay = -1, lastSpecialDay = -100000, lastSuperDay = -100000;
    public LunarEventType selected = LunarEventType.NONE;
    public static LunarSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(LunarSavedData::new, LunarSavedData::load, null),
                "endbound_ember_lunar_events");
    }
    public static LunarSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new LunarSavedData();
        data.rolledDay = tag.getLong("RolledDay");
        data.eventDay = tag.getLong("EventDay");
        data.lastSpecialDay = tag.getLong("LastSpecialDay");
        data.lastSuperDay = tag.getLong("LastSuperDay");
        data.selected = LunarEventType.fromId(tag.getString("Selected"));
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("RolledDay", rolledDay);
        tag.putLong("EventDay", eventDay);
        tag.putLong("LastSpecialDay", lastSpecialDay);
        tag.putLong("LastSuperDay", lastSuperDay);
        tag.putString("Selected", selected.id);
        return tag;
    }
    public void select(long day, LunarEventType type) {
        rolledDay = Math.max(day, rolledDay);
        eventDay = day;
        selected = type;
        if (type != LunarEventType.NONE) lastSpecialDay = day;
        if (type.isSuper()) lastSuperDay = day;
        setDirty();
    }
}
