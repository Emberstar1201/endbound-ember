package com.emberstar.endbounember.world;

import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.neoforged.neoforge.registries.RegisterEvent;

public final class DynamicOreCountPlacement extends RepeatingPlacement {
    private static final float ORE_VEIN_EXPANSION_WEIGHT = 5.0F;

    private final OreGenerationSettings.Ore ore;

    public DynamicOreCountPlacement(OreGenerationSettings.Ore ore) {
        this.ore = ore;
    }

    public static final MapCodec<DynamicOreCountPlacement> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(ResourceLocation.CODEC.fieldOf("ore").xmap(
                    id -> OreGenerationSettings.Ore.byKey(id.getPath()),
                    value -> ResourceLocation.fromNamespaceAndPath("endbound_ember", value.key()))
                    .forGetter(placement -> placement.ore))
                    .apply(instance, DynamicOreCountPlacement::new));

    private static final PlacementModifierType<DynamicOreCountPlacement> TYPE = () -> CODEC;

    public static void register(RegisterEvent event) {
        event.register(Registries.PLACEMENT_MODIFIER_TYPE,
                ResourceLocation.fromNamespaceAndPath("endbound_ember", "dynamic_ore_count"),
                () -> TYPE);
    }

    @Override
    protected int count(RandomSource random, BlockPos pos) {
        int baseAttempts = Math.max(0, Math.min(64, OreGenerationSettings.attempts(this.ore)));
        // 只限制加权带来的增量，避免普通矿物铺满区块，也让全高度残骸比低层更稀疏。
        int extraLimit = switch (this.ore) {
            case ANCIENT_DEBRIS -> 4;
            case ANCIENT_DEBRIS_SMALL -> 2;
            case GOLD, REDSTONE, LAPIS, DIAMOND, SHALLOW_DIAMOND -> 1;
            default -> 2;
        };
        int weightedAttempts = (int) (baseAttempts * ORE_VEIN_EXPANSION_WEIGHT);
        return Math.min(64, Math.min(weightedAttempts, baseAttempts + extraLimit));
    }

    @Override
    public PlacementModifierType<?> type() {
        return TYPE;
    }
}
