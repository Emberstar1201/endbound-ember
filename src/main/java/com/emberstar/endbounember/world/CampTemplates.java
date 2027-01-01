package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/** Both appearances share one structure placement and the same population/loot rules. */
public final class CampTemplates {
    public static final ResourceLocation BASE = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "zombie_girl_camp");
    public static final ResourceLocation VARIANT = ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "zombie_girl_camp_1");
    private CampTemplates() {}
    public static boolean isCamp(ResourceLocation id) { return BASE.equals(id) || VARIANT.equals(id); }
    public static ResourceLocation choose(RandomSource random) { return random.nextBoolean() ? BASE : VARIANT; }
}
