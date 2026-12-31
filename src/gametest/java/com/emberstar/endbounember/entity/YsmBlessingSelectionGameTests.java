package com.emberstar.endbounember.entity;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.tlm.SorceressYsmModelPack;
import com.emberstar.endbounember.compat.ysm.YsmBlessingModel;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EndboundEmber.MODID)
@PrefixGameTestTemplate(false)
public final class YsmBlessingSelectionGameTests {
    private static final String GENERATED = SorceressYsmModelPack.DISPLAY_NAME;

    @GameTest(template = "girl_combat")
    public static void originalPackKeepsNativeTextureAndOutfits(GameTestHelper helper) throws Exception {
        Map<String, Info> loaded = new LinkedHashMap<>();
        loaded.put("exported", info(GENERATED, "default", true));
        loaded.put("original", info("§9星荧", "native/skin.png", true));
        loaded.put("unrelated", info("Other Maid", "other", true));
        var selected = YsmBlessingModel.selectLoaded(loaded, GENERATED, "default").orElseThrow();
        helper.assertTrue("original".equals(selected.id()), "Loaded original must take priority over reduced export");
        helper.assertTrue("native/skin.png".equals(selected.texture()), "Use actual native texture key, not assumed default");
        helper.assertTrue("§9星荧".equals(selected.name()), "Keep original descriptor for native wheel");
        helper.succeed();
    }

    @GameTest(template = "girl_combat")
    public static void missingOriginalFallsBackOnlyToReadyExport(GameTestHelper helper) throws Exception {
        var loaded = Map.of("broken", info("星荧", "skin", false), "exported", info(GENERATED, "default", true));
        helper.assertTrue("exported".equals(YsmBlessingModel.selectLoaded(loaded, GENERATED, "default").orElseThrow().id()),
                "Incomplete original must not block loaded export");
        helper.assertTrue(YsmBlessingModel.selectLoaded(Map.of("other", info("Other Maid", "default", true)), GENERATED, "default").isEmpty(),
                "Unrelated model must never be auto-selected");
        helper.assertTrue(YsmBlessingModel.selectLoaded(Map.of(), GENERATED, "default").isEmpty(), "Empty registry must keep Gecko");
        helper.succeed();
    }

    private static Info info(String name, String texture, boolean ready) {
        return new Info(new Descriptor(new Metadata(name)), new Player(ready ? new Object() : null, texture));
    }

    // Minimal public interface fixtures: these names mirror only the pinned registry accessors.
    public record Metadata(String name) {
        public String oOo0OO0O0o000OO0O000oo0o() { return name; }
    }
    public record Descriptor(Metadata metadata) {
        public Metadata oOo0OO0O0o000OO0O000oo0o() { return metadata; }
    }
    public record Info(Descriptor descriptor, Player player) {
        public Descriptor O0o0OoOOooOo0O0OOoo0Oo00() { return descriptor; }
        public Player oOo0OO0O0o000OO0O000oo0o() { return player; }
    }
    public record Player(Object geometry, String texture) {
        public Object oOo0OO0O0o000OO0O000oo0o() { return geometry; }
        public String ooOooOO0oO00o00o0o0oOOoO() { return texture; }
        public Map<String, Object> oOOO00ooO0oOOoOOo0OoOOOo() { return Map.of(texture, new Object()); }
    }
}
