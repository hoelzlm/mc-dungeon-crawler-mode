package dev.crawlmode.creature;

import dev.crawlmode.engine.faction.Ability;
import dev.crawlmode.engine.faction.AbilityKind;
import dev.crawlmode.engine.faction.Leap;
import dev.crawlmode.engine.faction.Stride;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

final class Maneuvers {
    private static final double SHORT_OF_THE_TARGET = 0.6;
    private static final double HIGHEST_STEP = 1.5;
    private static final double DEEPEST_DROP = -3;
    private static final double LANDING_PUSH = 0.6;
    private static final double DIVE_REACH = 0.35;
    private static final double DIVE_PUSH = 0.5;
    private static final double SKIMS_ABOVE = 0.4;
    private static final double ON_THE_FLOOR = 0.5;
    private static final double STEPS_OFF = 0.3;
    private static final double HOPS = 0.42;

    private final Mob mob;
    private final Set<UUID> struck = new HashSet<>();
    private Leap leap = new Leap(0, 0, 1);
    private Vec3 heading = Vec3.ZERO;
    private double lowest;
    private int step;
    private boolean leapt;
    private int landsAt;

    Maneuvers(Mob mob) {
        this.mob = mob;
    }

    void strike(ServerLevel level, Ability ability) {
        step = 0;
        struck.clear();
        LivingEntity target = mob.getTarget();
        Vec3 aim = target == null ? mob.position().add(mob.getLookAngle().scale(ability.maxRange() / 2)) : target.position();
        switch (ability.kind()) {
            case LEAP -> {
                leapt = true;
                landsAt = mob.tickCount + ability.active();
                Vec3 path = aim.subtract(mob.position());
                Vec3 flat = path.multiply(1, 0, 1);
                double distance = Math.max(0, flat.length() - SHORT_OF_THE_TARGET);
                leap = Leap.to(distance, Math.clamp(path.y, DEEPEST_DROP, HIGHEST_STEP), distance / ability.active(), ability.active());
                heading = flat.normalize();
                sustain(level, ability);
            }
            case DIVE -> {
                Vec3 centre = target == null ? aim : target.getBoundingBox().getCenter();
                heading = centre.subtract(mob.getBoundingBox().getCenter()).normalize();
                lowest = aim.y + SKIMS_ABOVE;
                sustain(level, ability);
            }
            default -> throw new IllegalArgumentException(ability.kind() + " is no maneuver");
        }
    }

    void sustain(ServerLevel level, Ability ability) {
        mob.getNavigation().stop();
        if (ability.kind() == AbilityKind.LEAP) {
            leap(level, ability);
        } else {
            dive(level, ability);
        }
        step++;
    }

    void stepDown(double floor, Supplier<Optional<Vec3>> clear) {
        if (!leapt || mob.tickCount <= landsAt || !mob.onGround()) {
            return;
        }
        if (mob.getY() < floor + ON_THE_FLOOR) {
            leapt = false;
            return;
        }
        clear.get().ifPresent(spot -> {
            Stride stride = Stride.towards(spot.x - mob.getX(), spot.z - mob.getZ(), STEPS_OFF);
            mob.setDeltaMovement(stride.x(), mob.horizontalCollision ? HOPS : mob.getDeltaMovement().y, stride.z());
        });
    }

    private void leap(ServerLevel level, Ability ability) {
        boolean lands = step == ability.active() - 1;
        if (lands) {
            for (LivingEntity victim : AbilityStrikes.foesIn(level, mob, mob.getBoundingBox().inflate(ability.radius(), 0.5, ability.radius()))) {
                AbilityStrikes.push(level, mob, ability, victim, ability.damage(), LANDING_PUSH);
            }
            AbilityStrikes.particles(level, ability, mob.position().add(0, 0.1, 0), 16, ability.radius() / 2, 0.05);
        }
        mob.setDeltaMovement(heading.x * leap.forward(), leap.riseAt(step), heading.z * leap.forward());
        mob.resetFallDistance();
        faceHeading();
    }

    private void dive(ServerLevel level, Ability ability) {
        double drop = mob.getY() <= lowest ? Math.max(0, heading.y) : heading.y;
        mob.setDeltaMovement(heading.x * ability.speed(), drop * ability.speed(), heading.z * ability.speed());
        faceHeading();
        AbilityStrikes.particles(level, ability, mob.getBoundingBox().getCenter(), 1, 0.1, 0.01);
        for (LivingEntity victim : AbilityStrikes.foesIn(level, mob, mob.getBoundingBox().inflate(DIVE_REACH))) {
            if (struck.add(victim.getUUID())) {
                AbilityStrikes.push(level, mob, ability, victim, ability.damage(), DIVE_PUSH);
            }
        }
    }

    private void faceHeading() {
        mob.setYRot((float) Math.toDegrees(Math.atan2(-heading.x, heading.z)));
        mob.yBodyRot = mob.getYRot();
        mob.yHeadRot = mob.getYRot();
    }
}
