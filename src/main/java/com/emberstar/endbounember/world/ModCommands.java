package com.emberstar.endbounember.world;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.l2sonnet.L2SonnetHooks;
import com.emberstar.endbounember.compat.l2sonnet.L2SonnetSupport;
import com.emberstar.endbounember.item.DawnAmuletItem;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** 营地指令：定位最近营地与测试用的营地放置。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class ModCommands {
    private static final SimpleCommandExceptionType ERROR_NOT_FOUND =
            new SimpleCommandExceptionType(Component.translatable(
                    "commands.endbound_ember.locate_camp.failed"));
    private static final SimpleCommandExceptionType ERROR_PLACE_FAILED =
            new SimpleCommandExceptionType(Component.translatable(
                    "commands.endbound_ember.summon_camp.failed"));
    private static final SimpleCommandExceptionType ERROR_CEMETERY_NOT_FOUND =
            new SimpleCommandExceptionType(Component.literal("未找到已记录的墓园"));
    private static final SimpleCommandExceptionType ERROR_CEMETERY_PLACE_FAILED =
            new SimpleCommandExceptionType(Component.literal("墓园结构放置失败，请检查结构资源"));
    private static final SimpleCommandExceptionType ERROR_FOOL_SPAWN_FAILED =
            new SimpleCommandExceptionType(Component.literal("无法生成愚者村民"));
    private static final SimpleCommandExceptionType ERROR_TRADING_DISABLED =
            new SimpleCommandExceptionType(Component.literal("更好的村民交易机制已在配置中关闭"));
    private static final SimpleCommandExceptionType ERROR_L2HOSTILITY_MISSING =
            new SimpleCommandExceptionType(Component.literal("需要安装 L2Hostility 3.0.18 才能使用词条测试指令"));
    private static final SimpleCommandExceptionType ERROR_INVALID_ENTITY =
            new SimpleCommandExceptionType(Component.literal("无效的实体类型 ID，请检查拼写"));
    private static final SimpleCommandExceptionType ERROR_ENTITY_NOT_LIVING =
            new SimpleCommandExceptionType(Component.literal("该实体不是活体，无法注入词条"));
    private static final SimpleCommandExceptionType ERROR_SPAWN_FAILED =
            new SimpleCommandExceptionType(Component.literal("实体生成失败"));
    private static final SimpleCommandExceptionType ERROR_TRAIT_NOT_FOUND =
            new SimpleCommandExceptionType(Component.literal("未找到指定词条，请检查拼写"));
    private static final SimpleCommandExceptionType ERROR_TRAIT_INJECT_FAILED =
            new SimpleCommandExceptionType(Component.literal("词条注入失败，请检查日志"));

    private ModCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("endbound_ember")
                .then(Commands.literal("church")
                        .requires(source -> source.getEntity() instanceof net.minecraft.server.level.ServerPlayer)
                        .executes(context -> {
                            DawnAmuletItem.Events.queryChurchLocator(context.getSource().getPlayerOrException());
                            return 1;
                        }))
                .then(Commands.literal("locate")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("camp")
                                .executes(context -> locateCamp(context.getSource())))
                        .then(Commands.literal("cemetery")
                                .executes(context -> locateCemetery(context.getSource()))))
                .then(Commands.literal("check")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("cemetery")
                                .executes(context -> checkCemetery(context.getSource()))))
                .then(Commands.literal("summon")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("camp")
                                .executes(context -> summonCamp(context.getSource())))
                        .then(Commands.literal("fool")
                                .executes(context -> summonFool(context.getSource())))
                        .then(Commands.literal("cemetery")
                                .executes(context -> summonCemetery(context.getSource()))))
                // 测试用：召唤带有指定 L2Hostility 词条的实体
                .then(Commands.literal("test")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("summon_trait")
                                .then(Commands.argument("entity", ResourceLocationArgument.id())
                                        // 完整形式：/endbound_ember test summon_trait <entity> <trait> <rank>
                                        .then(Commands.argument("trait", ResourceLocationArgument.id())
                                                .then(Commands.argument("rank", IntegerArgumentType.integer(1))
                                                        .executes(context -> summonWithTrait(
                                                                context.getSource(),
                                                                ResourceLocationArgument.getId(context, "entity"),
                                                                ResourceLocationArgument.getId(context, "trait"),
                                                                IntegerArgumentType.getInteger(context, "rank"))))
                                                // 省略 rank 时默认为 1
                                                .executes(context -> summonWithTrait(
                                                        context.getSource(),
                                                        ResourceLocationArgument.getId(context, "entity"),
                                                        ResourceLocationArgument.getId(context, "trait"),
                                                        1)))
                                        // 省略 trait 时默认为诸神黄昏
                                        .executes(context -> summonWithTrait(
                                                context.getSource(),
                                                ResourceLocationArgument.getId(context, "entity"),
                                                ResourceLocation.fromNamespaceAndPath("l2hostility", "ragnarok"),
                                                1)))))
                // 时间乱流进入申请的处理，由聊天栏按钮调用，因此不限制权限等级
                .then(Commands.literal("turbulence")
                        .then(Commands.literal("accept")
                                .then(Commands.argument("id", IntegerArgumentType.integer(1))
                                        .executes(context -> TimeTurbulenceAccess.decide(
                                                context.getSource().getPlayerOrException(),
                                                context.getArgument("id", Integer.class), true))))
                        .then(Commands.literal("deny")
                                .then(Commands.argument("id", IntegerArgumentType.integer(1))
                                        .executes(context -> TimeTurbulenceAccess.decide(
                                                context.getSource().getPlayerOrException(),
                                                context.getArgument("id", Integer.class), false))))));
    }

    /** 测试用：在指令执行位置直接生成一名愚者村民。 */
    private static int summonFool(CommandSourceStack source) throws CommandSyntaxException {
        if (!Config.BETTER_VILLAGER_TRADING.get()) {
            throw ERROR_TRADING_DISABLED.create();
        }
        ServerLevel level = source.getLevel();
        Villager villager = EntityType.VILLAGER.create(level);
        if (villager == null) {
            throw ERROR_FOOL_SPAWN_FAILED.create();
        }
        BlockPos pos = BlockPos.containing(source.getPosition());
        villager.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, source.getRotation().y, 0.0F);
        level.addFreshEntity(villager);
        BetterVillagerTrading.markAsFool(villager);
        source.sendSuccess(() -> Component.literal("已生成愚者村民："
                + pos.getX() + " " + pos.getY() + " " + pos.getZ()), false);
        return 1;
    }

    /** 测试用：在指令执行位置立即放置一座营地，省去等待自然生成。 */
    private static int summonCamp(CommandSourceStack source) throws CommandSyntaxException {
        BlockPos origin = BlockPos.containing(source.getPosition());
        if (!ZombieGirlCampEvents.placeCampAt(source.getLevel(), origin)) {
            throw ERROR_PLACE_FAILED.create();
        }
        source.sendSuccess(() -> Component.translatable(
                "commands.endbound_ember.summon_camp.success",
                origin.getX(), origin.getY(), origin.getZ()), false);
        return 1;
    }

    private static int checkCemetery(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal(CemeteryEvents.validateTemplate(source.getLevel())), false);
        return 1;
    }

    private static int locateCemetery(CommandSourceStack source) throws CommandSyntaxException {
        ServerLevel level = source.getServer().overworld();
        BlockPos from = BlockPos.containing(source.getPosition());
        CemeterySavedData.Cemetery nearest = CemeterySavedData.get(level).cemeteries().stream()
                .min(java.util.Comparator.comparingDouble(c -> c.origin().distSqr(from))).orElse(null);
        if (nearest == null) throw ERROR_CEMETERY_NOT_FOUND.create();
        BlockPos pos = nearest.origin().offset(25, 1, 25);
        int distance = Mth.floor(Math.sqrt(from.distSqr(pos)));
        String teleport = "/execute in minecraft:overworld run tp @s " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        Component coordinates = ComponentUtils.wrapInSquareBrackets(Component.translatable(
                        "chat.coordinates", pos.getX(), pos.getY(), pos.getZ()))
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, teleport))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("chat.coordinates.tooltip"))));
        source.sendSuccess(() -> Component.literal("最近墓园位于 ").append(coordinates)
                .append(Component.literal("，距离约 " + distance + " 格。")), false);
        return distance;
    }

    private static int summonCemetery(CommandSourceStack source) throws CommandSyntaxException {
        BlockPos target = BlockPos.containing(source.getPosition());
        if (!CemeteryEvents.placeAt(source.getLevel(), target)) throw ERROR_CEMETERY_PLACE_FAILED.create();
        source.sendSuccess(() -> Component.literal("已在目标位置放置墓园（结构Y偏移 -3）。"), false);
        return 1;
    }

    private static int locateCamp(CommandSourceStack source) throws CommandSyntaxException {
        // 营地只在主世界生成，因此始终查询主世界的存档数据，支持在下界/末地执行。
        ServerLevel overworld = source.getServer().overworld();
        BlockPos from = BlockPos.containing(source.getPosition());
        BlockPos nearest = ZombieGirlCampSavedData.get(overworld).findNearest(from);
        if (nearest == null) {
            throw ERROR_NOT_FOUND.create();
        }

        int distance = Mth.floor(Math.sqrt(from.distSqr(nearest)));
        // 点击坐标时建议跨维度传送命令，避免在下界按主世界坐标传送。
        String teleport = "/execute in minecraft:overworld run tp @s "
                + nearest.getX() + " " + nearest.getY() + " " + nearest.getZ();
        Component coordinates = ComponentUtils.wrapInSquareBrackets(Component.translatable(
                        "chat.coordinates", nearest.getX(), nearest.getY(), nearest.getZ()))
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, teleport))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("chat.coordinates.tooltip"))));
        source.sendSuccess(() -> Component.translatable(
                "commands.endbound_ember.locate_camp.success", coordinates, distance), false);
        return distance;
    }

    /**
     * 测试用：在指令执行位置召唤一个活体实体，并强制注入指定的 L2Hostility 词条。
     * 默认注入诸神黄昏、等级 1，用于验证防护饰品是否生效。
     *
     * @param source   指令源
     * @param entityId 实体类型的 ResourceLocation（如 minecraft:zombie）
     * @param traitId  词条的 ResourceLocation（如 l2hostility:ragnarok）
     * @param rank     词条等级，至少 1
     */
    private static int summonWithTrait(CommandSourceStack source, ResourceLocation entityId,
                                        ResourceLocation traitId, int rank) throws CommandSyntaxException {
        // 门控 L2Hostility 版本
        if (!L2SonnetSupport.enabled()) throw ERROR_L2HOSTILITY_MISSING.create();

        // 查找实体类型
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(entityId);
        if (type == null) throw ERROR_INVALID_ENTITY.create();

        ServerLevel level = source.getLevel();
        Entity entity = type.create(level);
        if (entity == null) throw ERROR_SPAWN_FAILED.create();

        // 必须是活体才能注入词条
        if (!(entity instanceof LivingEntity living)) {
            entity.discard();
            throw ERROR_ENTITY_NOT_LIVING.create();
        }

        // 在指令执行位置生成实体
        BlockPos pos = BlockPos.containing(source.getPosition());
        living.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, source.getRotation().y, 0.0F);
        level.addFreshEntity(living);

        // 注入词条
        boolean ok = L2SonnetHooks.forceTrait(living, traitId, rank);
        if (!ok) {
            // 检查是不是词条本身就不存在
            if (L2SonnetHooks.traits() != null && L2SonnetHooks.traits().get(traitId) == null) {
                throw ERROR_TRAIT_NOT_FOUND.create();
            }
            throw ERROR_TRAIT_INJECT_FAILED.create();
        }

        source.sendSuccess(() -> Component.literal("已召唤 ")
                .append(Component.translatable(living.getType().getDescriptionId()))
                .append(Component.literal(" 并注入词条 " + traitId + " Lv." + rank))
                .append(Component.literal(" @ " + pos.getX() + "," + pos.getY() + "," + pos.getZ())), false);
        return 1;
    }
}
