package com.emberstar.endbounember.world.lunar;

import net.minecraft.world.entity.MobCategory;

/** Scoped to a natural spawning pass, never a global mob-category mutation. */
public final class LunarSpawnContext {
    public static final ThreadLocal<Double> MULTIPLIER = ThreadLocal.withInitial(() -> 1.0);
    private LunarSpawnContext() {}
    public static int cap(MobCategory category, int original) {
        return category == MobCategory.MONSTER ? (int) Math.ceil(original * MULTIPLIER.get()) : original;
    }
}
