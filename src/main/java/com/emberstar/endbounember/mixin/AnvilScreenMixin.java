package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.Config;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.world.entity.player.Abilities;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(AnvilScreen.class)
public abstract class AnvilScreenMixin {
    @Redirect(
            method = "renderLabels",
            slice = @Slice(
                    from = @At(value = "CONSTANT", args = "intValue=40"),
                    to = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/inventory/AnvilScreen;TOO_EXPENSIVE_TEXT:Lnet/minecraft/network/chat/Component;")),
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Abilities;instabuild:Z", opcode = Opcodes.GETFIELD),
            require = 1,
            allow = 1)
    private boolean endboundEmber$removeTooExpensiveLabel(Abilities abilities) {
        return abilities.instabuild || Config.ANVIL_MECHANICS_ENABLED.get();
    }
}
