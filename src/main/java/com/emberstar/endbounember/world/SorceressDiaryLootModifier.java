package com.emberstar.endbounember.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

public final class SorceressDiaryLootModifier extends LootModifier {
    public static final MapCodec<SorceressDiaryLootModifier> CODEC = RecordCodecBuilder.mapCodec(
            instance -> codecStart(instance).apply(instance, SorceressDiaryLootModifier::new));

    public SorceressDiaryLootModifier(LootItemCondition[] conditions) { super(conditions); }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        // 全局修改器在根战利品表生成后执行，嵌套的晨曦模板表不会额外抽取日记。
        var origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null) return loot;
        String tablePath = context.getQueriedLootTableId().getPath();
        if (!tablePath.startsWith("chests/") && !tablePath.contains("/chests/")) return loot;
        if (context.getRandom().nextFloat() >= 0.35F) return loot;
        var level = context.getLevel();
        var pos = BlockPos.containing(origin);
        var manager = level.structureManager();
        StructureStart closest = null;
        long smallestVolume = Long.MAX_VALUE;
        for (var start : manager.startsForStructure(new ChunkPos(pos), structure -> true)) {
            if (!manager.structureHasPieceAt(pos, start)) continue;
            var box = start.getBoundingBox();
            long volume = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
            if (volume < smallestVolume) {
                closest = start;
                smallestVolume = volume;
            }
        }
        // 优先最小的真实结构；未知结构不回退到其复用的原版战利品表。
        if (closest != null) {
            var id = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(closest.getStructure());
            var entry = SorceressDiaries.forStructure(id.toString());
            if (entry != null) loot.add(SorceressDiaries.createDiary(entry));
        }
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() { return CODEC; }
}
