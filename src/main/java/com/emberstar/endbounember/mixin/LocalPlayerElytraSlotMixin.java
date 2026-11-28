package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.compat.ElytraSlotUtil;
import com.emberstar.endbounember.network.ElytraFlightPayload;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在原版检查胸甲鞘翅的同一时刻，为饰品鞘翅执行客户端起飞预测。 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerElytraSlotMixin {
    @Inject(
            method = "aiStep",
            at = @At(value = "INVOKE_ASSIGN",
                    target = "net/minecraft/client/player/LocalPlayer.getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private void endboundEmber$startCurioElytraFlight(CallbackInfo ci) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (!ElytraSlotUtil.canStartFallFlying(player)) {
            return;
        }

        // 本地立即起飞以避免等待网络往返造成操作迟滞；随后通知服务端执行相同校验。
        // 若服务端不接受此次起飞，其状态同步会纠正客户端，因此客户端没有最终授权权。
        player.startFallFlying();
        PacketDistributor.sendToServer(new ElytraFlightPayload());
    }
}
