package com.emberstar.endbounember.mixin;

import com.emberstar.endbounember.entity.ZombieGirl;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

/** Carry On 可选适配：保留其原生搬运流程，只补充少女的分类和归属规则。 */
@Pseudo
@Mixin(targets = "tschipp.carryon.common.carry.PickupHandler", remap = false)
public abstract class CarryOnPickupHandlerMixin {
    @Inject(
            method = "tryPickupEntity(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/Entity;Ljava/util/function/Function;)Z",
            at = @At("HEAD"), cancellable = true)
    private static void endboundEmber$checkGirlOwner(ServerPlayer player, Entity entity,
                                                    Function<Entity, Boolean> pickupCallback,
                                                    CallbackInfoReturnable<Boolean> cir) {
        // 少女并非 TamableAnimal，Carry On 原有的归属检查无法覆盖她们；已驯服时仅允许主人搬运。
        if (entity instanceof ZombieGirl girl && girl.isTamed() && !girl.isOwnedBy(player)) {
            cir.setReturnValue(false);
        }
    }

    @Redirect(
            method = "tryPickupEntity(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/Entity;Ljava/util/function/Function;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityType;getCategory()Lnet/minecraft/world/entity/MobCategory;"))
    private static MobCategory endboundEmber$allowGirlPickup(EntityType<?> type, ServerPlayer player,
                                                           Entity entity, Function<Entity, Boolean> pickupCallback) {
        // 仅在 Carry On 的敌对分类判断中将三类少女视为友好生物，不修改实体注册分类。
        // 搬运按键、空手、距离、体型、黑白名单和事件回调仍全部由 Carry On 原流程处理。
        return entity instanceof ZombieGirl ? MobCategory.CREATURE : type.getCategory();
    }
}
