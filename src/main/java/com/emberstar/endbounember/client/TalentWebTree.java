package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.item.TalentWeb;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 天赋网完整布局：坐标沿用参考图相对中心的像素偏移，绘制时按屏幕尺寸等比缩放。 */
final class TalentWebTree {
    static final String TEXT = "gui.endbound_ember.talent_web.";

    record Node(int index, int x, int y, String id, ItemStack icon, Holder<MobEffect> effect) {
        Component title() {
            return Component.translatable(TEXT + id + ".title");
        }

        Component description() {
            return Component.translatable(TEXT + id + ".description");
        }
    }

    private static final Node[] NODES = new Node[TalentWeb.NODE_COUNT];

    static {
        // 坐标按第五人格人格网的径向对称布局取整：中心、四条主轴、对角内圈与末端节点。
        item(0, 0, -397, "combat_apex", Items.NETHERITE_SWORD);
        item(1, 0, -293, "combat_blade", Items.DIAMOND_SWORD);
        item(2, 114, -347, "combat_bow", Items.BOW);
        item(3, -114, -347, "combat_guard", Items.SHIELD);
        item(4, -232, -320, "combat_riposte", Items.TRIDENT);
        item(5, 232, -320, "combat_volley", Items.CROSSBOW);
        item(6, 0, -195, "combat_edge", Items.IRON_SWORD);
        item(7, 322, -229, "survival_regen", Items.GOLDEN_APPLE);
        effect(8, -322, -229, "exploration_night", MobEffects.NIGHT_VISION);
        item(9, 115, -215, "combat_rush", Items.IRON_AXE);
        item(10, -115, -215, "combat_skyfall", Items.MACE);
        item(11, 0, -97, "combat", Items.WOODEN_SWORD);
        item(12, 349, -107, "survival_tonic", Items.HONEY_BOTTLE);
        item(13, -349, -107, "exploration_track", Items.COMPASS);
        item(14, 215, -115, "survival_full", Items.BREAD);
        item(15, -215, -115, "exploration_sight", Items.SPYGLASS);
        item(16, 293, 0, "survival_bulwark", Items.NETHERITE_CHESTPLATE);
        item(17, 397, 0, "survival_undying", Items.TOTEM_OF_UNDYING);
        item(18, -195, 0, "exploration_step", Items.LEATHER_BOOTS);
        item(19, 195, 0, "survival_shelter", Items.IRON_CHESTPLATE);
        item(20, -293, 0, "exploration_dash", Items.DIAMOND_BOOTS);
        item(21, 0, 0, "core", EndboundEmber.VOID_EMBERSTAR.get());
        effect(22, -397, 0, "exploration_end", MobEffects.MOVEMENT_SPEED);
        effect(23, -97, 0, "exploration", MobEffects.MOVEMENT_SPEED);
        item(24, 97, 0, "survival", Items.CAMPFIRE);
        item(25, 215, 115, "survival_warmth", Items.GLOWSTONE_DUST);
        item(26, -215, 115, "exploration_stealth", Items.SHORT_GRASS);
        item(27, 349, 107, "survival_antidote", Items.MILK_BUCKET);
        item(28, -349, 107, "exploration_path", Items.ENDER_PEARL);
        item(29, 0, 97, "gathering", Items.WOODEN_PICKAXE);
        item(30, -115, 215, "gathering_wood", Items.STONE_AXE);
        item(31, 115, 215, "gathering_fish", Items.FISHING_ROD);
        item(32, 322, 229, "survival_armor", Items.IRON_BOOTS);
        item(33, -322, 229, "exploration_scout", Items.RECOVERY_COMPASS);
        item(34, 0, 195, "gathering_deep", Items.STONE_PICKAXE);
        item(35, -232, 320, "gathering_forest", Items.OAK_SAPLING);
        item(36, 114, 347, "gathering_treasure", Items.EMERALD);
        item(37, -114, 347, "gathering_farm", Items.WHEAT);
        item(38, 0, 293, "gathering_rich", Items.IRON_PICKAXE);
        item(39, 0, 397, "gathering_core", Items.NETHERITE_PICKAXE);
        item(40, 232, 320, "gathering_bounty", Items.GOLD_INGOT);
    }

    private TalentWebTree() {
    }

    private static void item(int index, int x, int y, String id, Item item) {
        NODES[index] = new Node(index, x, y, id, new ItemStack(item), null);
    }

    private static void effect(int index, int x, int y, String id, Holder<MobEffect> effect) {
        NODES[index] = new Node(index, x, y, id, ItemStack.EMPTY, effect);
    }

    static Node[] nodes() {
        return NODES;
    }

    static Node node(int index) {
        return NODES[index];
    }

    static int[][] edges() {
        return TalentWeb.EDGES;
    }
}
