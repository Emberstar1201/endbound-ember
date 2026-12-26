package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.EndboundEmber;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.InitDataComponent;
import com.github.tartaricacid.touhoulittlemaid.init.InitItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** 仅在女仆模组存在且服务端确认领取资格后加载。 */
public final class SorceressSoulCharm {
    public static final String MODEL_ID = "endbound_ember:xingying";

    private SorceressSoulCharm() {}

    public static ItemStack create(ServerPlayer player) {
        EntityMaid maid = new EntityMaid(player.serverLevel());
        maid.setTame(true, true);
        maid.setOwnerUUID(player.getUUID());
        maid.setModelId(MODEL_ID);
        maid.setIsYsmModel(false);
        maid.setCustomName(Component.translatable("entity.endbound_ember.emberstar_sorceress"));
        maid.setPersistenceRequired();
        // 魂符中的女仆自带星尘光环饰品，放入饰品舱首个槽位并随女仆 NBT 一同保存。
        maid.getMaidBauble().setStackInSlot(0, new ItemStack(EndboundEmber.STARDUST_WITCH_HALO.get()));
        // 使用女仆自身的序列化，保留任务、背包等默认字段；不把临时实体加入世界。
        CompoundTag data = new CompoundTag();
        maid.saveWithoutId(data);
        data.remove("UUID");
        ItemStack charm = new ItemStack(InitItems.SMART_SLAB_HAS_MAID.get());
        charm.set(InitDataComponent.MAID_INFO.get(), CustomData.of(data));
        charm.set(DataComponents.CUSTOM_NAME, Component.translatable("item.endbound_ember.xingying_soul_charm"));
        return charm;
    }
}
