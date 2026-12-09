package com.emberstar.endbounember.compat;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.emberstar.endbounember.compat.l2sonnet.L2SonnetSupport;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** 主世界存档中的全服规则，由逻辑服务端线程访问。 */
public final class IlluminationSonnetRules extends SavedData {
    public static final int MAX_CAP = 100_000;
    private static final String NAME = "endbound_ember_illumination_sonnet";

    private final MinecraftServer server;
    private final Set<ResourceLocation> suppressed = new HashSet<>();
    private final Set<ResourceLocation> readOnlySuppressed = Collections.unmodifiableSet(suppressed);
    private int cap = -1;
    private long revision;

    private IlluminationSonnetRules(MinecraftServer server) {
        this.server = server;
    }

    public static boolean supported() {
        return L2SonnetSupport.enabled();
    }

    public static IlluminationSonnetRules get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(
                () -> new IlluminationSonnetRules(server), (tag, provider) -> load(server, tag), null), NAME);
    }

    public static Map<ResourceLocation, String> listTraits() {
        if (!supported()) return Map.of();
        Map<ResourceLocation, String> result = new TreeMap<>();
        var registry = L2SonnetHooks.traits();
        for (ResourceLocation id : registry.keySet()) {
            result.put(id, L2SonnetHooks.descriptionId(registry.get(id)));
        }
        return Collections.unmodifiableMap(result);
    }

    public int cap() {
        return cap;
    }

    public Set<ResourceLocation> suppressed() {
        return readOnlySuppressed;
    }

    public long revision() {
        return revision;
    }

    public void update(ResourceLocation trait, boolean suppress, int cap) {
        if (!supported()) throw new IllegalStateException("当前 L2Hostility 版本不支持十四行诗规则");
        if (cap < -1 || cap > MAX_CAP) throw new IllegalArgumentException("等级上限必须为 -1 或 0 至 " + MAX_CAP);
        if (trait != null && !L2SonnetHooks.traits().containsKey(trait)) throw new IllegalArgumentException("未知词条：" + trait);
        boolean changed = trait != null && (suppress ? suppressed.add(trait) : suppressed.remove(trait));
        if (!changed && this.cap == cap) return;
        this.cap = cap;
        revision++;
        setDirty();
        L2SonnetHooks.refreshLoaded(server);
    }

    private static IlluminationSonnetRules load(MinecraftServer server, CompoundTag tag) {
        IlluminationSonnetRules data = new IlluminationSonnetRules(server);
        if (tag.contains("Cap", Tag.TAG_INT)) data.cap = Math.clamp(tag.getInt("Cap"), -1, MAX_CAP);
        data.revision = tag.getLong("Revision");
        ListTag list = tag.getList("Suppressed", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
            if (id != null) data.suppressed.add(id);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        suppressed.stream().sorted().forEach(id -> list.add(StringTag.valueOf(id.toString())));
        tag.put("Suppressed", list);
        tag.putInt("Cap", cap);
        tag.putLong("Revision", revision);
        return tag;
    }
}
