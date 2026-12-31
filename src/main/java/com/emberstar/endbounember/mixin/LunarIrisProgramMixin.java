package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.client.ComplementaryLunarBridge;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Optional;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.programs.ProgramSource", remap = false)
public class LunarIrisProgramMixin {
    @Shadow @Final private String name;
    @ModifyReturnValue(method = "getFragmentSource", at = @At("RETURN"), remap = false)
    private Optional<String> endboundEmber$proceduralMoon(Optional<String> source) {
        return source.map(value -> ComplementaryLunarBridge.patch(name, value));
    }
}
