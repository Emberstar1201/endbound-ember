package com.emberstar.endbounember.item;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.enchantment.DawnEnchantment;
import com.emberstar.endbounember.network.EnchantmentChoiceBagPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;

public final class EnchantmentChoiceBagItem extends Item {
    public static final int BOOK_COUNT = 4;

    public EnchantmentChoiceBagItem(Properties properties) {
        super(properties);
    }

    public static boolean isAllowed(ResourceLocation id) {
        return id.getNamespace().equals(EndboundEmber.MODID);
    }

    public static int maxLevel(ResourceLocation id, Enchantment enchantment) {
        return id.equals(DawnEnchantment.KEY.location()) ? 1 : enchantment.getMaxLevel();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) EnchantmentChoiceBagPayload.open(serverPlayer, hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
