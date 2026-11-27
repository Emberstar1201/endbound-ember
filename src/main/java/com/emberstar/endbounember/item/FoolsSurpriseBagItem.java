package com.emberstar.endbounember.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 愚者的惊喜袋：右键使用，先告诉玩家可能开出的奖励，再从加权池里随机抽取。
 * 下界合金升级模板和盔甲纹饰模板权重明显高于其他物品。
 */
public final class FoolsSurpriseBagItem extends Item {

    /** 奖励池总权重，按比例选择。 */
    private static final int TOTAL_WEIGHT = 100;

    /**
     * 奖励池：每项是一个 WeightedEntry。Supply 接受 Level，便于附魔书等需要 registry 的奖励构造。
     */
    private static final List<WeightedEntry> POOL = List.of(
            // —— 稀有：下界合金升级模板 —— 权重 25（概率 25%）
            new WeightedEntry(25, FoolsSurpriseBagItem::netheriteUpgrade),
            // —— 稀有：盔甲纹饰模板（18 种随机抽一个）—— 权重 15（概率 15%）
            new WeightedEntry(15, FoolsSurpriseBagItem::randomArmorTrim),

            // —— 史诗：金苹果 —— 权重 14
            new WeightedEntry(6, level -> new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2)),
            new WeightedEntry(8, level -> new ItemStack(Items.GOLDEN_APPLE, 4)),

            // —— 稀有：附魔书（随机，使用 level 的 registryAccess）—— 权重 5
            new WeightedEntry(5, FoolsSurpriseBagItem::randomEnchantedBook),

            // —— 稀有：钻石 / 下界合金碎片 —— 权重 11
            new WeightedEntry(6, level -> new ItemStack(Items.DIAMOND, 2)),
            new WeightedEntry(5, level -> new ItemStack(Items.NETHERITE_SCRAP, 1)),

            // —— 良好：铁 / 金 / 经验瓶 —— 权重 26
            new WeightedEntry(10, level -> new ItemStack(Items.IRON_INGOT, 4)),
            new WeightedEntry(6, level -> new ItemStack(Items.GOLD_INGOT, 2)),
            new WeightedEntry(10, level -> new ItemStack(Items.EXPERIENCE_BOTTLE, 4)),

            // —— 普通：面包 / 木棍 —— 权重 10
            new WeightedEntry(8, level -> new ItemStack(Items.BREAD, 6)),
            new WeightedEntry(2, level -> new ItemStack(Items.STICK, 8))
    );

    public FoolsSurpriseBagItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            player.displayClientMessage(
                    Component.translatable("item.endbound_ember.fools_surprise_bag.teaser")
                            .withStyle(ChatFormatting.GOLD),
                    true);
            return InteractionResultHolder.sidedSuccess(stack, false);
        }

        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResultHolder.pass(stack);

        serverPlayer.sendSystemMessage(
                Component.translatable("item.endbound_ember.fools_surprise_bag.hint_line1")
                        .withStyle(ChatFormatting.YELLOW));
        serverPlayer.sendSystemMessage(
                Component.translatable("item.endbound_ember.fools_surprise_bag.hint_line2")
                        .withStyle(ChatFormatting.AQUA));
        serverPlayer.sendSystemMessage(
                Component.translatable("item.endbound_ember.fools_surprise_bag.hint_line3")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));

        ItemStack reward = drawReward(level, level.random.nextInt(TOTAL_WEIGHT));

        if (!serverPlayer.getInventory().add(reward)) {
            serverPlayer.drop(reward, false);
        }
        stack.shrink(1);

        serverPlayer.sendSystemMessage(
                Component.translatable("item.endbound_ember.fools_surprise_bag.reveal",
                        reward.getHoverName()).withStyle(ChatFormatting.GREEN));

        ServerLevel sLevel = serverPlayer.serverLevel();
        sLevel.playSound(null, serverPlayer.blockPosition(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.2F);
        sLevel.sendParticles(
                net.minecraft.core.particles.ParticleTypes.FIREWORK,
                serverPlayer.getX(), serverPlayer.getY() + 0.6D, serverPlayer.getZ(),
                20, 0.4D, 0.4D, 0.4D, 0.05D);

        return InteractionResultHolder.sidedSuccess(stack, true);
    }

    private static ItemStack drawReward(Level level, int roll) {
        int cumulative = 0;
        for (WeightedEntry entry : POOL) {
            cumulative += entry.weight;
            if (roll < cumulative) return entry.supply.apply(level);
        }
        return netheriteUpgrade(level);
    }

    // ——————————— 奖励构造 ———————————

    private static ItemStack netheriteUpgrade(Level level) {
        return new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1);
    }

    /**
     * 遍历物品注册表，筛出所有 SmithingTemplateItem（盔甲纹饰 18 种），
     * 排除下界合金升级模板，随机挑一个。
     */
    private static ItemStack randomArmorTrim(Level level) {
        List<ItemStack> trims = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item != Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE
                    && item instanceof net.minecraft.world.item.SmithingTemplateItem) {
                trims.add(new ItemStack(item, 1));
            }
        }
        if (trims.isEmpty()) return netheriteUpgrade(level);
        int idx = (int) (System.nanoTime() % trims.size());
        return trims.get(idx);
    }

    /**
     * 一本随机附魔书：保护 IV / 锋利 V / 效率 V / 耐久 III / 经验修补 I 随机。
     * 使用 level 的 registryAccess 查找附魔，然后用 ItemStack.enchant 设置。
     */
    private static ItemStack randomEnchantedBook(Level level) {
        record EnchBook(ResourceKey<Enchantment> key, int level) {}
        List<EnchBook> candidates = List.of(
                new EnchBook(Enchantments.PROTECTION, 4),
                new EnchBook(Enchantments.SHARPNESS, 5),
                new EnchBook(Enchantments.EFFICIENCY, 5),
                new EnchBook(Enchantments.UNBREAKING, 3),
                new EnchBook(Enchantments.MENDING, 1)
        );
        EnchBook pick = candidates.get((int) (System.nanoTime() % candidates.size()));

        var lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var holder = lookup.getOrThrow(pick.key);

        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.enchant(holder, pick.level);
        return book;
    }

    // ——————————— 内部类 ———————————

    private static final class WeightedEntry {
        final int weight;
        final Function<Level, ItemStack> supply;

        WeightedEntry(int weight, Function<Level, ItemStack> supply) {
            this.weight = weight;
            this.supply = supply;
        }
    }
}
