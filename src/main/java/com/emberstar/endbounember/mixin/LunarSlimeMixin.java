package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.world.lunar.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Slime.class)
public class LunarSlimeMixin {
    @Inject(method = "checkSlimeSpawnRules", at = @At("RETURN"), cancellable = true)
    private static void endboundEmber$superSlimes(EntityType<Slime> type, LevelAccessor level, MobSpawnType reason,
            BlockPos pos, RandomSource random, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() || reason != MobSpawnType.NATURAL || !(level instanceof ServerLevel server)
                || LunarEvents.current(server) != LunarEventType.SUPER || level.getDifficulty() == Difficulty.PEACEFUL) return;
        if (pos.getY() >= server.getSeaLevel() - 13 && server.canSeeSky(pos)
                && random.nextFloat() < 0.5F && level.getMaxLocalRawBrightness(pos) <= random.nextInt(8)
                && Mob.checkMobSpawnRules(type, level, reason, pos, random)) cir.setReturnValue(true);
    }
}
