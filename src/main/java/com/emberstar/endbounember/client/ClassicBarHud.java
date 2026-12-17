package com.emberstar.endbounember.client;

import java.util.Locale;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** 参考 Classic Bars（tfarecnim，发布页声明为 MIT）实现的 NeoForge HUD；署名、许可及元数据差异见 THIRD-PARTY-NOTICES.md。 */
@EventBusSubscriber(modid = EndboundEmber.MODID, value = Dist.CLIENT)
public final class ClassicBarHud {
    private static final int BAR_WIDTH = 70;
    private static final int ROW_HEIGHT = 11;
    private static final int HEALTH_COLOR = 0xFFE34A4A;
    private static final int FOOD_COLOR = 0xFFB34D00;
    private static final int FOOD_SATURATION_COLOR = 0xFFFFCC00;
    private static final int HUNGER_FOOD_COLOR = 0xFF249016;
    private static final int HUNGER_SATURATION_COLOR = 0xFF87BC00;
    private static final ResourceLocation NOURISHMENT_ID = ResourceLocation.fromNamespaceAndPath("farmersdelight", "nourishment");
    private static final ResourceKey<MobEffect> NOURISHMENT_EFFECT = ResourceKey.create(Registries.MOB_EFFECT, NOURISHMENT_ID);
    private static final int AIR_COLOR = 0xFF42BCE8;
    private static final int MOUNT_COLOR = 0xFFD9805B;
    private static final int[] ARMOR_COLORS = {0xFFB8CBD2, 0xFF69BAD6, 0xFF8179DE, 0xFFDC87D5};
    private static final int ARMOR_TOUGHNESS_COLOR = 0xFF6DD6E8;
    private static final int[] ABSORPTION_COLORS = {0xFFF4D448, 0xFFFFA943, 0xFFF17D63, 0xFFD78CDE};

    private ClassicBarHud() {
    }

    @SubscribeEvent
    public static void registerLayers(RegisterGuiLayersEvent event) {
        wrap(event, VanillaGuiLayers.PLAYER_HEALTH, (graphics, delta) -> renderHealth(graphics));
        wrap(event, VanillaGuiLayers.ARMOR_LEVEL, (graphics, delta) -> renderArmor(graphics));
        wrap(event, VanillaGuiLayers.FOOD_LEVEL, (graphics, delta) -> renderFood(graphics, delta.getGameTimeDeltaPartialTick(false)));
        wrap(event, VanillaGuiLayers.VEHICLE_HEALTH, (graphics, delta) -> renderMount(graphics));
        wrap(event, VanillaGuiLayers.AIR_LEVEL, (graphics, delta) -> renderAir(graphics));
    }

    private static void wrap(RegisterGuiLayersEvent event, ResourceLocation id, LayeredDraw.Layer replacement) {
        event.wrapLayer(id, original -> (graphics, delta) -> {
            if (!Config.CLASSIC_BAR_ENABLED.get()) {
                original.render(graphics, delta);
            } else {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft.player != null && minecraft.level != null && minecraft.gameMode != null
                        && !minecraft.options.hideGui
                        && minecraft.getCameraEntity() instanceof Player player && !player.isSpectator()) {
                    replacement.render(graphics, delta);
                }
            }
        });
    }

    @SubscribeEvent
    public static void hideNourishmentOverlay(RenderGuiLayerEvent.Pre event) {
        // 农夫乐事的金鸡腿是独立图层；只在自定义状态条启用时拦截它。
        if (NOURISHMENT_ID.equals(event.getName()) && Config.CLASSIC_BAR_ENABLED.get()) {
            event.setCanceled(true);
        }
    }

    private static boolean hasNourishment(Player player) {
        Holder<MobEffect> nourishment = BuiltInRegistries.MOB_EFFECT.getHolder(NOURISHMENT_EFFECT).orElse(null);
        return nourishment != null && player.hasEffect(nourishment);
    }

    private static Player cameraPlayer() {
        return (Player) Minecraft.getInstance().getCameraEntity();
    }

    private static int yOffset(GuiGraphics graphics) {
        return Math.min(Config.CLASSIC_BAR_Y_OFFSET.get(), Math.max(0, graphics.guiHeight() - 39 - 3 * ROW_HEIGHT));
    }

    private static void renderHealth(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.gameMode.canHurtPlayer()) return;
        Player player = cameraPlayer();
        int color = HEALTH_COLOR;
        String heart = "";
        if (player.hasEffect(MobEffects.POISON)) {
            color = 0xFF7DA53B;
            heart = "poisoned_";
        } else if (player.hasEffect(MobEffects.WITHER)) {
            color = 0xFF807783;
            heart = "withered_";
        } else if (player.isFullyFrozen()) {
            color = 0xFF74CEED;
            heart = "frozen_";
        }
        minecraft.gui.leftHeight += yOffset(graphics);
        int x = graphics.guiWidth() / 2 - 91;
        int y = graphics.guiHeight() - minecraft.gui.leftHeight;
        drawBar(graphics, x, y, heartSprite(player, heart), player.getHealth(), player.getMaxHealth(), color, null,
                amount(player.getHealth()) + "/" + amount(player.getMaxHealth()));
        minecraft.gui.leftHeight += ROW_HEIGHT;
        if (player.getAbsorptionAmount() > 0.0F) {
            drawBar(graphics, x, graphics.guiHeight() - minecraft.gui.leftHeight, heartSprite(player, "absorbing_"),
                    player.getAbsorptionAmount(), 20.0F, ABSORPTION_COLORS[0], ABSORPTION_COLORS,
                    amount(player.getAbsorptionAmount()));
            minecraft.gui.leftHeight += ROW_HEIGHT;
        }
    }

    private static void renderArmor(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.gameMode.canHurtPlayer()) return;
        LivingEntity entity = cameraPlayer();
        int armor = entity.getArmorValue();
        double toughness = entity.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS);
        if (armor > 0 || toughness > 0.0D) {
            int x = graphics.guiWidth() / 2 - 91;
            int y = graphics.guiHeight() - minecraft.gui.leftHeight;
            drawBar(graphics, x, y, sprite("armor_full"), armor, 20.0F, ARMOR_COLORS[0], ARMOR_COLORS,
                    Integer.toString(armor));
            if (toughness > 0.0D) {
                drawBar(graphics, x, y, sprite("armor_full"), (float) toughness, 20.0F,
                        ARMOR_TOUGHNESS_COLOR, null, null);
            }
            minecraft.gui.leftHeight += ROW_HEIGHT;
        }
    }

    private static void renderFood(GuiGraphics graphics, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.gameMode.canHurtPlayer()) return;
        Player player = cameraPlayer();
        boolean hungry = player.hasEffect(MobEffects.HUNGER);
        int x = graphics.guiWidth() / 2 + 10;
        int y;
        minecraft.gui.rightHeight += yOffset(graphics);
        y = graphics.guiHeight() - minecraft.gui.rightHeight;
        int food = FoodStatsClient.foodLevel(player);
        float saturation = Mth.clamp(FoodStatsClient.saturation(player), 0.0F, food);
        int foodColor = hungry ? HUNGER_FOOD_COLOR : FOOD_COLOR;
        int saturationColor = hungry ? HUNGER_SATURATION_COLOR : FOOD_SATURATION_COLOR;
        // 滋养用整条金色表示，实际饥饿值和饱和度仍按原值显示。
        boolean nourished = hasNourishment(player);
        if (nourished) {
            drawBar(graphics, x, y, null, 20.0F, 20.0F, FOOD_SATURATION_COLOR, null, null);
        } else {
            drawBar(graphics, x, y, sprite(hungry ? "food_full_hunger" : "food_full"), food, 20.0F,
                    foodColor, null, null);
        }

        ItemStack held = player.getMainHandItem();
        FoodProperties heldFood = held.getFoodProperties(player);
        int previewFood = food;
        float previewSaturation = saturation;
        if (heldFood != null) {
            previewFood = Mth.clamp(food + heldFood.nutrition(), 0, 20);
            previewSaturation = Mth.clamp(saturation + heldFood.saturation(), 0.0F, previewFood);
        }
        boolean hasPreview = previewFood > food || previewSaturation > saturation;
        float flashAlpha = hasPreview
                ? (float) (Math.sin((minecraft.level.getGameTime() + partialTick) / 20.0 * 3.0) / 2.0 + 0.5)
                : 0.0F;
        // 金色已经覆盖整条状态条，不再叠加饱和度或进食预览的颜色。
        if (!nourished) {
            if (saturation > 0.0F) {
                drawFoodFill(graphics, x, y, 0.0F, saturation, saturationColor, 1.0F);
            }
            if (hasPreview && previewFood > food) {
                drawFoodFill(graphics, x, y, food, previewFood, foodColor, flashAlpha);
            }
            if (previewSaturation > saturation) {
                drawFoodFill(graphics, x, y, saturation, previewSaturation, saturationColor, flashAlpha);
            }
        }
        if (Config.CLASSIC_BAR_SHOW_VALUES.get()) {
            String current = amount(food) + "/" + amount(saturation);
            String recovery = hasPreview
                    ? " +" + (previewFood - food) + "/+" + amount(previewSaturation - saturation)
                    : "";
            drawFoodText(graphics, x, y, current, recovery, flashAlpha);
        }
        minecraft.gui.rightHeight += ROW_HEIGHT;
    }

    private static void renderMount(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(cameraPlayer().getVehicle() instanceof LivingEntity mount) || !mount.showVehicleHealth()) return;
        if (!minecraft.gameMode.canHurtPlayer()) minecraft.gui.rightHeight += yOffset(graphics);
        drawBar(graphics, graphics.guiWidth() / 2 + 10, graphics.guiHeight() - minecraft.gui.rightHeight,
                sprite("heart/vehicle_full"), mount.getHealth(), mount.getMaxHealth(), MOUNT_COLOR, null,
                amount(mount.getHealth()) + "/" + amount(mount.getMaxHealth()));
        minecraft.gui.rightHeight += ROW_HEIGHT;
    }

    private static void renderAir(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.gameMode.canHurtPlayer()) return;
        Player player = cameraPlayer();
        int maximum = player.getMaxAirSupply();
        int air = Math.max(0, Math.min(player.getAirSupply(), maximum));
        if (player.isEyeInFluid(FluidTags.WATER) || air < maximum) {
            drawBar(graphics, graphics.guiWidth() / 2 + 10, graphics.guiHeight() - minecraft.gui.rightHeight,
                    sprite(air == 0 ? "air_bursting" : "air"), air, maximum, AIR_COLOR, null,
                    air + "/" + maximum);
            minecraft.gui.rightHeight += ROW_HEIGHT;
        }
    }

    private static ResourceLocation sprite(String path) {
        return ResourceLocation.withDefaultNamespace("hud/" + path);
    }

    private static ResourceLocation heartSprite(Player player, String prefix) {
        return sprite("heart/" + prefix + (player.level().getLevelData().isHardcore() ? "hardcore_full" : "full"));
    }

    private static String amount(float value) {
        return String.format(Locale.ROOT, value == Math.floor(value) ? "%.0f" : "%.1f", value);
    }

    private static void drawFoodFill(GuiGraphics graphics, int x, int y, float start, float end, int color,
            float alpha) {
        int innerWidth = BAR_WIDTH - 2;
        int left = Mth.ceil(innerWidth * Mth.clamp(start / 20.0F, 0.0F, 1.0F));
        int right = Mth.ceil(innerWidth * Mth.clamp(end / 20.0F, 0.0F, 1.0F));
        if (right <= left) return;
        int barX = x + 11;
        int fillColor = withAlpha(color, alpha);
        graphics.fill(barX + 1 + left, y + 1, barX + 1 + right, y + 8, fillColor);
        graphics.fill(barX + 1 + left, y + 1, barX + 1 + right, y + 2, withAlpha(0xFFFFFFFF, alpha * 0.31F));
    }

    private static int withAlpha(int color, float alpha) {
        return (Mth.clamp(Math.round(alpha * 255.0F), 0, 255) << 24) | (color & 0x00FFFFFF);
    }

    private static void drawFoodText(GuiGraphics graphics, int x, int y, String current, String recovery,
            float pulse) {
        if (current.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        int currentWidth = minecraft.font.width(current);
        int recoveryWidth = recovery.isEmpty() ? 0 : minecraft.font.width(recovery);
        int totalWidth = currentWidth + recoveryWidth;
        float scale = Math.min(1.0F, (BAR_WIDTH - 6.0F) / Math.max(1, totalWidth));
        float startX = x + 11 + (BAR_WIDTH - totalWidth * scale) / 2.0F;
        float baselineY = y + (9 - minecraft.font.lineHeight * scale) / 2.0F;
        graphics.pose().pushPose();
        graphics.pose().translate(startX, baselineY, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(minecraft.font, current, 0, 0, 0xFFFFFFFF, true);
        if (!recovery.isEmpty()) {
            graphics.drawString(minecraft.font, recovery, currentWidth, 0, withAlpha(0xFFFFFFFF, pulse), true);
        }
        graphics.pose().popPose();
    }

    private static void drawBar(GuiGraphics graphics, int x, int y, ResourceLocation icon, float value,
            float maximum, int color, int[] stackColors, String text) {
        int barX = x + 11;
        int innerWidth = BAR_WIDTH - 2;
        graphics.fill(barX, y, barX + BAR_WIDTH, y + 9, 0xFF151515);
        graphics.fill(barX + 1, y + 1, barX + BAR_WIDTH - 1, y + 8, 0xFF383838);
        float ratio = maximum > 0.0F ? Mth.clamp(value / maximum, 0.0F, 1.0F) : 0.0F;
        if (stackColors != null && value > 0.0F) {
            int stack = Math.max(0, Mth.ceil(value / 20.0F) - 1);
            color = stackColors[stack % stackColors.length];
            if (stack > 0) {
                graphics.fill(barX + 1, y + 1, barX + BAR_WIDTH - 1, y + 8,
                        stackColors[(stack - 1) % stackColors.length]);
            }
            float remainder = value % 20.0F;
            ratio = remainder == 0.0F ? 1.0F : remainder / 20.0F;
        }
        int filled = Mth.ceil(innerWidth * ratio);
        if (filled > 0) {
            graphics.fill(barX + 1, y + 1, barX + 1 + filled, y + 8, color);
            graphics.fill(barX + 1, y + 1, barX + 1 + filled, y + 2, 0x50FFFFFF);
        }
        if (icon != null) graphics.blitSprite(icon, x, y, 9, 9);
        if (text != null && Config.CLASSIC_BAR_SHOW_VALUES.get()) {
            Minecraft minecraft = Minecraft.getInstance();
            int textWidth = minecraft.font.width(text);
            float scale = Math.min(1.0F, (innerWidth - 2.0F) / Math.max(1, textWidth));
            graphics.pose().pushPose();
            graphics.pose().translate(barX + BAR_WIDTH / 2.0F, y + (9 - minecraft.font.lineHeight * scale) / 2.0F, 0);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawString(minecraft.font, text, -textWidth / 2, 0, 0xFFFFFFFF, true);
            graphics.pose().popPose();
        }
    }
}
