package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.block.LightingBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class LevelChunkLightMixin {
    @Shadow
    @Final
    Level level;

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void endbound$checkCollisionChange(BlockPos pos, BlockState state, boolean isMoving, CallbackInfoReturnable<BlockState> cir) {
        BlockState old = cir.getReturnValue();
        if (level.isClientSide || old == null) {
            return;
        }
        LevelChunk chunk = (LevelChunk) (Object) this;
        BlockState current = chunk.getBlockState(pos);
        if (old != current && !LightEngine.hasDifferentLightProperties(chunk, pos, old, current)
                && (LightingBlocks.rangeBonus(old) != LightingBlocks.rangeBonus(current)
                || old.getCollisionShape(chunk, pos).isEmpty() != current.getCollisionShape(chunk, pos).isEmpty())) {
            level.getLightEngine().checkBlock(pos);
        }
    }
}
