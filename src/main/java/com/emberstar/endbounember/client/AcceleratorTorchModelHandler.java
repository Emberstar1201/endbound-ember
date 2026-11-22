package com.emberstar.endbounember.client;

import com.emberstar.endbounember.EndboundEmber;

import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * 在模型烘焙结束时给加速火把的所有变体（含物品栏模型）套上可切换贴图的包装。
 * <p>高清贴图放在 textures/item 下会自动被 blocks 图集收录，不需要额外注册。</p>
 */
public final class AcceleratorTorchModelHandler {
    /** 烘焙模型的实际路径，包含方块模型、墙面模型和物品模型。 */
    private static final ResourceLocation TORCH_MODEL_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "block/accelerator_torch");
    private static final ResourceLocation TORCH_WALL_MODEL_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "block/accelerator_torch_wall");
    private static final ResourceLocation TORCH_ITEM_MODEL_ID =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "item/accelerator_torch");
    private static final ResourceLocation HIGH_RESOLUTION_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "item/accelerator_torch_64");

    private AcceleratorTorchModelHandler() {
    }

    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        TextureAtlasSprite blockSprite = event.getTextureGetter()
                .apply(new Material(TextureAtlas.LOCATION_BLOCKS, HIGH_RESOLUTION_TEXTURE));
        TextureAtlasSprite itemSprite = event.getTextureGetter()
                .apply(new Material(TextureAtlas.LOCATION_BLOCKS, HIGH_RESOLUTION_TEXTURE));
        // 贴图缺失时保持原模型，避免整把火把变成紫黑方块。
        if (isMissing(blockSprite) || isMissing(itemSprite)) {
            return;
        }
        event.getModels().replaceAll((location, model) -> {
            if (!isAcceleratorTorch(location)) {
                return model;
            }
            return isItemModel(location)
                    ? new TorchModelWrapper(model, itemSprite)
                    : new TorchModelWrapper(model, blockSprite);
        });
    }

    private static boolean isAcceleratorTorch(ModelResourceLocation location) {
        ResourceLocation id = location.id();
        String path = id.getPath();
        return id.equals(ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, "accelerator_torch"))
                || path.equals(TORCH_MODEL_ID.getPath()) || path.equals(TORCH_WALL_MODEL_ID.getPath())
                || path.equals(TORCH_ITEM_MODEL_ID.getPath());
    }

    private static boolean isItemModel(ModelResourceLocation location) {
        return location.variant().equals("inventory");
    }

    private static boolean isMissing(TextureAtlasSprite sprite) {
        return sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation());
    }
}
