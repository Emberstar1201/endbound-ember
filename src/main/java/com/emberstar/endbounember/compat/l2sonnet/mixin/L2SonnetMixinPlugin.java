package com.emberstar.endbounember.compat.l2sonnet.mixin;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetSupport;

public final class L2SonnetMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
        L2SonnetSupport.enableFromModMetadata();
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return L2SonnetSupport.enabled();
    }

    @Override
    public String getRefMapperConfig() { return null; }

    @Override
    public List<String> getMixins() {
        // 无依赖或版本不匹配时不向 Mixin 提交任何外部目标。
        return L2SonnetSupport.enabled() ? List.of("TraitManagerMixin", "MobTraitMixin", "MobTraitCapMixin",
                "LHAttackListenerMixin", "MobEventsMixin", "KillerAuraTraitMixin", "UndyingTraitMixin",
                "AttributeTraitMixin", "SplitTraitMixin", "ArenaTraitMixin", "NativeRewardCapMixin") : List.of();
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
