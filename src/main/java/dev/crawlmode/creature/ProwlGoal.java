package dev.crawlmode.creature;

import java.util.EnumSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;

final class ProwlGoal extends Goal {
    private static final double PACE = 0.8;
    private static final double CLOSE_ENOUGH = 4;
    private static final double LOSES_THE_TRAIL_BEYOND = 48;
    private static final int THINKS_EVERY = 30;
    private static final int GIVES_UP_AFTER = 45 * 20;

    private final CrawlCreature creature;
    private final ServerPlayer crawler;
    private int thinkAgainAt;

    ProwlGoal(CrawlCreature creature, ServerPlayer crawler) {
        this.creature = creature;
        this.crawler = crawler;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return creature.getTarget() == null && creature.tickCount < GIVES_UP_AFTER && crawler.level() == creature.level()
                && crawler.isAlive() && !crawler.isSpectator() && creature.mayChase(crawler.position())
                && creature.distanceTo(crawler) > CLOSE_ENOUGH && creature.distanceTo(crawler) < LOSES_THE_TRAIL_BEYOND;
    }

    @Override
    public void start() {
        thinkAgainAt = 0;
    }

    @Override
    public void tick() {
        if (creature.tickCount >= thinkAgainAt) {
            thinkAgainAt = creature.tickCount + THINKS_EVERY;
            creature.getNavigation().moveTo(crawler, PACE);
        }
    }

    @Override
    public void stop() {
        creature.getNavigation().stop();
    }
}
