package com.emberstar.endbounember.world.lunar;

import net.minecraft.network.chat.Component;

public enum LunarEventType {
    NONE("none", 0xffffff), BLOOD("blood", 0xe84646), HARVEST("harvest", 0xffd46a),
    BLUE("blue", 0x55dddd), SUPER("super", 0xffffff),
    SUPER_BLOOD("super_blood", 0xff3030), SUPER_HARVEST("super_harvest", 0xffdb63),
    SUPER_BLUE("super_blue", 0x33ffff);

    public final String id;
    public final int color;
    LunarEventType(String id, int color) { this.id = id; this.color = color; }
    public boolean isSuper() { return this == SUPER || this == SUPER_BLOOD || this == SUPER_HARVEST || this == SUPER_BLUE; }
    public boolean isBlood() { return this == BLOOD || this == SUPER_BLOOD; }
    public boolean isHarvest() { return this == HARVEST || this == SUPER_HARVEST; }
    public boolean isBlue() { return this == BLUE || this == SUPER_BLUE; }
    public double monsterCapMultiplier() {
        return this == SUPER_BLOOD ? LunarConfig.SUPER_BLOOD_CAP.get() : isBlood() ? LunarConfig.BLOOD_CAP.get() : 1;
    }
    public double harvestMultiplier() { return this == SUPER_HARVEST ? LunarConfig.SUPER_HARVEST_DROPS.get() : LunarConfig.HARVEST_DROPS.get(); }
    public double experienceMultiplier() { return this == SUPER_BLUE ? LunarConfig.SUPER_BLUE_XP.get() : LunarConfig.BLUE_XP.get(); }
    public double costMultiplier() { return this == SUPER_BLUE ? LunarConfig.SUPER_BLUE_COST.get() : LunarConfig.BLUE_COST.get(); }
    public double beaconMultiplier() { return this == SUPER_BLUE ? LunarConfig.SUPER_BLUE_BEACON.get() : LunarConfig.BLUE_BEACON.get(); }
    public Component title() { return Component.translatable("lunar.endbound_ember." + id); }
    public static LunarEventType fromId(String id) {
        for (var type : values()) if (type.id.equals(id)) return type;
        return NONE;
    }
}
