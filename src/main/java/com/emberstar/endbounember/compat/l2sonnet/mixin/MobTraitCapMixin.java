package com.emberstar.endbounember.compat.l2sonnet.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.emberstar.endbounember.compat.l2sonnet.CompanionTraitDisplayHolder;
import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

@Mixin(targets = "dev.xkmc.l2hostility.content.capability.mob.MobTraitCap", remap = false)
abstract class MobTraitCapMixin implements CompanionTraitDisplayHolder {
    /** 仅客户端写入：少女背包符号提供的词条展示行。 */
    @Unique private List<Component> companion$displayTraits = List.of();

    @Override
    public void companion$setDisplay(List<Component> lines) {
        companion$displayTraits = List.copyOf(lines);
    }

    @Override
    public List<Component> companion$getDisplay() {
        return companion$displayTraits;
    }

    /** 把装备词条按上游同样的「每行至多三个」格式追加到名称牌与 Jade 文本。 */
    @ModifyReturnValue(method = "getTitle", at = @At("RETURN"))
    private List<Component> companion$displayTitle(List<Component> original, boolean showLevel, boolean showTrait) {
        if (!showTrait || companion$displayTraits.isEmpty()) return original;
        List<Component> result = new ArrayList<>(original);
        MutableComponent temp = null;
        int count = 0;
        for (Component comp : companion$displayTraits) {
            if (temp == null) {
                temp = Component.empty().append(comp);
                count = 1;
            } else {
                temp.append(Component.literal(" / ").withStyle(ChatFormatting.WHITE)).append(comp);
                count++;
                if (count >= 3) {
                    result.add(temp);
                    count = 0;
                    temp = null;
                }
            }
        }
        if (count > 0) result.add(temp);
        return result;
    }
    @Shadow public int lv;
    @Shadow public boolean noDrop;

    @ModifyArg(method = "copyFrom", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/logic/MobDifficultyCollector;noTrait(I)Ldev/xkmc/l2hostility/content/logic/MobDifficultyCollector;"))
    private int companion$splitDecay(int level, @Local(argsOnly = true, ordinal = 1) LivingEntity child) {
        if (!L2SonnetHooks.applySplitDecay(child)) return level;
        noDrop = true;
        lv = level / 2;
        return lv;
    }

    @Inject(method = "setTrait", at = @At("HEAD"), cancellable = true)
    private void companion$captureDerived(@Coerce Object trait, int rank, CallbackInfo ci) {
        if (L2SonnetHooks.captureDerived(this, trait, rank)) ci.cancel();
    }

    // 手动创建的附件不能绕过原有随机刷怪准入；独立装备 tick 不依赖原生初始化阶段。
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;isInitialized()Z", ordinal = 0))
    private boolean companion$skipRandomInit(@Coerce Object cap, Operation<Boolean> original,
            @Local(argsOnly = true) LivingEntity mob) {
        return L2SonnetHooks.skipRandomInit(mob) || original.call(cap);
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;hasTrait(Ldev/xkmc/l2hostility/content/traits/base/MobTrait;)Z"))
    private void companion$tickTraits(LivingEntity mob, CallbackInfo ci) {
        L2SonnetHooks.tickEquipment(mob, this);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;hasTrait(Ldev/xkmc/l2hostility/content/traits/base/MobTrait;)Z"))
    private boolean companion$masterRank(@Coerce Object cap, @Coerce Object trait, Operation<Boolean> original,
            @Local(argsOnly = true) LivingEntity mob) {
        return L2SonnetHooks.companionMaster(mob) ? L2SonnetHooks.executionRank(mob, cap, trait) > 0
                : original.call(cap, trait);
    }

    // 只拦截复制到新实体的继承回调，不触碰父实体的真实等级和词条。
    @WrapOperation(method = "copyFrom", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;inherited(Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;ILdev/xkmc/l2hostility/content/logic/InheritContext;)I"))
    private int sonnet$inherit(@Coerce Object trait, @Coerce Object cap, int rank, @Coerce Object context,
            Operation<Integer> original, @Local(argsOnly = true, ordinal = 1) LivingEntity child) {
        return L2SonnetHooks.active(child, trait) ? original.call(trait, cap, rank, context) : 0;
    }

    @Inject(method = "copyFrom", at = @At("RETURN"))
    private void sonnet$copiedLevel(CallbackInfo ci, @Local(argsOnly = true, ordinal = 1) LivingEntity child) {
        lv = L2SonnetHooks.effectiveLevel(child, lv);
    }

    @WrapWithCondition(method = "clearPending", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;initialize(Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private boolean sonnet$initialize(@Coerce Object trait, LivingEntity entity, int rank) {
        if (rank <= 0) return true;
        return !L2SonnetHooks.suppressNativeAttributes(entity, trait) && L2SonnetHooks.active(entity, trait);
    }

    @WrapWithCondition(method = "clearPending", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;postInit(Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private boolean sonnet$postPending(@Coerce Object trait, LivingEntity entity, int rank) {
        return L2SonnetHooks.active(entity, trait);
    }

    @WrapWithCondition(method = "lambda$tick$2", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;postInit(Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private static boolean sonnet$postInit(@Coerce Object trait, LivingEntity entity, int rank) {
        return L2SonnetHooks.active(entity, trait);
    }

    @WrapWithCondition(method = "lambda$tick$3", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/traits/base/MobTrait;tick(Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private static boolean sonnet$tick(@Coerce Object trait, LivingEntity entity, int rank) {
        return L2SonnetHooks.active(entity, trait);
    }

    @WrapOperation(method = "tick(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MasterData;tick(Ldev/xkmc/l2hostility/content/capability/mob/MobTraitCap;Lnet/minecraft/world/entity/Mob;)Z"))
    private boolean sonnet$masterTick(@Coerce Object data, @Coerce Object cap, Mob master, Operation<Boolean> original) {
        return !L2SonnetHooks.masterSuppressed(master) && original.call(data, cap, master);
    }

    @WrapOperation(method = "tick(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At(value = "INVOKE", target = "Ldev/xkmc/l2hostility/content/capability/mob/MinionData;tick(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean sonnet$minionTick(@Coerce Object data, LivingEntity entity, Operation<Boolean> original) {
        return L2SonnetHooks.minionLinkActive(data, entity) && original.call(data, entity);
    }
}
