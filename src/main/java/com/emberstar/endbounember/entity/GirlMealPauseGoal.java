package com.emberstar.endbounember.entity;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;

/** Pauses walking for the cosmetic eating animation; combat and emergencies can interrupt it. */
final class GirlMealPauseGoal extends Goal {
    private final ZombieGirl girl;

    GirlMealPauseGoal(ZombieGirl girl) {
        this.girl = girl;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override public boolean canUse() { return girl.isEatingMeal() && !girl.hasHandCrankJob(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void start() { girl.getNavigation().stop(); }
    @Override public void tick() { girl.getNavigation().stop(); }
}
