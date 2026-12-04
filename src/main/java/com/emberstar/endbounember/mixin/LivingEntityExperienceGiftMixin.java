package com.emberstar.endbounember.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.emberstar.endbounember.enchantment.ExperienceGiftEnchantment;
import com.emberstar.endbounember.entity.DawnArrowEntity;
import com.emberstar.endbounember.entity.ZombieGirl;
import com.emberstar.endbounember.item.DawnBreakBowItem;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.event.EventHooks;

@Mixin(LivingEntity.class)
public abstract class LivingEntityExperienceGiftMixin {
    @Shadow
    protected abstract boolean isAlwaysExperienceDropper();

    @Shadow
    protected abstract void dropExperience(Entity killer);

    @Redirect(
            method = "dropAllDeathLoot(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;dropExperience(Lnet/minecraft/world/entity/Entity;)V"))
    private void endboundEmber$dropGiftExperience(LivingEntity entity, Entity killer, ServerLevel level,
            DamageSource source) {
        // 仅少女的黎明箭快照武器带经验馈赠时接管，其他击杀完全交给原版。
        ItemStack weapon = source.getWeaponItem();
        if (!(killer instanceof ZombieGirl)
                || !(source.getDirectEntity() instanceof DawnArrowEntity)
                || weapon == null
                || !(weapon.getItem() instanceof DawnBreakBowItem)
                || ExperienceGiftEnchantment.levelOf(weapon) <= 0) {
            this.dropExperience(killer);
            return;
        }

        // 复用原版消耗标记、常驻掉落器、经验资格和 doMobLoot 规则，仅免去最近玩家命中门槛。
        if (entity.wasExperienceConsumed()
                || !(this.isAlwaysExperienceDropper()
                        || entity.shouldDropExperience() && level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT))) {
            return;
        }

        int baseExperience = entity.getExperienceReward(level, killer);
        if (baseExperience <= 0) return;

        int reward = ExperienceGiftEnchantment.addGiftBonus(baseExperience);
        reward = EventHooks.getExperienceDrop(entity, null, reward);
        ExperienceOrb.award(level, entity.position(), reward);
    }
}
