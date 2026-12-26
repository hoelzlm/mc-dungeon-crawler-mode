package dev.crawlmode.creature;

import dev.crawlmode.engine.cold.Gaze;
import java.util.stream.IntStream;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

final class StalkGoal extends MeleeAttackGoal {
    private static final double BACKS_OFF_WITHIN = 5;
    private static final double COMES_NO_CLOSER_THAN = 7;
    private static final double CORNERED = 2;
    private static final int STEP_BACK = 7;
    private static final int STEP_BACK_HEIGHT = 2;
    private static final double STRAYS_BY = 0.5;
    private static final int HOLDS_ITS_TEMPER = 10;

    private final CrawlCreature hound;
    private int watchedFor;
    private int lastBite;

    StalkGoal(CrawlCreature hound) {
        super(hound, 1.15, true);
        this.hound = hound;
    }

    @Override
    public boolean canUse() {
        return super.canUse() || canContinueToUse() && isWatchedBy(hound.getTarget());
    }

    @Override
    public void tick() {
        LivingEntity target = hound.getTarget();
        if (target == null) {
            return;
        }
        if (hound.getLastHurtMobTimestamp() != lastBite) {
            lastBite = hound.getLastHurtMobTimestamp();
            watchedFor = 0;
        }
        watchedFor = isWatchedBy(target) ? watchedFor + 1 : 0;
        if (Gaze.holdsBack(watchedFor) && hound.distanceTo(target) > CORNERED) {
            keepAway(target);
        } else {
            super.tick();
        }
    }

    private boolean isWatchedBy(LivingEntity target) {
        Vec3 look = target.getLookAngle();
        Vec3 way = hound.position().subtract(target.position());
        return Gaze.isOn(look.x, look.z, way.x, way.z) && hound.getSensing().hasLineOfSight(target);
    }

    private void keepAway(LivingEntity target) {
        CreatureCombat.hush(hound, HOLDS_ITS_TEMPER);
        hound.getLookControl().setLookAt(target, 30, 30);
        double away = hound.distanceTo(target);
        if (watchedFor == 1) {
            hound.getNavigation().stop();
        }
        if (away > COMES_NO_CLOSER_THAN) {
            hound.getNavigation().moveTo(target, 1);
        } else if (away > BACKS_OFF_WITHIN) {
            hound.getNavigation().stop();
        } else if (hound.getNavigation().isDone()) {
            Vec3 back = DefaultRandomPos.getPosAway(hound, STEP_BACK, STEP_BACK_HEIGHT, target.position());
            Path path = back == null ? null : hound.getNavigation().createPath(back.x, back.y, back.z, 0);
            if (path != null && leadsAway(path, target)) {
                hound.getNavigation().moveTo(path, 1.2);
            }
        }
    }

    private boolean leadsAway(Path path, LivingEntity target) {
        double closest = hound.distanceTo(target) - STRAYS_BY;
        return IntStream.range(0, path.getNodeCount())
                .allMatch(step -> path.getEntityPosAtNode(hound, step).distanceTo(target.position()) >= closest);
    }
}
