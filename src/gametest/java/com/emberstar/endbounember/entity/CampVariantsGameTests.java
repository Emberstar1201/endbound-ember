package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.world.CampTemplates;
import com.emberstar.endbounember.world.FixedTemplateStructurePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class CampVariantsGameTests {
    @GameTest(template = "girl_combat")
    public static void campVariantsKeepDimensionsAndTerrainRules(GameTestHelper h) {
        var manager = h.getLevel().getStructureManager();
        for (var id : new net.minecraft.resources.ResourceLocation[]{CampTemplates.BASE, CampTemplates.VARIANT}) {
            var template = manager.get(id).orElseThrow();
            int height = id.equals(CampTemplates.BASE) ? 45 : 9;
            h.assertTrue(template.getSize().getX() == 37 && template.getSize().getY() == height && template.getSize().getZ() == 37,
                    "Imported template dimensions must remain intact: " + id);
            var piece = new FixedTemplateStructurePiece(manager, id, new BlockPos(0, 60, 0));
            h.assertTrue(piece.getTerrainAdjustment() == TerrainAdjustment.BEARD_THIN,
                    "Both camp appearances must use the original ground transition");
            h.assertTrue(piece.getBeardifierBox().minY() == 62 && piece.getBeardifierBox().maxY() == 62,
                    "Both camp appearances retain the same relative ground layer");
        }
        var first = RandomSource.create(48192);
        var second = RandomSource.create(48192);
        int base = 0;
        for (int i = 0; i < 1000; i++) {
            var selected = CampTemplates.choose(first);
            h.assertTrue(selected.equals(CampTemplates.choose(second)), "Selection must be reproducible for world generation");
            h.assertTrue(CampTemplates.isCamp(selected), "Every selected template must receive camp processing");
            if (selected.equals(CampTemplates.BASE)) base++;
        }
        h.assertTrue(base > 400 && base < 600, "Both appearances should be selected at equal weight");
        h.succeed();
    }
}
