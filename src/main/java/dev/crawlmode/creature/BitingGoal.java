package dev.crawlmode.creature;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

final class BitingGoal extends MeleeAttackGoal {
    private static final int BETWEEN_BITES_OF_VERMIN = 40;
    private static final int BETWEEN_BITERS = 30;

    private final CrawlCreature creature;
    private int nextBite;

    BitingGoal(CrawlCreature creature) {
        super(creature, 1, true);
        this.creature = creature;
    }

    @Override
    protected boolean isTimeToAttack() {
        return super.isTimeToAttack() && creature.tickCount >= nextBite && !isAnothersTurn();
    }

    private boolean isAnothersTurn() {
        LivingEntity victim = creature.getTarget();
        LivingEntity last = victim == null ? null : victim.getLastHurtByMob();
        return last != null && Allegiance.isVermin(creature) && Allegiance.isVermin(last)
                && victim.tickCount - victim.getLastHurtByMobTimestamp() < BETWEEN_BITERS;
    }

    @Override
    protected void resetAttackCooldown() {
        super.resetAttackCooldown();
        nextBite = Allegiance.isVermin(creature) ? creature.tickCount + BETWEEN_BITES_OF_VERMIN : 0;
    }
}
