package com.emberstar.endbounember.client;

import com.emberstar.endbounember.Config;
import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.SpearCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * 晨曦长矛高清模型支持。
 * <p>SpearBackport 在物品栏、掉落物与展示框视角会绕过物品覆盖模型，直接绘制基础模型，
 * 因此这里把高清物品模型额外注册为独立烘焙模型，并按配置在 {@code ItemModelShaper} 里替换。</p>
 */
public final class DawnSpearModelHandler {
    private static final ModelResourceLocation HIGH_RESOLUTION_MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "item/dawn_spear_x64"));

    private DawnSpearModelHandler() {
    }

    public static void registerAdditionalModel(ModelEvent.RegisterAdditional event) {
        event.register(HIGH_RESOLUTION_MODEL);
    }

    /** 高清开启时返回晨曦长矛的高清物品栏模型，否则返回 {@code null} 表示保持原模型。 */
    public static BakedModel highResolutionInInventory(ItemStack stack) {
        if (!Config.HIGH_RESOLUTION_FLAME_PARTICLES.get() || !stack.is(SpearCompat.DAWN_SPEAR.get())) {
            return null;
        }
        var manager = Minecraft.getInstance().getModelManager();
        BakedModel model = manager.getModel(HIGH_RESOLUTION_MODEL);
        return model == manager.getMissingModel() ? null : model;
    }
}
