package com.emberstar.endbounember.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.emberstar.endbounember.network.EnchantingActionPayload;
import com.emberstar.endbounember.network.EnchantmentPreviewClientCache;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import com.emberstar.endbounember.client.EnchantmentPreviewRenderer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.network.chat.Component;

@Mixin(EnchantmentScreen.class)
public abstract class EnchantmentScreenPreviewMixin extends AbstractContainerScreen<net.minecraft.world.inventory.EnchantmentMenu> {
    @Unique private Button[] endbound$refreshButtons;
    @Unique private Button[] endbound$directionButtons;

    protected EnchantmentScreenPreviewMixin(net.minecraft.world.inventory.EnchantmentMenu menu,
            net.minecraft.world.entity.player.Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void endbound$addEnchantingControls(CallbackInfo ci) {
        EnchantmentScreen screen = (EnchantmentScreen) (Object) this;
        int left = ((AbstractContainerScreen<?>) screen).getGuiLeft();
        int top = ((AbstractContainerScreen<?>) screen).getGuiTop();
        if (!com.emberstar.endbounember.Config.BETTER_LUCK_ENCHANTMENT.get()) return;
        endbound$addControls(screen, left, top);
    }

    private void endbound$addControls(EnchantmentScreen screen, int left, int top) {
        endbound$refreshButtons = new Button[3];
        endbound$directionButtons = new Button[3];
        for (int row = 0; row < 3; row++) {
            final int selectedRow = row;
            int y = top + 14 + row * 19;
            Button refresh = Button.builder(Component.literal("↻"), button ->
                    EnchantingActionPayload.send(screen.getMenu().containerId,
                            EnchantmentPreviewClientCache.revisionFor(screen.getMenu().containerId), selectedRow,
                            EnchantingActionPayload.REFRESH))
                    .bounds(left + 184, y, 16, 16).build();
            endbound$refreshButtons[row] = refresh;
            endbound$addRenderableWidget(screen, refresh);
            Button select = Button.builder(Component.literal(">"), button ->
                    EnchantingActionPayload.send(screen.getMenu().containerId,
                            EnchantmentPreviewClientCache.revisionFor(screen.getMenu().containerId), selectedRow,
                            EnchantingActionPayload.CHANGE_DIRECTION))
                    .bounds(left + 201, y, 16, 16).build();
            endbound$directionButtons[row] = select;
            endbound$addRenderableWidget(screen, select);
        }
    }

    private void endbound$addRenderableWidget(EnchantmentScreen screen, Button button) {
        this.addRenderableWidget(button);
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("HEAD"))
    private void endbound$updateEnchantingControls(GuiGraphics graphics, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        if (endbound$refreshButtons == null || endbound$directionButtons == null) return;
        EnchantmentScreen screen = (EnchantmentScreen) (Object) this;
        int containerId = screen.getMenu().containerId;
        long revision = EnchantmentPreviewClientCache.revisionFor(containerId);
        for (int row = 0; row < 3; row++) {
            int remaining = EnchantmentPreviewClientCache.remainingFor(containerId, row);
            Button refresh = endbound$refreshButtons[row];
            if (refresh != null) {
                refresh.active = revision >= 0 && remaining != 0;
                Component tooltip = remaining < 0
                        ? Component.translatable("gui.endbound_ember.enchant.refresh.unlimited")
                        : Component.translatable("gui.endbound_ember.enchant.refresh", remaining);
                refresh.setTooltip(net.minecraft.client.gui.components.Tooltip.create(tooltip));
            }
            Button direction = endbound$directionButtons[row];
            if (direction != null) {
                int selected = EnchantmentPreviewClientCache.directionFor(containerId, row);
                direction.active = revision >= 0;
                direction.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.translatable("gui.endbound_ember.enchant.direction." + selected)));
            }
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void endbound$sendVersionedEnchant(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        EnchantmentScreen screen = (EnchantmentScreen) (Object) this;
        int left = ((AbstractContainerScreen<?>) screen).getGuiLeft();
        int top = ((AbstractContainerScreen<?>) screen).getGuiTop();
        if (button != 0 || !com.emberstar.endbounember.Config.BETTER_LUCK_ENCHANTMENT.get()) return;
        int x = (int) mouseX - left;
        int y = (int) mouseY - top;
        if (x >= 184 && x < 218 && y >= 14 && y < 14 + 3 * 19
                && (y - 14) % 19 < 16) return;
        if (x < 60 || x >= 184 || y < 14 || y >= 14 + 3 * 19) return;
        int row = (y - 14) / 19;
        if (EnchantmentPreviewClientCache.revisionFor(screen.getMenu().containerId) < 0) return;
        EnchantingActionPayload.send(screen.getMenu().containerId,
                EnchantmentPreviewClientCache.revisionFor(screen.getMenu().containerId), row,
                EnchantingActionPayload.ENCHANT);
        cir.setReturnValue(true);
    }
    @ModifyArgs(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderComponentTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;II)V"
            )
    )
    private void endbound$previewTooltip(Args args, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        List<Component> vanillaLines = args.get(1);
        args.set(1, EnchantmentPreviewRenderer.tooltipLines(
                (EnchantmentScreen) (Object) this, vanillaLines, mouseX, mouseY));
    }
}
