package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.world.ZombieGirlCampEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.rootplacers.MangroveRootPlacer;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ConfiguredFeature.class)
abstract class CampTreeFeatureMixin {
    @Shadow public abstract Feature<?> feature();

    @Shadow public abstract net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration config();

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void endboundEmber$protectCampFloor(WorldGenLevel level, ChunkGenerator generator, RandomSource random,
                                               BlockPos origin, CallbackInfoReturnable<Boolean> cir) {
        Feature<?> feature = feature();
        if (feature == Feature.TREE) {
            TreeConfiguration tree = (TreeConfiguration) config();
            int buffer = tree.rootPlacer.orElse(null) instanceof MangroveRootPlacer
                    ? MangroveRootPlacer.ROOT_WIDTH_LIMIT + 1 : 0;
            if (ZombieGirlCampEvents.blocksTreePlacement(level, origin, buffer, buffer)) cir.setReturnValue(false);

        } else if (feature == Feature.ROOT_SYSTEM && ZombieGirlCampEvents.blocksTreePlacement(level, origin, 2, 100)) {
            // 原版繁茂洞穴杜鹃根系可向上寻找树位；根土也会写入起点周围两格。
            cir.setReturnValue(false);
        }
    }
}
