package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.EmberStarSorceress;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 私人聊天问答；所有状态变更只在服务端主线程执行。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class SorceressDialogue {
    private static final String KEY = "endbound_ember.sorceress.dialogue.";
    private static final int[][] TENDENCIES = {{0, 1, 2}, {1, 2, 0}, {2, 0, 1}, {1, 0, 2}, {2, 1, 0}};
    private SorceressDialogue() {}

    private static final class Progress {
        final List<Integer> answers = new ArrayList<>();
        int hints;
        int ending = -1;
        boolean claimed;
        long reunionNotBefore;
        UUID token = UUID.randomUUID();
        UUID entity;
    }

    public static final class DialogueData extends SavedData {
        private final Map<UUID, Progress> players = new HashMap<>();
        public static DialogueData get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(DialogueData::new, DialogueData::load, null),
                    "endbound_ember_sorceress_dialogue");
        }
        private static DialogueData load(CompoundTag tag, HolderLookup.Provider provider) {
            DialogueData data = new DialogueData();
            ListTag list = tag.getList("Players", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                if (!entry.hasUUID("Id")) continue;
                Progress p = new Progress();
                for (int answer : entry.getIntArray("Answers")) {
                    if (p.answers.size() == 5 || answer < 0 || answer > 2) break;
                    p.answers.add(answer);
                }
                p.hints = Math.clamp(entry.getInt("Hints"), 0, 2);
                p.ending = p.answers.size() == 5 ? ending(p.answers) : -1;
                p.claimed = p.ending >= 0 && entry.getBoolean("Claimed");
                // 旧档缺少此字段时 getLong 返回 0，不补发奖励或重新等待。
                p.reunionNotBefore = Math.max(0L, entry.getLong("ReunionNotBefore"));
                // 重启后旧聊天令牌失效；右键会按已保存的答案恢复新会话。
                data.players.put(entry.getUUID("Id"), p);
            }
            return data;
        }
        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            ListTag list = new ListTag();
            players.forEach((id, p) -> {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("Id", id);
                entry.putIntArray("Answers", p.answers);
                entry.putInt("Hints", p.hints);
                entry.putInt("Ending", p.ending);
                entry.putBoolean("Claimed", p.claimed);
                entry.putLong("ReunionNotBefore", p.reunionNotBefore);
                list.add(entry);
            });
            tag.put("Players", list);
            return tag;
        }
    }

    private static boolean unlocked(ServerPlayer player) {
        var advancement = player.getServer().getAdvancements().get(EndboundEmber.id("dawn_star"));
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    /** 领取后的驻塔资格只看已完成成就和主世界时钟，不检查光环是否仍在背包。 */
    public static boolean canRemain(ServerPlayer player) {
        Progress p = DialogueData.get(player.getServer()).players.get(player.getUUID());
        if (p == null || !p.claimed) return true;
        var blessing = player.getServer().getAdvancements().get(EndboundEmber.STARDUST_BLESSING_ADVANCEMENT);
        return player.getServer().overworld().getGameTime() >= p.reunionNotBefore
                && blessing != null && player.getAdvancements().getOrStartProgress(blessing).isDone();
    }

    private static boolean valid(ServerPlayer player, EmberStarSorceress entity) {
        return player.isAlive() && !player.isSpectator() && entity.isAlive() && entity.isTowerResident()
                && entity.level() == player.level() && player.getUUID().equals(entity.towerOwner())
                && player.distanceToSqr(entity) <= 36.0 && unlocked(player) && canRemain(player);
    }

    public static void interact(ServerPlayer player, EmberStarSorceress entity) {
        if (!valid(player, entity)) { message(player, "unavailable"); return; }
        DialogueData data = DialogueData.get(player.getServer());
        Progress p = data.players.computeIfAbsent(player.getUUID(), id -> new Progress());
        p.entity = entity.getUUID();
        p.token = UUID.randomUUID();
        if (p.ending < 0) message(player, "intro");
        show(player, p);
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        // 命令只暴露不带含义的数字动作，不提供倾向或奖励映射建议。
        event.getDispatcher().register(Commands.literal("stardust_dialogue")
                .requires(source -> source.getEntity() instanceof ServerPlayer)
                .then(Commands.argument("token", StringArgumentType.word())
                .then(Commands.argument("question", IntegerArgumentType.integer(0, 5))
                .then(Commands.argument("action", IntegerArgumentType.integer(0, 9))
                .executes(context -> act(context.getSource().getPlayerOrException(),
                        StringArgumentType.getString(context, "token"),
                        IntegerArgumentType.getInteger(context, "question"),
                        IntegerArgumentType.getInteger(context, "action")))))));
    }

    private static int act(ServerPlayer player, String token, int question, int action) {
        DialogueData data = DialogueData.get(player.getServer());
        Progress p = data.players.get(player.getUUID());
        if (p == null || !p.token.toString().equals(token) || p.answers.size() != question
                || p.entity == null || !(player.serverLevel().getEntity(p.entity) instanceof EmberStarSorceress entity)
                || !valid(player, entity)) {
            message(player, "stale");
            return 0;
        }
        if (p.claimed) {
            if (action < 5 || action > 9) {
                message(player, "stale");
                return 0;
            }
            p.token = UUID.randomUUID();
            switch (action) {
                case 5 -> message(player, "reunion.recent");
                case 6 -> message(player, "reunion.place");
                case 7 -> {
                    message(player, "reunion.sin.0");
                    message(player, "reunion.sin.1");
                    message(player, "reunion.sin.2");
                }
                case 9 -> {
                    message(player, "reunion.anahita.0");
                    message(player, "reunion.anahita.1");
                    message(player, "reunion.anahita.2");
                }
                case 8 -> {
                    message(player, "reunion.bye");
                    p.entity = null; // 结束本次会话；常驻实体不消失。
                    return 1;
                }
            }
            show(player, p);
            return 1;
        }
        boolean departed = false;
        if (question < 5 && action <= 2) {
            p.answers.add(action);
            if (p.answers.size() == 5) {
                p.ending = ending(p.answers);
                departed = claim(player, p, entity);
            }
        } else if (question < 5 && action == 3 && p.hints < 2) {
            message(player, "hint." + p.hints);
            p.hints++;
        } else if (question == 5 && action == 4) {
            departed = claim(player, p, entity);
        } else {
            message(player, "stale");
            return 0;
        }
        // 每次有效动作都换令牌，连双击提示/领取及旧题选项也无法重放。
        p.token = UUID.randomUUID();
        data.setDirty();
        // 成功领取已输出结局与告别，不能再显示结局或立刻进入重逢菜单。
        if (!departed) show(player, p);
        return 1;
    }

    static int ending(List<Integer> answers) {
        int[] scores = new int[3];
        // 各题选项顺序不同，按题目映射到倾向，避免固定按钮位置代表固定结局。
        for (int i = 0; i < answers.size(); i++) scores[TENDENCIES[i][answers.get(i)]]++;
        int max = Math.max(scores[0], Math.max(scores[1], scores[2]));
        // 从后往前找最后一个落入并列最高类别的回答。
        for (int i = answers.size() - 1; i >= 0; i--) {
            int tendency = TENDENCIES[i][answers.get(i)];
            if (scores[tendency] == max) return tendency;
        }
        throw new IllegalArgumentException("Empty answers");
    }

    private static void show(ServerPlayer player, Progress p) {
        if (p.claimed) {
            message(player, "reunion.menu");
            button(player, p, "reunion.recent_button", 5);
            button(player, p, "reunion.place_button", 6);
            button(player, p, "reunion.sin_button", 7);
            button(player, p, "reunion.anahita_button", 9);
            button(player, p, "reunion.bye_button", 8);
            return;
        }
        if (p.ending >= 0) {
            message(player, "ending." + p.ending);
            message(player, "pending");
            button(player, p, "claim", 4);
            return;
        }
        player.sendSystemMessage(Component.translatable(KEY + "question", p.answers.size() + 1,
                Component.translatable(KEY + "q." + p.answers.size())));
        for (int option = 0; option < 3; option++) {
            button(player, p, "q." + p.answers.size() + "." + option, option);
        }
        if (p.hints < 2) {
            player.sendSystemMessage(Component.translatable(KEY + "hints", 2 - p.hints));
            button(player, p, "hint_button", 3);
        } else message(player, "no_hints");
    }

    private static void button(ServerPlayer player, Progress p, String text, int action) {
        String command = "/stardust_dialogue " + p.token + " " + p.answers.size() + " " + action;
        player.sendSystemMessage(Component.translatable(KEY + text).withStyle(style -> style
                .withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))));
    }

    private static void message(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(KEY + key));
    }

    private static boolean claim(ServerPlayer player, Progress p, EmberStarSorceress entity) {
        // valid 已验证这是本玩家的私人维度；告别坐标必须来自原钟塔驻点记录。
        BlockPos feet = ChronoAnchorSavedData.get(player.serverLevel()).residentPos();
        if (p.claimed || feet == null) {
            message(player, "unavailable");
            return false;
        }
        ItemStack prototype = switch (p.ending) {
            case 0 -> new ItemStack(EndboundEmber.EMBERSTAR.get());
            case 1 -> new ItemStack(EndboundEmber.VOID_EMBERSTAR.get());
            default -> new ItemStack(EndboundEmber.STARDUST_CORD_BRACELET.get());
        };
        int rewardCount = p.ending == 0 ? 128 : p.ending == 1 ? 32 : 1;
        int remaining = rewardCount;
        // 在副本上模拟全部 36 格主物品栏，整份放得下才提交；不使用会掉落溢出物的 give 路径。
        List<ItemStack> simulated = player.getInventory().items.stream().map(ItemStack::copy)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        for (int slot = 0; slot < simulated.size() && remaining > 0; slot++) {
            ItemStack stack = simulated.get(slot);
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, prototype)) {
                int amount = Math.min(remaining, Math.max(0, Math.min(stack.getMaxStackSize(),
                        player.getInventory().getMaxStackSize()) - stack.getCount()));
                stack.grow(amount);
                remaining -= amount;
            }
        }
        for (int slot = 0; slot < simulated.size() && remaining > 0; slot++) {
            if (simulated.get(slot).isEmpty()) {
                int amount = Math.min(remaining, Math.min(prototype.getMaxStackSize(),
                        player.getInventory().getMaxStackSize()));
                simulated.set(slot, prototype.copyWithCount(amount));
                remaining -= amount;
            }
        }
        if (remaining > 0) { message(player, "full"); return false; }
        for (int slot = 0; slot < simulated.size(); slot++) player.getInventory().items.set(slot, simulated.get(slot));
        p.claimed = true;
        p.reunionNotBefore = player.getServer().overworld().getGameTime() + 200L;
        p.entity = null;
        DialogueData.get(player.getServer()).setDirty();
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        player.sendSystemMessage(Component.translatable(KEY + "received", rewardCount, prototype.getHoverName()));
        message(player, "ending." + p.ending);
        player.sendSystemMessage(Component.translatable(KEY + "farewell", feet.getX(), feet.getY(), feet.getZ()));
        var level = player.serverLevel();
        level.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + 0.9D, entity.getZ(),
                32, 0.55D, 0.9D, 0.55D, 0.08D);
        level.sendParticles(ParticleTypes.PORTAL, entity.getX(), entity.getY() + 0.9D, entity.getZ(),
                48, 0.7D, 1.0D, 0.7D, 0.3D);
        entity.discard(); // 不清除锚点 UUID；重逢继续复用原个体身份与驻点。
        return true;
    }
}
