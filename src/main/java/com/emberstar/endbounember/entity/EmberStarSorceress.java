package com.emberstar.endbounember.entity;

import java.util.UUID;

import com.emberstar.endbounember.world.ChronoAnchorSavedData;
import com.emberstar.endbounember.world.TimeTurbulenceLevels;
import com.emberstar.endbounember.world.SorceressDialogue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 星尘魔女的实体实现，包含自然个体与钟塔常驻个体。 */
public class EmberStarSorceress extends Mob {
    public static final int LIFETIME_TICKS = 100;
    /** 自然刷新标记：由服务端生成逻辑写入，指令召唤的个体不会带有此标记 */
    private static final String NATURAL_TAG = "EndboundEmberNaturalSorceress";
    private static final String TOWER_OWNER_TAG = "EndboundEmberTowerOwner";

    /** 是否为自然刷新的个体（指令召唤的返回 false） */
    public boolean isNaturalSpawn() {
        return this.getPersistentData().getBoolean(NATURAL_TAG);
    }

    /** 标记为自然刷新，成就判定只认这种个体 */
    public void markNaturalSpawn() {
        this.getPersistentData().putBoolean(NATURAL_TAG, true);
    }

    /** 服务端校验实体主人、维度主人和存档 UUID。客户端返回 false。 */
    public boolean isTowerResident() {
        UUID owner = towerOwner();
        return owner != null && level() instanceof ServerLevel level
                && TimeTurbulenceLevels.ownerOf(level).filter(owner::equals).isPresent()
                && getUUID().equals(ChronoAnchorSavedData.get(level).residentId());
    }

    @Nullable
    public UUID towerOwner() {
        return getPersistentData().hasUUID(TOWER_OWNER_TAG) ? getPersistentData().getUUID(TOWER_OWNER_TAG) : null;
    }

    public void markTowerResident(UUID owner) {
        getPersistentData().putUUID(TOWER_OWNER_TAG, owner);
        getPersistentData().remove(NATURAL_TAG);
    }

    public EmberStarSorceress(EntityType<? extends EmberStarSorceress> type, Level level) {
        super(type, level);
        this.setNoAi(true);
        this.setNoGravity(true);
        this.setInvulnerable(true);
        this.noPhysics = true;
        this.setPersistenceRequired();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer && isTowerResident()) {
            if (hand == InteractionHand.MAIN_HAND) {
                SorceressDialogue.interact(serverPlayer, this);
            }
            return InteractionResult.CONSUME;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    protected void registerGoals() {
        // 无主动移动、索敌或攻击目标。
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(net.minecraft.world.entity.Entity entity) {
        // 无碰撞。
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public void kill() {
        // 防止 /kill 或其他直接 kill 调用提前移除实体；奖励流程由服务端事件控制。
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(0.0D, 0.0D, 0.0D);
        this.setNoGravity(true);
    }
}
