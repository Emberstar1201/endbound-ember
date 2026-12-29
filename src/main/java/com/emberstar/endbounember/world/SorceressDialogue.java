package com.emberstar.endbounember.world;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.entity.EmberStarSorceress;
import com.emberstar.endbounember.network.SorceressDialoguePayload;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 私人对话问答；所有状态变更只在服务端主线程执行。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class SorceressDialogue {
    private static final String KEY = "endbound_ember.sorceress.dialogue.";
    private static final String MAID_SPELL_MODID = "touhou_little_maid_spell";
    private static final int[][] TENDENCIES = {{0, 1, 2}, {1, 2, 0}, {2, 0, 1}, {1, 0, 2}, {2, 1, 0}};
    private static final int ACTION_HINT = 3;
    private static final int ACTION_CLAIM = 4;
    private static final int ACTION_RECENT = 5;
    private static final int ACTION_PLACE = 6;
    private static final int ACTION_SIN = 7;
    private static final int ACTION_BYE = 8;
    private static final int ACTION_ANAHITA = 9;
    private static final int ACTION_STELLAR = 10;
    private static final int ACTION_BLESSING = 11;
    private static final int ACTION_MORE = 12;
    private static final int ACTION_FREE_WILL = 13;
    private SorceressDialogue() {}

    private static final class Progress {
        final List<Integer> answers = new ArrayList<>();
        int hints;
        int ending = -1;
        boolean claimed;
        boolean blessingClaimed;
        final java.util.Set<String> diaries = new java.util.HashSet<>();
        int reunionPage;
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
                p.blessingClaimed = entry.getBoolean("BlessingClaimed");
                for (Tag diary : entry.getList("Diaries", Tag.TAG_STRING)) p.diaries.add(diary.getAsString());
                int oldMask = entry.getInt("DiaryMask") & 0xFFF;
                for (int diary = 1; diary <= 12; diary++) {
                    if ((oldMask & (1 << (diary - 1))) != 0) p.diaries.add(SorceressDiaries.legacy(diary).id());
                }
                // 旧档缺少此字段时 getLong 返回 0，不补发奖励或重新等待。
                p.reunionNotBefore = Math.max(0L, entry.getLong("ReunionNotBefore"));
                // 重启后旧界面令牌失效；右键会按已保存的答案恢复新会话。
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
                entry.putBoolean("BlessingClaimed", p.blessingClaimed);
                ListTag diaries = new ListTag();
                p.diaries.stream().sorted().forEach(diary -> diaries.add(net.minecraft.nbt.StringTag.valueOf(diary)));
                entry.put("Diaries", diaries);
                entry.putLong("ReunionNotBefore", p.reunionNotBefore);
                list.add(entry);
            });
            tag.put("Players", list);
            return tag;
        }
    }

    private enum ClaimResult { CLAIMED, FULL, UNAVAILABLE }

    public static void recordDiary(ServerPlayer player, String diaryId) {
        if (SorceressDiaries.entry(diaryId) == null) return;
        DialogueData data = DialogueData.get(player.getServer());
        Progress progress = data.players.computeIfAbsent(player.getUUID(), id -> new Progress());
        if (progress.diaries.add(diaryId)) {
            data.setDirty();
            SorceressDiaries.unlock(player, diaryId);
            player.displayClientMessage(Component.translatable(KEY + "diary.found", SorceressDiaries.title(diaryId),
                    progress.diaries.size()), false);
        }
    }

    public static void syncDiaries(ServerPlayer player) {
        Progress progress = DialogueData.get(player.getServer()).players.get(player.getUUID());
        if (progress != null) progress.diaries.forEach(id -> SorceressDiaries.unlock(player, id));
    }

    /** 测试指令入口：补齐至十二种不同日记，并同步图鉴解锁，效果与真实拾取一致。 */
    private static int collectTestDiaries(ServerPlayer player) {
        DialogueData data = DialogueData.get(player.getServer());
        Progress progress = data.players.computeIfAbsent(player.getUUID(), id -> new Progress());
        int added = 0;
        for (SorceressDiaries.Entry entry : SorceressDiaries.all()) {
            if (progress.diaries.size() >= 12) break;
            if (progress.diaries.add(entry.id())) {
                SorceressDiaries.unlock(player, entry.id());
                added++;
            }
        }
        data.setDirty();
        player.displayClientMessage(Component.translatable(KEY + "test.diaries", progress.diaries.size(),
                SorceressDiaries.size()), false);
        return added;
    }

    private static boolean hasAllDiaries(Progress progress) {
        // 扩展模组篇目不成为祝福的强制依赖；十二种不同见闻即可，旧档满收集仍然有效。
        return progress.diaries.size() >= 12;
    }

    private static boolean canClaimBlessing(Progress progress) {
        return hasAllDiaries(progress) && !progress.blessingClaimed
                && ModList.get().isLoaded("touhou_little_maid");
    }

    private static List<Component> claimBlessing(ServerPlayer player, Progress progress) {
        // 魂符不可堆叠；先检查空格，背包满时不消耗一次性领取资格。
        int slot = player.getInventory().getFreeSlot();
        if (slot < 0) return List.of(key("full"));
        ItemStack charm = com.emberstar.endbounember.compat.tlm.SorceressSoulCharm.create(player);
        player.getInventory().setItem(slot, charm);
        progress.blessingClaimed = true;
        DialogueData.get(player.getServer()).setDirty();
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        return List.of(key("blessing.0"), key("blessing.1"),
                Component.translatable(KEY + "received", 1, charm.getHoverName()));
    }

    private record ClaimOutcome(ClaimResult result, List<Component> lines) {}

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
        if (!valid(player, entity)) { notice(player, "", "unavailable"); return; }
        DialogueData data = DialogueData.get(player.getServer());
        Progress p = data.players.computeIfAbsent(player.getUUID(), id -> new Progress());
        p.entity = entity.getUUID();
        p.reunionPage = 0;
        p.token = UUID.randomUUID();
        show(player, p, p.ending < 0 ? List.of(key("intro")) : List.of());
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        // 命令只暴露不带含义的数字动作，不提供倾向或奖励映射建议。
        event.getDispatcher().register(Commands.literal("stardust_dialogue")
                .requires(source -> source.getEntity() instanceof ServerPlayer)
                // 测试用：直接把十二种日记记为已收集，省去逐本寻找；不改变结局、领取等其他进度。
                .then(Commands.literal("collect_diaries")
                .requires(source -> source.hasPermission(2))
                .executes(context -> collectTestDiaries(context.getSource().getPlayerOrException())))
                .then(Commands.argument("token", StringArgumentType.word())
                .then(Commands.argument("question", IntegerArgumentType.integer(0, 5))
                .then(Commands.argument("action", IntegerArgumentType.integer(0, ACTION_FREE_WILL))
                .executes(context -> act(context.getSource().getPlayerOrException(),
                        StringArgumentType.getString(context, "token"),
                        IntegerArgumentType.getInteger(context, "question"),
                        IntegerArgumentType.getInteger(context, "action")))))));
    }

    /** 客户端界面回传选项动作的统一入口。 */
    public static void handleAction(ServerPlayer player, String token, int question, int action) {
        act(player, token, question, action);
    }

    private static int act(ServerPlayer player, String token, int question, int action) {
        DialogueData data = DialogueData.get(player.getServer());
        Progress p = data.players.get(player.getUUID());
        if (p == null || !p.token.toString().equals(token) || p.answers.size() != question
                || p.entity == null || !(player.serverLevel().getEntity(p.entity) instanceof EmberStarSorceress entity)
                || !valid(player, entity)) {
            notice(player, token, "stale");
            return 0;
        }
        if (p.claimed) {
            if (!validReunionAction(action) || (action == ACTION_BLESSING && !canClaimBlessing(p))) {
                notice(player, token, "stale");
                return 0;
            }
            p.token = UUID.randomUUID();
            if (action == ACTION_BYE) {
                p.entity = null; // 结束本次会话；常驻实体不消失。
                sendState(player, p, List.of(key("reunion.bye")), List.of());
                return 1;
            }
            if (action == ACTION_MORE) p.reunionPage++;
            show(player, p, action == ACTION_BLESSING ? claimBlessing(player, p) : reunionLines(action));
            return 1;
        }
        List<Component> lead = new ArrayList<>();
        boolean claimedNow = false;
        if (question < 5 && action >= 0 && action <= 2) {
            p.answers.add(action);
            if (p.answers.size() == 5) {
                p.ending = ending(p.answers);
                ClaimOutcome outcome = claim(player, p, entity);
                if (outcome.result() == ClaimResult.CLAIMED) {
                    lead.addAll(outcome.lines());
                    claimedNow = true;
                } else {
                    lead.add(key(outcome.result() == ClaimResult.FULL ? "full" : "unavailable"));
                }
            }
        } else if (question < 5 && action == ACTION_HINT && p.hints < 2) {
            lead.add(key("hint." + p.hints));
            p.hints++;
        } else if (question < 5 && action == ACTION_BLESSING && canClaimBlessing(p)) {
            lead.addAll(claimBlessing(player, p));
        } else if (question == 5 && action == ACTION_CLAIM) {
            ClaimOutcome outcome = claim(player, p, entity);
            if (outcome.result() == ClaimResult.CLAIMED) {
                lead.addAll(outcome.lines());
                claimedNow = true;
            } else {
                lead.add(key(outcome.result() == ClaimResult.FULL ? "full" : "unavailable"));
            }
        } else {
            notice(player, token, "stale");
            return 0;
        }
        // 每次有效动作都换令牌，连双击提示/领取及旧题选项也无法重放。
        p.token = UUID.randomUUID();
        data.setDirty();
        // 成功领取已展示奖励、结局与告别，不能再进入结局或重逢菜单。
        if (claimedNow) sendState(player, p, lead, List.of());
        else show(player, p, lead);
        return 1;
    }

    private static boolean validReunionAction(int action) {
        if (action == ACTION_BLESSING || action == ACTION_MORE || action == ACTION_FREE_WILL) return true;
        if (action < ACTION_RECENT || action > ACTION_STELLAR) return false;
        return action != ACTION_STELLAR || ModList.get().isLoaded(MAID_SPELL_MODID);
    }

    private static List<Component> reunionLines(int action) {
        return switch (action) {
            case ACTION_FREE_WILL -> List.of(key("reunion.free_will.0"), key("reunion.free_will.1"),
                    key("reunion.free_will.2"));
            case ACTION_RECENT -> List.of(key("reunion.recent"));
            case ACTION_PLACE -> List.of(key("reunion.place"));
            case ACTION_SIN -> List.of(key("reunion.sin.0"), key("reunion.sin.1"), key("reunion.sin.2"));
            case ACTION_ANAHITA -> List.of(key("reunion.anahita.0"), key("reunion.anahita.1"),
                    key("reunion.anahita.2"));
            case ACTION_STELLAR -> List.of(key("reunion.stellar.0"), key("reunion.stellar.1"),
                    key("reunion.stellar.2"), key("reunion.stellar.3"));
            default -> List.of();
        };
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

    private static void show(ServerPlayer player, Progress p, List<Component> lead) {
        List<Component> lines = new ArrayList<>(lead);
        List<SorceressDialoguePayload.Option> options = new ArrayList<>();
        if (p.claimed) {
            lines.add(key("reunion.menu"));
            List<SorceressDialoguePayload.Option> topics = new ArrayList<>();
            topics.add(option("reunion.recent_option", ACTION_RECENT));
            topics.add(option("reunion.place_option", ACTION_PLACE));
            topics.add(option("reunion.sin_option", ACTION_SIN));
            topics.add(option("reunion.anahita_option", ACTION_ANAHITA));
            topics.add(option("reunion.free_will_option", ACTION_FREE_WILL));
            if (ModList.get().isLoaded(MAID_SPELL_MODID)) {
                topics.add(option("reunion.stellar_option", ACTION_STELLAR));
            }
            if (canClaimBlessing(p)) {
                topics.add(option("blessing_option", ACTION_BLESSING));
            }
            // 每页只展示两个话题，新增话题自动参与分页；末页后循环回首页。
            p.reunionPage = Math.floorMod(p.reunionPage, (topics.size() + 1) / 2);
            int start = p.reunionPage * 2;
            options.addAll(topics.subList(start, Math.min(start + 2, topics.size())));
            options.add(option("reunion.more_option", ACTION_MORE));
            options.add(option("reunion.bye_option", ACTION_BYE));
        } else if (p.ending >= 0) {
            lines.add(key("ending." + p.ending));
            lines.add(key("pending"));
            options.add(option("claim_option", ACTION_CLAIM));
        } else {
            if (canClaimBlessing(p)) {
                lines.add(key("diary.complete"));
                options.add(option("blessing_option", ACTION_BLESSING));
            }
            lines.add(Component.translatable(KEY + "question", p.answers.size() + 1,
                    Component.translatable(KEY + "q." + p.answers.size())));
            if (p.hints < 2) lines.add(Component.translatable(KEY + "hints", 2 - p.hints));
            else lines.add(key("no_hints"));
            for (int i = 0; i < 3; i++) {
                options.add(new SorceressDialoguePayload.Option(
                        Component.translatable(KEY + "q." + p.answers.size() + "." + i), i));
            }
            if (p.hints < 2) {
                options.add(new SorceressDialoguePayload.Option(
                        Component.translatable(KEY + "hint_option", 2 - p.hints), ACTION_HINT));
            }
        }
        sendState(player, p, lines, options);
    }

    private static SorceressDialoguePayload.Option option(String textKey, int action) {
        return new SorceressDialoguePayload.Option(key(textKey), action);
    }

    private static void sendState(ServerPlayer player, Progress p, List<Component> lines,
                                  List<SorceressDialoguePayload.Option> options) {
        SorceressDialoguePayload.send(player, p.token.toString(), p.answers.size(), lines, options);
    }

    private static Component key(String suffix) {
        return Component.translatable(KEY + suffix);
    }

    private static void notice(ServerPlayer player, String token, String suffix) {
        SorceressDialoguePayload.notice(player, token, key(suffix));
    }

    private static ClaimOutcome claim(ServerPlayer player, Progress p, EmberStarSorceress entity) {
        // valid 已验证这是本玩家的私人维度；告别坐标必须来自原钟塔驻点记录。
        BlockPos feet = ChronoAnchorSavedData.get(player.serverLevel()).residentPos();
        if (p.claimed || feet == null) return new ClaimOutcome(ClaimResult.UNAVAILABLE, List.of());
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
        if (remaining > 0) return new ClaimOutcome(ClaimResult.FULL, List.of());
        for (int slot = 0; slot < simulated.size(); slot++) player.getInventory().items.set(slot, simulated.get(slot));
        p.claimed = true;
        p.reunionNotBefore = player.getServer().overworld().getGameTime() + 200L;
        p.entity = null;
        DialogueData.get(player.getServer()).setDirty();
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        List<Component> lines = List.of(
                Component.translatable(KEY + "received", rewardCount, prototype.getHoverName()),
                key("ending." + p.ending),
                Component.translatable(KEY + "farewell", feet.getX(), feet.getY(), feet.getZ()));
        var level = player.serverLevel();
        level.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + 0.9D, entity.getZ(),
                32, 0.55D, 0.9D, 0.55D, 0.08D);
        level.sendParticles(ParticleTypes.PORTAL, entity.getX(), entity.getY() + 0.9D, entity.getZ(),
                48, 0.7D, 1.0D, 0.7D, 0.3D);
        entity.discard(); // 不清除锚点 UUID；重逢继续复用原个体身份与驻点。
        return new ClaimOutcome(ClaimResult.CLAIMED, lines);
    }
}
