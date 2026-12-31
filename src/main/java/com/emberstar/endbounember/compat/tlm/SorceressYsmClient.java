package com.emberstar.endbounember.compat.tlm;

import com.emberstar.endbounember.EndboundEmber;
import com.emberstar.endbounember.compat.ysm.YsmAdapter;
import com.emberstar.endbounember.compat.ysm.YsmBlessingModel;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.network.message.YsmMaidModelPackage;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Select through TLM so its native wheel and server-side roaming-variable sync agree. */
final class SorceressYsmClient {
    private static boolean registered;
    private static final WeakHashMap<EntityMaid, String> fallback = new WeakHashMap<>();
    private static final Set<EntityMaid> requested = Collections.newSetFromMap(new WeakHashMap<>());

    static void register() {
        if (registered || !YsmAdapter.isLoaded()) return;
        registered = true;
        NeoForge.EVENT_BUS.addListener(SorceressYsmClient::tick);
    }

    private static void tick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof EntityMaid maid) || !maid.level().isClientSide()) return;
        boolean eligible = SorceressSoulCharm.MODEL_ID.equals(maid.getModelId());
        if (!eligible) {
            fallback.remove(maid);
            return;
        }
        var ready = YsmBlessingModel.find(SorceressYsmModelPack.DISPLAY_NAME, SorceressYsmModelPack.TEXTURE);
        String hidden = fallback.get(maid);
        if (hidden != null && !hidden.equals(maid.getYsmModelId())) {
            fallback.remove(maid);
            hidden = null;
        }
        if (maid.isYsmModel() && !YsmBlessingModel.isAvailable(maid.getYsmModelId())
                && YsmBlessingModel.isXingying(maid.getYsmModelName().getString(), SorceressYsmModelPack.DISPLAY_NAME)) {
            fallback.put(maid, maid.getYsmModelId());
            maid.setIsYsmModel(false);
            return;
        }
        if (hidden != null && YsmBlessingModel.isAvailable(hidden)) {
            maid.setIsYsmModel(true);
            fallback.remove(maid);
        }
        if (ready.isEmpty()) return;
        // Existing YSM and manually chosen models are never replaced. Request only once per entity.
        var player = Minecraft.getInstance().player;
        if (maid.isYsmModel() || hidden != null || player == null || !maid.isOwnedBy(player) || !requested.add(maid)) return;
        var target = ready.get();
        EndboundEmber.LOGGER.info("Requesting native Xingying YSM selection for maid {}: {}", maid.getUUID(), target.id());
        // The native server handler checks ownership and TLM's model-change permission.
        PacketDistributor.sendToServer(new YsmMaidModelPackage(maid.getId(), target.id(), target.texture(), Component.literal(target.name())));
    }
}
