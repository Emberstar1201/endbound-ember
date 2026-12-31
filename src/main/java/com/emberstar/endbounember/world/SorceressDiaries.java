package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import com.google.gson.Gson;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class SorceressDiaries {
    private static final String DIARY_TAG = "EndboundSorceressDiary";
    private static final String KEY = "book.endbound_ember.sorceress_diary.";
    private static final int CONTENT_REVISION = 4;
    public record Entry(String id, int legacy, int pages, List<String> structures, String title) {}
    private static final Map<String, Entry> ENTRIES = new HashMap<>();
    private static final Map<String, Entry> STRUCTURES = new HashMap<>();
    private static final Map<Integer, Entry> LEGACY = new HashMap<>();

    static {
        try (var reader = new InputStreamReader(SorceressDiaries.class.getResourceAsStream(
                "/assets/endbound_ember/sorceress_diaries.json"), StandardCharsets.UTF_8)) {
            for (Entry entry : new Gson().fromJson(reader, Entry[].class)) {
                ENTRIES.put(entry.id(), entry);
                if (entry.legacy() > 0) LEGACY.put(entry.legacy(), entry);
                for (String structure : entry.structures()) STRUCTURES.put(structure, entry);
            }
        } catch (java.io.IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private SorceressDiaries() {}

    public static Entry forStructure(String structure) { return STRUCTURES.get(structure); }
    public static Entry entry(String id) { return ENTRIES.get(id); }
    public static Entry legacy(int id) { return LEGACY.get(id); }
    /** 供测试指令遍历篇目；按 id 排序保证每次补收集顺序稳定。 */
    public static java.util.List<Entry> all() {
        return ENTRIES.values().stream().sorted(java.util.Comparator.comparing(Entry::id)).toList();
    }
    public static int size() { return ENTRIES.size(); }
    public static Component title(String id) { return Component.translatable(KEY + "title." + id); }

    public static ItemStack createDiary(net.minecraft.world.level.Level level, int id) {
        return createDiary(LEGACY.get(id));
    }

    public static ItemStack createDiary(Entry entry) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag data = new CompoundTag();
        data.putBoolean(DIARY_TAG, true);
        data.putString("DiaryKey", entry.id());
        book.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        applyContent(book, entry);
        return book;
    }

    private static void applyContent(ItemStack book, Entry entry) {
        List<Filterable<Component>> pages = new ArrayList<>(entry.pages());
        for (int page = 1; page <= entry.pages(); page++) {
            pages.add(Filterable.passThrough(Component.translatable(KEY + entry.id() + "." + page)));
        }
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough(entry.title()), "星荧", 0, pages, false));
        book.set(DataComponents.ITEM_NAME, title(entry.id()));
        CustomData.update(DataComponents.CUSTOM_DATA, book, tag -> {
            tag.putString("DiaryKey", entry.id());
            tag.putInt("DiaryRevision", CONTENT_REVISION);
        });
    }

    private static void collect(ServerPlayer player, ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.getBoolean(DIARY_TAG)) return;
        Entry entry = tag.contains("DiaryKey") ? ENTRIES.get(tag.getString("DiaryKey")) : LEGACY.get(tag.getInt("DiaryId"));
        if (entry == null) return;
        // 旧书无法追溯最初生成的遗迹，只迁移其已知篇目，绝不猜测来源。
        if (tag.getInt("DiaryRevision") != CONTENT_REVISION || !stack.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
            applyContent(stack, entry);
        }
        SorceressDialogue.recordDiary(player, entry.id());
    }

    private static void scanInventory(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) collect(player, inventory.getItem(slot));
        collect(player, player.containerMenu.getCarried());
    }

    public static void unlock(ServerPlayer player, String id) {
        award(player, "witch_diaries/root");
        award(player, "witch_diaries/" + id);
    }

    private static void award(ServerPlayer player, String path) {
        var advancement = player.getServer().getAdvancements().get(EndboundEmber.id(path));
        if (advancement == null) return;
        var progress = player.getAdvancements().getOrStartProgress(advancement);
        for (String criterion : progress.getRemainingCriteria()) player.getAdvancements().award(advancement, criterion);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SorceressDialogue.syncDiaries(player);
            scanInventory(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) scanInventory(player);
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer() instanceof ServerPlayer player) scanInventory(player);
    }
}
