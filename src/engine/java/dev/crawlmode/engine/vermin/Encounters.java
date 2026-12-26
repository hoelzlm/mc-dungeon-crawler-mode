package dev.crawlmode.engine.vermin;

import dev.crawlmode.engine.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntUnaryOperator;

public final class Encounters {
    public static final int LOOKS_EVERY_TICKS = Clock.TICKS_PER_SECOND;
    public static final double NEAR = 40;
    public static final double FORGOTTEN_BEYOND = 56;
    public static final int IDLE_AFTER_SECONDS = 20;

    static final double DUE = 70;
    static final double PRICE_OF_EACH = 32;
    static final double ON_ARRIVAL = 45;
    static final double PER_SECOND = 1;
    static final double PER_BLOCK = 1.25;
    static final int GRACE_SECONDS = 10;
    static final int BREATHER_SECONDS = 8;
    private static final int NO_PLACE_SECONDS = 3;
    private static final double FASTEST_BLOCKS_PER_SECOND = 4;
    private static final double A_JUMP = 24;
    private static final double A_WAY = 4;
    private static final double COMPANY_WITHIN = 24;
    private static final double EACH_MORE_IN_COMPANY = 0.25;
    private static final int MOST_NEAR_ONE = 4;
    private static final int MOST_NEAR_A_CROWD = 8;
    private static final int MOST_ON_A_FLOOR_FOR_ONE = 6;
    private static final int MORE_ON_A_FLOOR_FOR_EACH = 3;
    private static final int MOST_ON_A_FLOOR = 24;

    private static final class Trail {
        private int floor;
        private Lookout last;
        private long lookedAt;
        private double budget;
        private long quietUntil;
        private Lookout setOffFrom;
        private long movedAt;
    }

    private final Clock clock;
    private final VerminAmount amount;
    private final VerminKinds kinds;
    private final IntUnaryOperator random;
    private final Map<UUID, Trail> trails = new HashMap<>();

    public Encounters(Clock clock, VerminAmount amount, VerminKinds kinds, IntUnaryOperator random) {
        this.clock = clock;
        this.amount = amount;
        this.kinds = kinds;
        this.random = random;
    }

    public static double crowd(int crawlers) {
        return 1 + EACH_MORE_IN_COMPANY * (Math.max(1, crawlers) - 1);
    }

    public Optional<Pack> look(UUID crawler, int floor, Lookout seen) {
        if (amount == VerminAmount.NONE) {
            return Optional.empty();
        }
        long now = clock.nowTicks();
        Trail trail = trails.get(crawler);
        if (trail == null || trail.floor != floor) {
            trails.put(crawler, arrivedOn(floor, seen, now));
            return Optional.empty();
        }
        double seconds = (double) (now - trail.lookedAt) / Clock.TICKS_PER_SECOND;
        double covered = seen.distanceTo(trail.last);
        boolean cameBack = seconds > GRACE_SECONDS || covered > A_JUMP;
        trail.last = seen;
        trail.lookedAt = now;
        if (cameBack) {
            arrive(trail, now);
            return Optional.empty();
        }
        if (seen.distanceTo(trail.setOffFrom) >= A_WAY) {
            trail.setOffFrom = seen;
            trail.movedAt = now;
        }
        if (seen.fighting()) {
            letRest(trail, now);
            return Optional.empty();
        }
        if (seen.sheltered() || now - trail.movedAt > IDLE_AFTER_SECONDS * Clock.TICKS_PER_SECOND) {
            return Optional.empty();
        }
        int company = companyOf(trail, now).size();
        double earned = PER_SECOND * seconds + PER_BLOCK * Math.min(covered, FASTEST_BLOCKS_PER_SECOND * seconds);
        trail.budget = Math.min(DUE, trail.budget + earned * amount.pace() * crowd(company) / company);
        if (trail.budget < DUE || now < trail.quietUntil || !seen.isOnTheGround()) {
            return Optional.empty();
        }
        int room = Math.min(mostNear(company) - seen.near(), mostOnAFloor(floor) - seen.onFloor());
        return room <= 0 ? Optional.empty() : kinds.pick(floor, random)
                .map(kind -> new Pack(kind, Math.min(room, 1 + random.applyAsInt(kind.most()))));
    }

    private static Trail arrivedOn(int floor, Lookout seen, long now) {
        Trail trail = new Trail();
        trail.floor = floor;
        trail.last = seen;
        trail.lookedAt = now;
        trail.budget = ON_ARRIVAL;
        arrive(trail, now);
        return trail;
    }

    private static void arrive(Trail trail, long now) {
        trail.setOffFrom = trail.last;
        trail.movedAt = now - (IDLE_AFTER_SECONDS + 1) * Clock.TICKS_PER_SECOND;
        quieten(trail, now, GRACE_SECONDS);
    }

    private void letRest(Trail trail, long now) {
        List<Trail> company = companyOf(trail, now);
        double seconds = BREATHER_SECONDS / Math.max(1, amount.pace()) / crowd(company.size());
        company.forEach(mate -> quieten(mate, now, seconds));
    }

    private static void quieten(Trail trail, long now, double seconds) {
        trail.quietUntil = Math.max(trail.quietUntil, now + Math.round(seconds * Clock.TICKS_PER_SECOND));
    }

    private List<Trail> companyOf(Trail trail, long now) {
        return trails.values().stream().filter(other -> other == trail || other.floor == trail.floor
                && now - other.lookedAt <= 2L * LOOKS_EVERY_TICKS && other.last.distanceTo(trail.last) <= COMPANY_WITHIN).toList();
    }

    private int mostNear(int company) {
        return amount.capped(Math.min(MOST_NEAR_A_CROWD, MOST_NEAR_ONE + company - 1));
    }

    private int mostOnAFloor(int floor) {
        long crawlers = trails.values().stream().filter(trail -> trail.floor == floor).count();
        return amount.capped((int) Math.min(MOST_ON_A_FLOOR, MOST_ON_A_FLOOR_FOR_ONE + MORE_ON_A_FLOOR_FOR_EACH * (crawlers - 1)));
    }

    public void released(UUID crawler, int number) {
        Trail trail = trails.get(crawler);
        if (trail == null) {
            return;
        }
        trail.budget -= number * PRICE_OF_EACH;
        if (number > 0) {
            letRest(trail, clock.nowTicks());
        } else {
            quieten(trail, clock.nowTicks(), NO_PLACE_SECONDS);
        }
    }

    public void disturbed(UUID crawler) {
        Trail trail = trails.get(crawler);
        if (trail != null) {
            letRest(trail, clock.nowTicks());
        }
    }

    public void forget(UUID crawler) {
        trails.remove(crawler);
    }

    public void forgetAll() {
        List.copyOf(trails.keySet()).forEach(this::forget);
    }
}
