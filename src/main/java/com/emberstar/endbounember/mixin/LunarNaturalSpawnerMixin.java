package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.world.lunar.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(NaturalSpawner.class)
public class LunarNaturalSpawnerMixin {
    @WrapMethod(method = "spawnForChunk")
    private static void endboundEmber$spawnScope(ServerLevel level, LevelChunk chunk, NaturalSpawner.SpawnState state,
            boolean friendly, boolean hostile, boolean persistent, Operation<Void> original) {
        double previous = LunarSpawnContext.MULTIPLIER.get();
        LunarSpawnContext.MULTIPLIER.set(LunarEvents.current(level).monsterCapMultiplier());
        try { original.call(level, chunk, state, friendly, hostile, persistent); }
        finally { LunarSpawnContext.MULTIPLIER.set(previous); }
    }
}
