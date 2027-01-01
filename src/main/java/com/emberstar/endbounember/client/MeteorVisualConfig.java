package com.emberstar.endbounember.client;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class MeteorVisualConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    static {
        var b = new ModConfigSpec.Builder();
        ENABLED = b.comment("Render meteor streaks through the standard particle pipeline, including with Iris shaders.")
                .define("renderMeteors", true);
        SPEC = b.build();
    }
    private MeteorVisualConfig() {}
}
