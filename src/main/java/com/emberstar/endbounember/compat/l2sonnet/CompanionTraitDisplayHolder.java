package com.emberstar.endbounember.compat.l2sonnet;

import java.util.List;

import net.minecraft.network.chat.Component;

/** 由 {@code MobTraitCapMixin} 在客户端词条数据上实现的展示附加数据。 */
public interface CompanionTraitDisplayHolder {
    void companion$setDisplay(List<Component> lines);

    List<Component> companion$getDisplay();
}
