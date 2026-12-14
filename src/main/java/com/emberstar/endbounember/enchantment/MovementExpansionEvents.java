package com.emberstar.endbounember.enchantment;

import com.emberstar.endbounember.EndboundEmber;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** 移动和水下类拓展被动；只读取有效护甲槽中的最高拓展等级。 */
@EventBusSubscriber(modid = EndboundEmber.MODID)
public final class MovementExpansionEvents {
    private static final ResourceLocation DEPTH_STRIDER_SPEED = id("depth_strider_expansion_speed");
    private static final ResourceLocation FROST_WALKER_SPEED = id("frost_walker_expansion_speed");
    private static final ResourceLocation SOUL_SPEED = id("soul_speed_expansion_speed");
    private static final ResourceLocation SWIFT_SNEAK_SPEED = id("swift_sneak_expansion_speed");

    private MovementExpansionEvents() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EndboundEmber.MODID, path);
    }

    private static int level(LivingEntity entity, ProtectionExpansion.Type type) {
        return ProtectionExpansion.equippedLevel(entity, type);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void underwaterBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (!player.isEyeInFluid(FluidTags.WATER)) return;
        int aquaAffinity = level(player, ProtectionExpansion.Type.AQUA_AFFINITY);
        if (aquaAffinity > 0) {
            // 与效率、精准等其他订阅器的当前结果相乘，不覆盖其修改。
            event.setNewSpeed(event.getNewSpeed() * (1.0F + 0.2F * aquaAffinity));
        }
    }

    @SubscribeEvent
    public static void beforeMovement(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        // 服务端权威 + 本地玩家预测；远端客户端实体只接收原版属性同步。
        // 不引用客户端专属类，专用服务器也能安全加载此订阅器。
        if (entity.level().isClientSide && !(entity instanceof Player player && player.isLocalPlayer())) return;
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;

        boolean active = entity.isAlive() && !entity.isSpectator();
        // 使用实际支撑方块位置，不能用 blockPosition().below()：灵魂沙表面低于整格。
        BlockState supporting = entity.getBlockStateOn();
        boolean grounded = active && entity.onGround();
        AttributeInstance swimSpeed = entity.getAttribute(net.neoforged.neoforge.common.NeoForgeMod.SWIM_SPEED);
        if (swimSpeed != null) {
            updateSpeed(swimSpeed, DEPTH_STRIDER_SPEED, active && entity.isInWater()
                    ? level(entity, ProtectionExpansion.Type.DEPTH_STRIDER) : 0);
        }
        updateSpeed(speed, FROST_WALKER_SPEED, grounded && supporting.is(BlockTags.ICE)
                ? level(entity, ProtectionExpansion.Type.FROST_WALKER) : 0);
        updateSpeed(speed, SOUL_SPEED, grounded && (supporting.is(Blocks.SOUL_SAND) || supporting.is(Blocks.SOUL_SOIL))
                ? level(entity, ProtectionExpansion.Type.SOUL_SPEED) : 0);
        updateSpeed(speed, SWIFT_SNEAK_SPEED, active && entity.isCrouching()
                ? level(entity, ProtectionExpansion.Type.SWIFT_SNEAK) : 0);
    }

    private static void updateSpeed(AttributeInstance speed, ResourceLocation id, int level) {
        AttributeModifier previous = speed.getModifier(id);
        if (level <= 0) {
            if (previous != null) speed.removeModifier(id);
            return;
        }
        double amount = 0.05 * level;
        if (previous != null && Double.compare(previous.amount(), amount) == 0
                && previous.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) return;
        // 仅状态/等级改变才置脏并触发原版同步；稳定条件下不反复增删修饰符。
        if (previous != null) speed.removeModifier(id);
        speed.addTransientModifier(new AttributeModifier(id, amount,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    @SubscribeEvent
    public static void recoverUnderwaterAir(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide
                || !entity.isAlive() || entity.tickCount % 20 != 0
                || !entity.isEyeInFluid(FluidTags.WATER)) return;
        int respiration = level(entity, ProtectionExpansion.Type.RESPIRATION);
        if (respiration > 0 && entity.getAirSupply() < entity.getMaxAirSupply()) {
            // 在原版呼吸处理后额外恢复，每 20 tick 每级 1 点；不替换原版耗气逻辑。
            entity.setAirSupply((int) Math.min((long) entity.getMaxAirSupply(),
                    (long) entity.getAirSupply() + respiration));
        }
    }
}
