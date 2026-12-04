package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.LifeHaloPetMemory;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTombstoneEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.InitDataComponent;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.items.ItemStackHandler;

/** 仅由生命琼露后台在确认女仆模组存在后加载，通用后台不引用任何女仆事件签名。 */
public final class LifeHaloMaidCompat {
    private LifeHaloMaidCompat() {
    }

    public static void register() {
        try {
            Class.forName("com.github.tartaricacid.touhoulittlemaid.api.event.MaidTombstoneEvent",
                    false, LifeHaloMaidCompat.class.getClassLoader());
        } catch (ClassNotFoundException exception) {
            EndboundEmber.LOGGER.warn("Touhou Little Maid does not provide MaidTombstoneEvent; "
                    + "life halo maid resurrection is disabled to preserve resurrection films.");
            return;
        }
        NeoForge.EVENT_BUS.register(TombstoneEvents.class);
    }

    public static boolean isMaid(LivingEntity entity) {
        return entity instanceof EntityMaid;
    }

    public static boolean clearStoredItems(LivingEntity entity) {
        if (!(entity instanceof EntityMaid maid)) return false;
        CompoundTag tag = maid.saveWithoutId(new CompoundTag());
        // 只加载未入世界的副本；保留各栏大小，清普通、饰品、隐藏副手、任务栏。
        for (String key : new String[] {EntityMaid.MAID_INVENTORY_TAG, EntityMaid.MAID_BAUBLE_INVENTORY_TAG,
                EntityMaid.MAID_HIDE_INVENTORY_TAG, EntityMaid.MAID_TASK_INVENTORY_TAG}) {
            tag.getCompound(key).put("Items", new ListTag());
        }
        // 背包本体、熔炉内容、储罐和扩展背包数据已进墓碑，不在新身体上复制。
        tag.putString(EntityMaid.MAID_BACKPACK_TYPE, BackpackManager.getEmptyBackpack().getId().toString());
        tag.put("MaidBackpackData", new CompoundTag());
        maid.load(tag);
        if (ModList.get().isLoaded("curios")) CuriosInventory.clear(maid);
        return true;
    }

    private static final class CuriosInventory {
        private static void clear(LivingEntity entity) {
            top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(entity).ifPresent(inventory -> {
                for (var handler : inventory.getCurios().values()) {
                    var stacks = handler.getStacks();
                    var cosmetics = handler.getCosmeticStacks();
                    for (int slot = 0; slot < stacks.getSlots(); slot++) stacks.setStackInSlot(slot, ItemStack.EMPTY);
                    for (int slot = 0; slot < cosmetics.getSlots(); slot++) cosmetics.setStackInSlot(slot, ItemStack.EMPTY);
                }
            });
        }
    }

    public static void resetDeathState(LivingEntity entity) {
        if (entity instanceof EntityMaid maid) maid.setEntityInvulnerable(false);
    }

    // 独立隔离新版事件签名，旧版女仆加载通用兼容方法时不会解析缺失的事件类。
    public static final class TombstoneEvents {
        private TombstoneEvents() {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public static void onTombstone(MaidTombstoneEvent event) {
            if (event.isCanceled()) return;
            ItemStackHandler items = event.getTombstone().getItems();
            java.util.List<Integer> matchingFilms = new java.util.ArrayList<>();
            for (int slot = 0; slot < items.getSlots(); slot++) {
                ItemStack stack = items.getStackInSlot(slot);
                if (!(stack.getItem() instanceof ItemFilm)) continue;
                CustomData data = stack.get(InitDataComponent.MAID_INFO);
                if (data == null) continue;
                CompoundTag maidTag = data.copyTag();
                // 只删除此次死亡女仆的复活胶片；包内其他女仆的胶片与所有装备照常保留。
                if (maidTag.hasUUID("UUID") && maidTag.getUUID("UUID").equals(event.getMaid().getUUID())) {
                    matchingFilms.add(slot);
                }
            }
            // 胶片元数据被其他模组改写而无法精确识别时，保留原死亡渠道，拒绝额外复活。
            if (matchingFilms.isEmpty() || !LifeHaloPetMemory.recordMaidTombstone(event.getMaid())) return;
            for (int slot : matchingFilms) items.setStackInSlot(slot, ItemStack.EMPTY);
        }
    }
}
