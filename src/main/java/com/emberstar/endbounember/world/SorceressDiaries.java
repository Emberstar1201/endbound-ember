package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class SorceressDiaries {
    private static final String DIARY_TAG = "EndboundSorceressDiary";
    private static final String DIARY_ID = "DiaryId";
    private static final String KEY = "book.endbound_ember.sorceress_diary.";
    /** 每篇日记的页数。页数与书名都走翻译键，已有存档里的旧书会按当前文本重建。 */
    private static final int DIARY_PAGE_COUNT = 6;
    /** 检查玩家背包里旧日记的间隔（刻）。只在页数或书名不符时重建，避免反复改动物品。 */
    private static final int REFRESH_INTERVAL_TICKS = 200;
    private static final List<String> VANILLA_CHEST_TABLES = List.of(
            "abandoned_mineshaft", "ancient_city", "bastion_bridge", "bastion_hoglin_stable",
            "bastion_other", "bastion_treasure", "buried_treasure", "desert_pyramid",
            "end_city_treasure", "igloo_chest", "jungle_temple", "nether_bridge",
            "pillager_outpost", "ruined_portal", "shipwreck_map", "shipwreck_supply",
            "shipwreck_treasure", "simple_dungeon", "stronghold_corridor", "stronghold_crossing",
            "stronghold_library", "underwater_ruin_big", "underwater_ruin_small", "woodland_mansion"
    );

    private SorceressDiaries() {}

    public static int diaryIdForLootTable(ResourceLocation table) {
        if (!table.getNamespace().equals("minecraft")) return 0;
        String path = table.getPath();
        if (!path.startsWith("chests/")) return 0;
        int index = VANILLA_CHEST_TABLES.indexOf(path.substring("chests/".length()));
        if (index < 0) return 0;
        return 2 + index % 11;
    }

    public static ItemStack createDiary(net.minecraft.world.level.Level level, int id) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag data = new CompoundTag();
        data.putBoolean(DIARY_TAG, true);
        data.putInt(DIARY_ID, id);
        book.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        applyContent(book, id);
        return book;
    }

    /**
     * 书面标题只能是固定字符串，服务端解析翻译键时按默认语言取值，会让中文书名变成英文；
     * 因此额外写入可翻译的物品名，名字才能跟随客户端语言。内页本身已是翻译键。
     */
    private static void applyContent(ItemStack book, int id) {
        List<Filterable<Component>> pages = new ArrayList<>(DIARY_PAGE_COUNT);
        for (int page = 1; page <= DIARY_PAGE_COUNT; page++) {
            pages.add(Filterable.passThrough(Component.translatable(KEY + id + "." + page)));
        }
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough(Component.translatable(KEY + "title." + id).getString()),
                "星荧", 0, pages, false));
        book.set(DataComponents.ITEM_NAME, Component.translatable(KEY + "title." + id));
    }

    /** 已有存档里的日记页数或书名与当前版本不符时重建内容，玩家不必重新找书。 */
    private static void refreshIfOutdated(ItemStack stack) {
        if (!stack.has(DataComponents.CUSTOM_DATA)) return;
        CompoundTag tag = stack.get(DataComponents.CUSTOM_DATA).copyTag();
        if (!tag.getBoolean(DIARY_TAG)) return;
        int id = tag.getInt(DIARY_ID);
        if (id < 1 || id > 12) return;
        WrittenBookContent content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (content != null && content.pages().size() == DIARY_PAGE_COUNT
                && stack.has(DataComponents.ITEM_NAME)) {
            return;
        }
        applyContent(stack, id);
    }

    private static void refreshInventory(Player player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            refreshIfOutdated(inventory.getItem(slot));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % REFRESH_INTERVAL_TICKS != 0) return;
        refreshInventory(player);
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getOriginalStack();
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.getBoolean(DIARY_TAG)) return;
        SorceressDialogue.recordDiary(player, tag.getInt(DIARY_ID));
        // 宝箱里的日记只带标记，拾取后立刻补上正文与可翻译书名。
        refreshInventory(player);
    }
}
