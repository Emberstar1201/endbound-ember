package com.emberstar.endbounember.client;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * 物品栏两侧的耐久读数：
 * 左侧自上而下为头盔、胸甲、主手，右侧自上而下为护腿、靴子、副手。
 * 每行直接渲染物品自身的图标（原版与模组物品都能自动适配），旁边显示读数。
 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class EquipmentDurabilityHud {
    private static final EquipmentSlot[] LEFT_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.MAINHAND
    };
    private static final EquipmentSlot[] RIGHT_SLOTS = {
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET,
            EquipmentSlot.OFFHAND
    };

    /** 每行占用的高度，留 2 像素行距。 */
    private static final int ROW_HEIGHT = 18;
    private static final int ICON_SIZE = 16;
    /** 图标与数字之间的间距。 */
    private static final int ICON_GAP = 2;
    /** 物品栏半宽，用于把两列贴在物品栏左右两侧。 */
    private static final int HOTBAR_HALF_WIDTH = 91;
    /** 两列与物品栏左右边缘之间的间距。 */
    private static final int SIDE_GAP = 4;
    /** 两列与屏幕底部的间距。 */
    private static final int BOTTOM_MARGIN = 2;

    private static final int NORMAL_COLOR = 0xFFF2F2F2;
    private static final int WARN_COLOR = 0xFFFFD24A;
    private static final int DANGER_COLOR = 0xFFFF5555;
    private static final int DANGER_BLINK_COLOR = 0xFF8A2020;
    /** 耐久占比低于该值时数字变黄。 */
    private static final float WARN_RATIO = 0.5F;
    /** 耐久占比低于该值时数字变红。 */
    private static final float DANGER_RATIO = 0.2F;
    /** 耐久占比低于该值时数字闪烁。 */
    private static final float BLINK_RATIO = 0.05F;

    /** 六个槽位各自已触发到哪一级提醒：0 正常，1 低耐久，2 即将损坏。 */
    private static final int[] WARNING_LEVELS = new int[LEFT_SLOTS.length + RIGHT_SLOTS.length];

    private EquipmentDurabilityHud() {
    }

    private static boolean isVisible(Minecraft minecraft) {
        return Config.DURABILITY_HUD_ENABLED.get() && minecraft.player != null
                && !minecraft.options.hideGui && !minecraft.player.isSpectator() && minecraft.screen == null;
    }

    public static int leftOffhandShift() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isVisible(minecraft)) return 0;
        ItemStack mainHand = minecraft.player.getMainHandItem();
        if (mainHand.isEmpty()) return 0;
        // 原版左副手槽的右缘与九格热栏左缘对齐，额外留两像素间隔。
        return SIDE_GAP + ICON_SIZE + ICON_GAP + minecraft.font.width(readoutText(mainHand)) + 2;
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isVisible(minecraft)) return;
        Player player = minecraft.player;

        GuiGraphics graphics = event.getGuiGraphics();
        int centerX = graphics.guiWidth() / 2;
        int top = graphics.guiHeight() - BOTTOM_MARGIN - LEFT_SLOTS.length * ROW_HEIGHT;
        boolean blink = minecraft.gui.getGuiTicks() / 8 % 2 == 0;

        for (int index = 0; index < LEFT_SLOTS.length; index++) {
            int y = top + index * ROW_HEIGHT;
            ItemStack left = player.getItemBySlot(LEFT_SLOTS[index]);
            ItemStack right = player.getItemBySlot(RIGHT_SLOTS[index]);
            updateWarningSound(minecraft, index, left);
            updateWarningSound(minecraft, LEFT_SLOTS.length + index, right);
            drawRow(graphics, minecraft, left, centerX - HOTBAR_HALF_WIDTH - SIDE_GAP, y, true, blink);
            drawRow(graphics, minecraft, right, centerX + HOTBAR_HALF_WIDTH + SIDE_GAP, y, false, blink);
        }
    }

    /** 首次跌破 20% 与 5% 时各播放一次提示音；修好或换物品后静默复位。 */
    private static void updateWarningSound(Minecraft minecraft, int slotIndex, ItemStack stack) {
        int level = warningLevel(stack);
        int previous = WARNING_LEVELS[slotIndex];
        WARNING_LEVELS[slotIndex] = level;
        if (level <= previous) return;
        if (!Config.DURABILITY_HUD_WARNING_SOUND.get()) return;
        float pitch = level >= 2 ? 0.9F : 1.3F;
        minecraft.getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), pitch, 0.5F));
    }

    private static int warningLevel(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) return 0;
        float ratio = (float) (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage();
        if (ratio <= BLINK_RATIO) return 2;
        if (ratio <= DANGER_RATIO) return 1;
        return 0;
    }

    /**
     * 绘制一行读数。空槽跳过，但保留该行位置，避免其余行上下跳动。
     *
     * @param columnEdge 左列取物品栏左边缘外侧，右列取物品栏右边缘外侧
     * @param alignRight 左列整行贴右边缘排布（数字靠内、图标靠外），右列相反
     */
    private static void drawRow(GuiGraphics graphics, Minecraft minecraft, ItemStack stack,
            int columnEdge, int y, boolean alignRight, boolean blink) {
        if (stack.isEmpty()) return;

        String text = readoutText(stack);
        int textWidth = minecraft.font.width(text);
        int iconX = alignRight ? columnEdge - textWidth - ICON_GAP - ICON_SIZE : columnEdge;
        int textX = alignRight ? columnEdge - textWidth : columnEdge + ICON_SIZE + ICON_GAP;

        graphics.renderItem(stack, iconX, y);
        if (text.isEmpty()) return;
        graphics.drawString(minecraft.font, text, textX, y + 4, readoutColor(stack, blink), true);
    }

    /**
     * 读数文本：可损坏物品显示剩余耐久，无限耐久显示 ∞，
     * 普通物品显示堆叠数量（单个物品不显示文本，只保留图标）。
     */
    private static String readoutText(ItemStack stack) {
        if (stack.isDamageableItem()) {
            return Integer.toString(stack.getMaxDamage() - stack.getDamageValue());
        }
        if (stack.has(DataComponents.MAX_DAMAGE)) {
            return "∞";
        }
        return stack.getCount() > 1 ? "×" + stack.getCount() : "";
    }

    private static int readoutColor(ItemStack stack, boolean blink) {
        if (!stack.isDamageableItem()) return NORMAL_COLOR;
        float ratio = (float) (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage();
        if (ratio <= BLINK_RATIO) return blink ? DANGER_BLINK_COLOR : DANGER_COLOR;
        if (ratio <= DANGER_RATIO) return DANGER_COLOR;
        if (ratio <= WARN_RATIO) return WARN_COLOR;
        return NORMAL_COLOR;
    }
}
