package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.Config;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(Villager.class)
public abstract class VillagerRestockMixin {
    /** 开启更好的村民交易时，把 shouldRestock 里的补货检查间隔从原版 12000 tick 缩短为 6000 tick，其余逻辑保持原版。 */
    @ModifyConstant(method = "shouldRestock", constant = @Constant(longValue = 12000L))
    private long endboundEmber$restockDelay(long original) {
        return Config.BETTER_VILLAGER_TRADING.get() ? 6000L : original;
    }
}
