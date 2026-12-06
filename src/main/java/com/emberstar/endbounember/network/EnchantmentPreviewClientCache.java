package com.emberstar.endbounember.network;

import java.util.List;

/**
 * 客户端缓存最近一次附魔台预览结果。
 * <p>只有容器 id 与当前打开的附魔台一致时才会被界面使用，避免残留旧数据。</p>
 */
public final class EnchantmentPreviewClientCache {
    private static volatile int containerId = -1;
    private static volatile List<List<EnchantmentPreviewPayload.Entry>> rows = List.of();
    private static volatile long revision = -1L;
    private static volatile List<Integer> directions = List.of(0, 0, 0);
    private static volatile List<Integer> refreshRemaining = List.of(0, 0, 0);

    private EnchantmentPreviewClientCache() {
    }

    public static void accept(EnchantmentPreviewPayload payload) {
        if (payload.containerId() == containerId && payload.revision() < revision
                && payload.revision() >= 0) return;
        containerId = payload.containerId();
        revision = payload.revision();
        rows = payload.rows();
        directions = payload.directions();
        refreshRemaining = payload.refreshRemaining();
    }

    public static long revisionFor(int targetContainerId) {
        return containerId == targetContainerId ? revision : -1L;
    }

    public static int directionFor(int targetContainerId, int row) {
        return containerId == targetContainerId && row >= 0 && row < 3 ? directions.get(row) : 0;
    }

    public static int remainingFor(int targetContainerId, int row) {
        return containerId == targetContainerId && row >= 0 && row < 3 ? refreshRemaining.get(row) : 0;
    }

    /** 当前容器的三档预览；容器 id 不匹配时返回空列表 */
    public static List<List<EnchantmentPreviewPayload.Entry>> rowsFor(int targetContainerId) {
        return containerId == targetContainerId ? rows : List.of();
    }
}
