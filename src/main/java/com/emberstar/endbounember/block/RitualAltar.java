package com.emberstar.endbounember.block;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.block.DisplayPedestalBlockEntity.RitualType;
import com.emberstar.endbounember.enchantment.DawnEnchantment;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * 展示台仪式的统一定义与扫描器。
 *
 * <p>所有仪式都由一份 {@link Definition} 描述（核心物品、环绕槽位、每槽期望物品、底座规则），
 * 由 {@link #find} 统一扫描。新增仪式只需补充一条定义，不再各自手写扫描逻辑。</p>
 *
 * <p>扫描只校验图纸内的槽位，图纸以外的多余展示台与空展示台一律忽略；失败时返回可定位的
 * {@link Issue} 列表，供动作栏提示与粒子高亮使用。</p>
 */
public final class RitualAltar {
    /** 环绕展示台距离中心的最大半径，星尘光环的四份外侧星尘位于半径 4。 */
    public static final int MAX_RADIUS = 4;
    private static final int AMULET_BASE_RADIUS = 3;
    private static final int HALO_OUTER_RADIUS = 4;
    /** 星尘光环的中心展示台必须低于 5 格高度，即最大允许 Y=4。 */
    private static final int HALO_MAX_CENTER_Y = 4;

    private static final Predicate<ItemStack> CORD =
            stack -> stack.is(EndboundEmber.STARDUST_CORD_BRACELET.get());
    private static final Predicate<ItemStack> VOID_EMBERSTAR =
            stack -> stack.is(EndboundEmber.VOID_EMBERSTAR.get());
    private static final Predicate<ItemStack> EMBERSTARS =
            stack -> stack.is(EndboundEmber.EMBERSTARS);
    private static final Predicate<ItemStack> BLAZE_POWDER =
            stack -> stack.is(Items.BLAZE_POWDER);
    private static final Predicate<ItemStack> NETHER_STAR =
            stack -> stack.is(Items.NETHER_STAR);
    private static final Predicate<ItemStack> ENDER_EYE =
            stack -> stack.is(Items.ENDER_EYE);
    private static final Predicate<ItemStack> END_CRYSTAL =
            stack -> stack.is(Items.END_CRYSTAL);
    private static final Predicate<ItemStack> DAWN_BOOK = RitualAltar::hasDawnEnchantment;
    private static final Predicate<ItemStack> DAWN_AMULET =
            stack -> stack.is(EndboundEmber.DAWN_AMULET.get());
    private static final Predicate<ItemStack> ENCHANTED_APPLE =
            stack -> stack.is(Items.ENCHANTED_GOLDEN_APPLE);
    /** 任意花朵，凋零玫瑰除外 */
    private static final Predicate<ItemStack> ANY_FLOWER =
            stack -> !stack.is(Items.WITHER_ROSE) && (stack.is(ItemTags.FLOWERS)
                    || stack.getItem() instanceof net.minecraft.world.item.BlockItem blockItem
                    && blockItem.getBlock().defaultBlockState().is(BlockTags.FLOWERS));
    private static final Predicate<ItemStack> ANY_LEAVES =
            stack -> stack.is(ItemTags.LEAVES)
                    || stack.getItem() instanceof net.minecraft.world.item.BlockItem blockItem
                    && blockItem.getBlock().defaultBlockState().is(BlockTags.LEAVES);
    private static final Predicate<ItemStack> MELON_SLICE =
            stack -> stack.is(Items.GLISTERING_MELON_SLICE);

    /** 底座单元格的判定规则。 */
    @FunctionalInterface
    public interface BaseRule {
        boolean test(Level level, BlockPos pos, BlockState state);
    }

    /** 环绕展示台的排布方式。 */
    public enum SlotMode {
        /** 半径 r 的完整八格环（四角 + 四边中点）。 */
        RING,
        /** 半径 r 的四个斜角。 */
        CORNERS
    }

    /** 一种仪式的完整定义。 */
    public record Definition(
            RitualType type,
            Predicate<ItemStack> core,
            int minRadius,
            int maxRadius,
            SlotMode slotMode,
            Predicate<ItemStack> cornerItem,
            String cornerKey,
            Predicate<ItemStack> edgeItem,
            String edgeKey,
            BaseRule base,
            boolean baseFollowsRadius,
            int baseRadius,
            String baseKey) {
    }

    /** 单个环绕槽位。 */
    public record Slot(int dx, int dz, Predicate<ItemStack> expected, String expectedKey) {
    }

    /** 成功匹配到的祭坛。 */
    public record Match(BlockPos center, Definition definition, int radius, List<BlockPos> pedestals) {
    }

    /** 失败点类型。 */
    public enum IssueKind {
        MISSING_PEDESTAL,
        BAD_STRUCTURE_BLOCK,
        /** 槽位旁有展示台，但没摆在要求的位置上。 */
        OFFSET_PEDESTAL,
        WRONG_ITEM,
        BAD_BASE
    }

    /** 一处失败点：坐标 + 期望内容；放偏时额外记录本应在的坐标。 */
    public record Issue(BlockPos pos, IssueKind kind, String expectedKey, @Nullable BlockPos correctPos) {
        public Issue(BlockPos pos, IssueKind kind, String expectedKey) {
            this(pos, kind, expectedKey, null);
        }
    }

    /** 扫描结果：成功时带 {@link Match}，失败时带诊断列表。 */
    public record Result(@Nullable Match match, List<Issue> issues) {
        public boolean ok() {
            return match != null;
        }
    }

    private static final Definition HALO = new Definition(
            RitualType.HALO, CORD, 1, 3, SlotMode.RING,
            VOID_EMBERSTAR, "item.endbound_ember.void_emberstar",
            VOID_EMBERSTAR, "item.endbound_ember.void_emberstar",
            (level, pos, state) -> state.is(Blocks.END_STONE), false, 3, "block.minecraft.end_stone");

    private static final Definition AMULET = new Definition(
            RitualType.AMULET, DAWN_BOOK, 1, 3, SlotMode.RING,
            EMBERSTARS, "item.endbound_ember.emberstar",
            BLAZE_POWDER, "item.minecraft.blaze_powder",
            RitualAltar::isLightFullBase,
            false, 3, "block.endbound_ember.display_pedestal.base_light");

    /**
     * 阿娜希塔·晨曦·莉德尔护符：晨曦护符的上位仪式。
     * 中心放晨曦护符，上下左右放虚无星尘，四个斜角放星尘，底座与晨曦护符仪式相同。
     */
    private static final Definition ANAHITA = new Definition(
            RitualType.ANAHITA, DAWN_AMULET, 1, 3, SlotMode.RING,
            EMBERSTARS, "item.endbound_ember.emberstar",
            VOID_EMBERSTAR, "item.endbound_ember.void_emberstar",
            RitualAltar::isLightFullBase,
            false, 3, "block.endbound_ember.display_pedestal.base_light");

    /** 生命之星：与合成配方同构，四角任意花朵、四边闪烁的西瓜片，底座为可种植的自然方块。 */
    private static final Definition LIFE_STAR = new Definition(
            RitualType.LIFE_STAR, ENCHANTED_APPLE, 1, 3, SlotMode.RING,
            ANY_FLOWER, "block.endbound_ember.display_pedestal.item_any_flower",
            MELON_SLICE, "item.minecraft.glistering_melon_slice",
            (level, pos, state) -> state.is(BlockTags.DIRT) || state.is(Blocks.FARMLAND)
                    || state.is(BlockTags.NYLIUM),
            false, 3, "block.endbound_ember.display_pedestal.base_plant");

    private static final Definition ENHANCED_LIFE_STAR = new Definition(
            RitualType.ENHANCED_LIFE_STAR, stack -> stack.is(EndboundEmber.LIFE_STAR.get()), 1, 3, SlotMode.RING,
            ANY_LEAVES, "message.endbound_ember.ritual.item_any_leaves",
            ANY_LEAVES, "message.endbound_ember.ritual.item_any_leaves",
            LIFE_STAR.base(), LIFE_STAR.baseFollowsRadius(), LIFE_STAR.baseRadius(), LIFE_STAR.baseKey());

    private static final Definition LIFE_HALO = new Definition(
            RitualType.LIFE_HALO, stack -> stack.is(EndboundEmber.ENHANCED_LIFE_STAR.get()), 1, 3, SlotMode.RING,
            ANY_FLOWER, "block.endbound_ember.display_pedestal.item_any_flower",
            ANY_LEAVES, "message.endbound_ember.ritual.item_any_leaves",
            LIFE_STAR.base(), LIFE_STAR.baseFollowsRadius(), LIFE_STAR.baseRadius(), LIFE_STAR.baseKey());

    /**
     * Him 仪式：中心展示台放末影水晶，四角展示台按对角分组，
     * 一组放两个下界之星，另一组放两个末影之眼；四角材料由 {@link #slots} 逐格指定。
     */
    private static final Definition HEROBRINE = new Definition(
            RitualType.HEROBRINE, END_CRYSTAL, 2, 2, SlotMode.CORNERS,
            NETHER_STAR, "item.minecraft.nether_star",
            ENDER_EYE, "item.minecraft.ender_eye",
            (level, pos, state) -> true, false, 2,
            "block.endbound_ember.display_pedestal.base_necro");

    /** 用方块标签统一接受海晶石变种，并允许整合包补充同主题底座。 */
    private static final TagKey<Block> OCEAN_RITUAL_BASE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "ocean_ritual_base"));

    /** 沿用原配方的九宫格材料关系，四角海晶碎片、四边鹦鹉螺壳。 */
    private static final Definition OCEAN_STAR = new Definition(
            RitualType.OCEAN_STAR, stack -> stack.is(Items.CONDUIT), 1, 3, SlotMode.RING,
            stack -> stack.is(Items.PRISMARINE_SHARD), "item.minecraft.prismarine_shard",
            stack -> stack.is(Items.NAUTILUS_SHELL), "item.minecraft.nautilus_shell",
            (level, pos, state) -> state.is(OCEAN_RITUAL_BASE),
            false, 3, "block.endbound_ember.display_pedestal.base_ocean");

    /** 虚空之星以紫颂果为核心，在末地石上汇聚黑曜石与末影珍珠。 */
    private static final Definition VOID_STAR = new Definition(
            RitualType.VOID_STAR, stack -> stack.is(Items.CHORUS_FRUIT), 1, 3, SlotMode.RING,
            stack -> stack.is(Items.OBSIDIAN), "block.minecraft.obsidian",
            stack -> stack.is(Items.ENDER_PEARL), "item.minecraft.ender_pearl",
            (level, pos, state) -> state.is(Blocks.END_STONE),
            false, 3, "block.minecraft.end_stone");

    private static final List<Definition> DEFINITIONS = List.of(
            HALO, AMULET, ANAHITA, LIFE_STAR, ENHANCED_LIFE_STAR, LIFE_HALO, OCEAN_STAR, VOID_STAR, HEROBRINE);

    private RitualAltar() {
    }

    /** 星尘光环只能在末地举行，且祭坛中心展示台高度必须小于 5。 */
    public static boolean haloLocationValid(Level level, BlockPos center) {
        return level.dimension().equals(Level.END) && center.getY() <= HALO_MAX_CENTER_Y;
    }

    /** 核心物品是否为仪式核心。 */
    public static boolean isCore(ItemStack stack) {
        return definitionFor(stack) != null;
    }

    @Nullable
    public static Definition definitionFor(ItemStack stack) {
        for (Definition definition : DEFINITIONS) {
            if (definition.core().test(stack)) {
                return definition;
            }
        }
        return null;
    }

    /**
     * 以玩家点击的展示台为线索寻找祭坛：点击位置本身是中心，或属于某个完整祭坛的环绕位时返回成功。
     * 失败时返回最接近完整结构的诊断信息（优先使用点击位置自身的扫描结果）。
     */
    public static Result find(Level level, BlockPos clicked) {
        BlockPos clickedPos = clicked.immutable();
        Result herobrine = findHerobrineWithoutStructureCheck(level, clickedPos);
        if (herobrine != null) {
            return herobrine;
        }
        Result clickedFailure = null;
        Result otherFailure = null;
        Result herobrineRelatedFailure = null;
        for (BlockPos candidate : BlockPos.betweenClosed(
                clicked.offset(-MAX_RADIUS, -2, -MAX_RADIUS), clicked.offset(MAX_RADIUS, 0, MAX_RADIUS))) {
            if (!(level.getBlockEntity(candidate) instanceof DisplayPedestalBlockEntity pedestal)) {
                continue;
            }
            Definition definition = definitionFor(pedestal.getStoredItem());
            if (definition == null) {
                continue;
            }
            if (definition == HEROBRINE && !candidate.equals(clickedPos)
                    && !isHerobrineCornerPedestal(candidate, clickedPos)) {
                continue;
            }
            BlockPos center = candidate.immutable();
            Result result = check(level, center, definition);
            if (result.ok()) {
                Match match = result.match();
                if (center.equals(clickedPos) || match.pedestals().contains(clickedPos)) {
                    return result;
                }
                continue;
            }
            if (definition == HEROBRINE) {
                if (candidate.equals(clickedPos) || isHerobrineCornerPedestal(candidate, clickedPos)) {
                    if (herobrineRelatedFailure == null
                            || result.issues().size() < herobrineRelatedFailure.issues().size()) {
                        herobrineRelatedFailure = result;
                    }
                }
                continue;
            }
            if (center.equals(clickedPos)) {
                if (clickedFailure == null || result.issues().size() < clickedFailure.issues().size()) {
                    clickedFailure = result;
                }
            } else if (otherFailure == null || result.issues().size() < otherFailure.issues().size()) {
                otherFailure = result;
            }
        }
        Result failure = clickedFailure != null ? clickedFailure
                : herobrineRelatedFailure != null ? herobrineRelatedFailure : otherFailure;
        return failure != null ? failure : new Result(null, List.of());
    }

    /** 校验以 {@code center} 为中心的祭坛，返回匹配结果或诊断。 */
    public static Result check(Level level, BlockPos center, Definition definition) {
        Result best = null;
        for (int radius = definition.minRadius(); radius <= definition.maxRadius(); radius++) {
            List<Slot> slots = slots(definition, radius);
            List<Issue> issues = new ArrayList<>();
            List<BlockPos> found = new ArrayList<>();
            for (Slot slot : slots) {
                BlockPos pos = center.offset(slot.dx(), 0, slot.dz());
                if (definition == HEROBRINE) {
                    BlockPos pedestalPos = center.offset(slot.dx(), 2, slot.dz());
                    if (!(level.getBlockState(pedestalPos).getBlock() instanceof DisplayPedestalBlock)) {
                        issues.add(new Issue(pedestalPos, IssueKind.MISSING_PEDESTAL, slot.expectedKey()));
                        continue;
                    }
                    if (!(level.getBlockEntity(pedestalPos) instanceof DisplayPedestalBlockEntity pedestal)) {
                        issues.add(new Issue(pedestalPos, IssueKind.MISSING_PEDESTAL, slot.expectedKey()));
                        continue;
                    }
                    if (!slot.expected().test(pedestal.getStoredItem())) {
                        issues.add(new Issue(pedestalPos, IssueKind.WRONG_ITEM, slot.expectedKey()));
                        continue;
                    }
                    found.add(pedestalPos.immutable());
                    continue;
                }
                if (!(level.getBlockState(pos).getBlock() instanceof DisplayPedestalBlock)) {
                    issues.add(missingIssue(level, pos, slot.expectedKey()));
                    continue;
                }
                if (!(level.getBlockEntity(pos) instanceof DisplayPedestalBlockEntity pedestal)) {
                    issues.add(missingIssue(level, pos, slot.expectedKey()));
                    continue;
                }
                if (!slot.expected().test(pedestal.getStoredItem())) {
                    issues.add(new Issue(pos, IssueKind.WRONG_ITEM, slot.expectedKey()));
                    continue;
                }
                found.add(pos);
            }
            issues.addAll(checkBase(level, center, definition, radius));
            if (issues.isEmpty()) {
                return new Result(new Match(center.immutable(), definition, radius, List.copyOf(found)), List.of());
            }
            if (best == null || issues.size() < best.issues().size()) {
                best = new Result(null, List.copyOf(issues));
            }
        }
        return best != null ? best : new Result(null, List.of());
    }

    private static Result findHerobrineWithoutStructureCheck(Level level, BlockPos clicked) {
        if (!(level.getBlockEntity(clicked) instanceof DisplayPedestalBlockEntity clickedPedestal)) {
            return null;
        }
        if (definitionFor(clickedPedestal.getStoredItem()) == HEROBRINE) {
            return new Result(new Match(clicked, HEROBRINE, 2, herobrineCornerPedestals(clicked)), List.of());
        }
        if (!isHerobrineCornerPedestal(clicked.above(2), clicked)) {
            return null;
        }
        BlockPos center = clicked.below(2);
        if (!(level.getBlockEntity(center) instanceof DisplayPedestalBlockEntity centerPedestal)
                || definitionFor(centerPedestal.getStoredItem()) != HEROBRINE) {
            return null;
        }
        return new Result(new Match(center, HEROBRINE, 2, herobrineCornerPedestals(center)), List.of());
    }

    private static List<BlockPos> herobrineCornerPedestals(BlockPos center) {
        List<BlockPos> pedestals = new ArrayList<>();
        for (int dx : new int[] {-2, 2}) {
            for (int dz : new int[] {-2, 2}) {
                pedestals.add(center.offset(dx, 2, dz));
            }
        }
        return List.copyOf(pedestals);
    }

    /** 判断点击位置是否为中心展示台正上方的四角展示台之一。 */
    private static boolean isHerobrineCornerPedestal(BlockPos center, BlockPos clicked) {
        return clicked.getY() == center.getY() + 2
                && Math.abs(clicked.getX() - center.getX()) == 2
                && Math.abs(clicked.getZ() - center.getZ()) == 2;
    }

    /**
     * 槽位没有有效展示台时的诊断。若紧邻的格子有展示台，说明玩家只是摆偏了一格，
     * 此时报告放偏的坐标与正确坐标，避免玩家误以为结构描述有误。
     */
    private static Issue missingIssue(Level level, BlockPos expected, String expectedKey) {
        for (BlockPos nearby : BlockPos.betweenClosed(
                expected.offset(-1, -1, -1), expected.offset(1, 1, 1))) {
            if (nearby.equals(expected)) {
                continue;
            }
            if (level.getBlockState(nearby).getBlock() instanceof DisplayPedestalBlock) {
                return new Issue(nearby.immutable(), IssueKind.OFFSET_PEDESTAL,
                        expectedKey, expected.immutable());
            }
        }
        return new Issue(expected, IssueKind.MISSING_PEDESTAL, expectedKey);
    }

    /** 生成某个半径下的全部槽位。 */
    private static List<Slot> slots(Definition definition, int radius) {
        List<Slot> slots = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                boolean corner = dx != 0 && dz != 0;
                boolean onRing = Math.max(Math.abs(dx), Math.abs(dz)) == radius;
                // 只取四角与四边中点，半径 r 的环上其余空位不要求摆展示台
                boolean onCross = dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz);
                if (definition.slotMode() == SlotMode.CORNERS) {
                    if (!corner || Math.abs(dx) != radius) {
                        continue;
                    }
                    // Him 仪式按对角区分：同号对角放下界之星，异号对角放末影之眼
                    if (definition == HEROBRINE) {
                        slots.add(dx == dz
                                ? new Slot(dx, dz, definition.cornerItem(), definition.cornerKey())
                                : new Slot(dx, dz, definition.edgeItem(), definition.edgeKey()));
                        continue;
                    }
                    slots.add(new Slot(dx, dz, definition.cornerItem(), definition.cornerKey()));
                } else if (onRing && onCross) {
                    slots.add(corner
                            ? new Slot(dx, dz, definition.cornerItem(), definition.cornerKey())
                            : new Slot(dx, dz, definition.edgeItem(), definition.edgeKey()));
                }
            }
        }
        // 星尘光环在内圈八份虚无星尘之外，还要求四方半径 4 各放一份普通星尘。
        if (definition == HALO && radius == definition.maxRadius()) {
            for (int[] dir : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                slots.add(new Slot(dir[0] * HALO_OUTER_RADIUS, dir[1] * HALO_OUTER_RADIUS,
                        EMBERSTARS, "item.endbound_ember.emberstar"));
            }
        }
        return slots;
    }

    /** 校验底座层：底座半径固定时用定义值，跟随环半径时用当前半径。 */
    private static List<Issue> checkBase(Level level, BlockPos center, Definition definition, int radius) {
        int baseRadius = definition.baseFollowsRadius() ? radius : definition.baseRadius();
        if (definition == AMULET || definition == ANAHITA) {
            baseRadius = AMULET_BASE_RADIUS;
        }
        if (definition == HEROBRINE) {
            return checkHerobrineStructure(level, center);
        }
        BlockPos baseCenter = center.below();
        List<Issue> issues = new ArrayList<>();
        for (BlockPos base : BlockPos.betweenClosed(
                baseCenter.offset(-baseRadius, 0, -baseRadius), baseCenter.offset(baseRadius, 0, baseRadius))) {
            if (!definition.base().test(level, base, level.getBlockState(base))) {
                issues.add(new Issue(base.immutable(), IssueKind.BAD_BASE, definition.baseKey()));
            }
        }
        return issues;
    }

    private static List<Issue> checkHerobrineStructure(Level level, BlockPos center) {
        List<Issue> issues = new ArrayList<>();
        // 中心展示台必须放末影水晶
        if (!(level.getBlockEntity(center) instanceof DisplayPedestalBlockEntity centerPedestal)
                || !centerPedestal.getStoredItem().is(Items.END_CRYSTAL)) {
            issues.add(new Issue(center, IssueKind.WRONG_ITEM, "item.minecraft.end_crystal"));
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos pos = center.below().offset(dx, 0, dz);
                BlockState state = level.getBlockState(pos);
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                boolean cross = dx == 0 || dz == 0;
                boolean expected = corner ? state.is(Blocks.CRYING_OBSIDIAN)
                        : cross ? state.is(Blocks.GOLD_BLOCK)
                        : state.is(Blocks.NETHERRACK) || state.is(Blocks.GOLD_BLOCK);
                if (!expected) {
                    String key = corner ? "block.minecraft.crying_obsidian"
                            : cross ? "block.minecraft.gold_block" : "block.minecraft.netherrack";
                    issues.add(new Issue(pos, IssueKind.BAD_BASE, key));
                }
            }
        }
        for (int dx : new int[] {-2, 2}) {
            for (int dz : new int[] {-2, 2}) {
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    if (!level.getBlockState(pos).is(Blocks.CRYING_OBSIDIAN)) {
                        issues.add(new Issue(pos, IssueKind.BAD_STRUCTURE_BLOCK,
                                "block.minecraft.crying_obsidian"));
                    }
                }
            }
        }
        return issues;
    }

    /** 发光完整方块：任意发光且碰撞箱完整的方块，红石灯除外。 */
    private static boolean isLightFullBase(Level level, BlockPos pos, BlockState state) {
        return state.getLightEmission(level, pos) > 0
                && state.isCollisionShapeFullBlock(level, pos)
                && !state.is(Blocks.REDSTONE_LAMP);
    }

    /** 附魔书是否带有拂晓附魔。 */
    private static boolean hasDawnEnchantment(ItemStack stack) {
        if (!stack.is(Items.ENCHANTED_BOOK)) {
            return false;
        }
        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS,
                ItemEnchantments.EMPTY);
        for (var entry : enchantments.entrySet()) {
            if (entry.getKey().is(DawnEnchantment.KEY)) {
                return true;
            }
        }
        return false;
    }
}
