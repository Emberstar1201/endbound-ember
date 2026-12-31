package com.emberstar.endbounember.compat.ysm;

import com.emberstar.endbounember.EndboundEmber;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.neoforged.fml.ModList;

/** Read-only, fail-closed access to the optional client's loaded model registry. */
public final class YsmBlessingModel {
    private static long nextCheck;
    private static Optional<Selection> cached = Optional.empty();
    private static boolean failed;
    private static boolean reportedMissing;
    private static Selection reportedSelection;
    private static Set<?> loadedIds = Set.of();

    private YsmBlessingModel() {}

    public record Selection(String id, String texture, String name) {}

    /** Prefer the locally installed original, including its author's outfit controls. */
    public static Optional<Selection> find(String displayName, String texture) {
        if (failed || !YsmAdapter.isLoaded()) return Optional.empty();
        long now = System.nanoTime();
        if (now < nextCheck) return cached;
        nextCheck = now + 1_000_000_000L;
        cached = Optional.empty();
        if (!ModList.get().getModContainerById(YsmSymbols.MOD_ID).orElseThrow()
                .getModInfo().getVersion().toString().startsWith(YsmSymbols.VERIFIED_VERSION)) return cached;
        try {
            Class<?> registry = Class.forName(YsmSymbols.CLIENT_MODELS);
            Map<?, ?> models = (Map<?, ?>) registry.getMethod(YsmSymbols.CLIENT_MODEL_TABLE).invoke(null);
            loadedIds = Set.copyOf(models.keySet());
            cached = selectLoaded(models, displayName, texture);
            Selection best = cached.orElse(null);
            if (best != null && !best.equals(reportedSelection)) {
                reportedSelection = best;
                EndboundEmber.LOGGER.info("Xingying YSM ready: name={}, id={}, texture={}", best.name, best.id, best.texture);
            } else if (best == null && !models.isEmpty() && !reportedMissing) {
                reportedMissing = true;
                EndboundEmber.LOGGER.warn("No loaded Xingying YSM model found among {} models; keeping Gecko model", models.size());
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            failed = true;
            loadedIds = Set.of();
            EndboundEmber.LOGGER.warn("Optional Xingying YSM model lookup unavailable; keeping Gecko model", exception);
        }
        return cached;
    }

    public static boolean isAvailable(String id) {
        return loadedIds.contains(id);
    }

    /** Resolve only loaded assets; accepts a registry snapshot without requiring the YSM native library. */
    public static Optional<Selection> selectLoaded(Map<?, ?> models, String displayName, String texture)
            throws ReflectiveOperationException {
        Selection best = null;
        for (var entry : models.entrySet()) {
            Object info = entry.getValue();
            Object descriptor = call(info, YsmSymbols.MODEL_DESCRIPTOR);
            Object metadata = call(descriptor, YsmSymbols.MODEL_PRIMARY);
            String name = (String) call(metadata, YsmSymbols.MODEL_PRIMARY);
            if (!isXingying(name, displayName)) continue;
            Object player = call(info, YsmSymbols.MODEL_PRIMARY);
            if (call(player, YsmSymbols.MODEL_PRIMARY) == null) continue;
            if (!(call(player, YsmSymbols.MODEL_TEXTURES) instanceof Map<?, ?> textures)) continue;
            String defaultTexture = (String) call(player, YsmSymbols.MODEL_DEFAULT_TEXTURE);
            String selectedTexture = textures.containsKey(defaultTexture) ? defaultTexture : texture;
            if (!textures.containsKey(selectedTexture) || textures.get(selectedTexture) == null) continue;
            Selection candidate = new Selection((String) entry.getKey(), selectedTexture, name);
            if (best == null || preference(candidate, displayName).compareTo(preference(best, displayName)) < 0) best = candidate;
        }
        return Optional.ofNullable(best);
    }

    public static boolean isXingying(String name, String displayName) {
        return name != null && (displayName.equals(name) || "星荧".equals(name.replaceAll("§[0-9a-fk-orA-FK-OR]", "").trim()));
    }

    private static String preference(Selection selection, String displayName) {
        return (displayName.equals(selection.name) ? "1" : "0") + selection.name + selection.id;
    }

    private static Object call(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }
}
