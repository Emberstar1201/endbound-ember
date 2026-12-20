package com.emberstar.endbounember.client;

import com.emberstar.endbounember.entity.HumanGirl;
import com.emberstar.endbounember.entity.ZombieGirl;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** 文本对话界面。回复写入客户端原版聊天栏并保存到本地记忆，不触发 TTS。 */
public final class AiDialogueScreen extends Screen {
    // 输入框发送后立即关闭；等待状态按少女记录，防止重开界面导致同一段记忆被并发写入。
    private static final Set<UUID> PENDING = new HashSet<>();
    private final int entityId;
    private EditBox input;
    // 已打开的客户端 tick 数，用于丢弃界面刚打开时的残留字符输入。
    private int tickCounter;

    public AiDialogueScreen(int entityId) {
        super(Component.translatable("gui.endbound_ember.ai.dialogue"));
        this.entityId = entityId;
    }

    @Override
    protected void init() {
        String draft = input == null ? "" : input.getValue();
        input = new EditBox(font, 4, height - 14, width - 8, 12, title);
        input.setMaxLength(1000);
        input.setBordered(false);
        input.setCanLoseFocus(false);
        input.setValue(draft);
        if (minecraft.level != null && minecraft.level.getEntity(entityId) instanceof ZombieGirl girl) {
            input.setHint(Component.translatable("gui.endbound_ember.ai.input_hint", girl.getDisplayName()));
        }
        addRenderableWidget(input);
        setInitialFocus(input);
    }

    @Override
    public void tick() {
        tickCounter++;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        // 与车万女仆 AIChatScreen 相同：打开后的前 5 个客户端 tick（约 250ms）不接收字符。
        // 这段时间会覆盖两类不稳定窗口：一是打开聊天界面的按键本身产生的残留字符回调；
        // 二是 IMBlocker 在 EditBox 获得焦点后关联新输入法上下文、并等待约 60ms 冷却才切换中英文状态，
        // 过早敲下的拼音会随机以英文字母落入输入框或被输入法吞掉，表现为中文输入“开盲盒”。
        if (tickCounter < 5) {
            return false;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    protected void insertText(String text, boolean overwrite) {
        // 与车万女仆一致：把界面的文本插入（例如 Shift 点击聊天文本）统一写进输入框。
        if (input == null) {
            return;
        }
        if (overwrite) {
            input.setValue(text);
        } else {
            input.insertText(text);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            send();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void send() {
        if (input.getValue().isBlank()) return;
        ZombieGirl girl = minecraft.level != null && minecraft.level.getEntity(entityId) instanceof ZombieGirl value ? value : null;
        if (girl == null || !girl.isAlive() || minecraft.player == null
                || !girl.isOwnedBy(minecraft.player) || minecraft.player.distanceToSqr(girl) > 36.0D) {
            ChatFeedback.error(Component.translatable("gui.endbound_ember.ai.target_lost"));
            return;
        }
        String girlName = girl.getName().getString();
        var girlId = girl.getUUID();
        if (PENDING.contains(girlId)) {
            ChatFeedback.waiting(girlName);
            return;
        }
        String message = input.getValue().trim();
        var config = AiConfigurationStore.get();
        String key = girl instanceof HumanGirl ? "survivor_girl"
                : girl.getType().toString().contains("drowned") ? "drowned_girl" : "zombie_girl";
        var persona = AiConfigurationStore.persona(girlId, key);
        String background = AiConfigurationStore.backgroundFor(girl.diaryVariant());
        CompletableFuture<String> request;
        try {
            // 仅向 AI 服务发送正文，不经过原版聊天发送逻辑，避免将私聊广播给其他玩家。
            request = AiServiceClient.generate(config.text, persona,
                    girlName, girl.getAffection(), background, AiConfigurationStore.memory(girlId), message);
        } catch (IllegalArgumentException exception) {
            // 地址或请求头配置无效时保留草稿，也不能把少女永久标记为等待中。
            ChatFeedback.error(Component.translatable("gui.endbound_ember.ai.failed"));
            return;
        }
        PENDING.add(girlId);
        var connection = minecraft.getConnection();
        ChatFeedback.waiting(girlName);
        onClose();
        request.thenAccept(result -> minecraft.execute(() -> {
            PENDING.remove(girlId);
            // 请求跨界面继续执行，但退出存档或换服后不把旧会话回复写到新会话里。
            if (minecraft.getConnection() != connection) return;
            if (result.isBlank()) {
                ChatFeedback.error(Component.translatable("gui.endbound_ember.ai.failed"));
                return;
            }
            AiConfigurationStore.add(girlId, message, result);
            ChatFeedback.reply(girlName, result);
        }));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 1.21.1 的默认 Screen 背景包含模糊；此处不调用它，只渲染透明输入框。
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        // 释放输入焦点：避免关闭界面后输入法仍绑定在已消失的 EditBox 上，导致游戏中按键失效。
        input.setCanLoseFocus(true);
        clearFocus();
        super.removed();
    }
}
