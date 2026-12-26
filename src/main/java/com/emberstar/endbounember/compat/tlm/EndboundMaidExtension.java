package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.EndboundEmber;
import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;
import com.github.tartaricacid.touhoulittlemaid.item.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.EntityMaidRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.GeckoEntityMaidRenderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 车万女仆扩展入口：由女仆模组通过注解扫描实例化，把本模组饰品注册为女仆可佩戴的饰品。
 */
@LittleMaidExtension
public final class EndboundMaidExtension implements ILittleMaid {
    @Override
    public void bindMaidBauble(BaubleManager manager) {
        bind(manager, EndboundEmber.LIFE_STAR.get());
        bind(manager, EndboundEmber.ENHANCED_LIFE_STAR.get());
        bind(manager, EndboundEmber.END_STAR.get());
        bind(manager, EndboundEmber.OCEAN_STAR.get());
        bind(manager, EndboundEmber.STARLIGHT_STAR.get());
        bind(manager, EndboundEmber.VOID_STAR.get());
        bind(manager, EndboundEmber.STARDUST_CORD_BRACELET.get());
        bind(manager, EndboundEmber.DAWN_AMULET.get());
        bind(manager, EndboundEmber.ANAHITA_FIRSTLIGHT_LIDDELL.get());
        // 光环被动效果由通用事件统一结算，饰品舱这里只绑定佩戴资格。
        bind(manager, EndboundEmber.STARDUST_WITCH_HALO.get());
        bind(manager, EndboundEmber.TIME_HALO.get());
        bind(manager, EndboundEmber.LIFE_HALO.get());
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void addAdditionMaidLayer(EntityMaidRenderer renderer, EntityRendererProvider.Context context) {
        renderer.addLayer(new MaidHaloLayers.Default(renderer));
        SorceressMaidRenderer.register(context);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void addAdditionGeckoMaidLayer(GeckoEntityMaidRenderer<? extends Mob> renderer,
            EntityRendererProvider.Context context) {
        renderer.addGeoLayerRenderer(new MaidHaloLayers.Geo<>(renderer));
    }

    private static void bind(BaubleManager manager, Item item) {
        manager.bind(item, new MaidTrinketBauble(item));
    }
}
