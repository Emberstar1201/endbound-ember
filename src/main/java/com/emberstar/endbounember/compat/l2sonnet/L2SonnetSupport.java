package com.emberstar.endbounember.compat.l2sonnet;

import net.neoforged.fml.loading.LoadingModList;

/** 与规则 API 共享的精确版本门控，不加载任何游戏或外部模组类。 */
public final class L2SonnetSupport {
    private static final String MOD_ID = "l2hostility";
    private static final String SUPPORTED_VERSION = "3.0.18";
    private static boolean enabled;

    private L2SonnetSupport() {}

    public static boolean enableFromModMetadata() {
        // Mixin 准备阶段 ModList 尚未创建，但 FML 已完成模组发现和版本解析。
        var list = LoadingModList.get();
        enabled = list != null && list.getMods().stream().anyMatch(mod ->
                MOD_ID.equals(mod.getModId()) && SUPPORTED_VERSION.equals(mod.getVersion().toString()));
        return enabled;
    }

    public static boolean enabled() {
        return enabled;
    }
}
