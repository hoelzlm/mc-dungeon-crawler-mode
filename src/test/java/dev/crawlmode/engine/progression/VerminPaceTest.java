package dev.crawlmode.engine.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.Clock;
import dev.crawlmode.engine.FakeClock;
import dev.crawlmode.engine.faction.Rank;
import dev.crawlmode.engine.floorgen.FloorLayout;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.vermin.Encounters;
import dev.crawlmode.engine.vermin.Lookout;
import dev.crawlmode.engine.vermin.VerminAmount;
import dev.crawlmode.engine.vermin.VerminKinds;
import dev.crawlmode.engine.vermin.VerminWorth;
import java.io.StringReader;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class VerminPaceTest {
    private static final UUID CRAWLER = new UUID(0, 1);
    private static final double EXPLORES_AT = 2.5;
    private static final int SECONDS_UNTIL_THEY_MEET = 8;
    private static final int SECONDS_FOR_EACH = 3;
    private static final double SHARE_KILLED = 0.85;
    private static final int FIVE_MINUTES = 5 * 60;
    private static final int WORLDS = 200;
    private static final ProgressionRules RULES = ProgressionRules.load(new StringReader(ProgressionRulesTest.shippedText()));

    private static Progression crawlerOn(FloorSpec spec) {
        Progression progression = new Progression(RULES);
        progression.begin(CRAWLER);
        progression.raiseTo(CRAWLER, spec.fromLevel());
        return progression;
    }

    private static int level(Progression progression) {
        return progression.sheet(CRAWLER).orElseThrow().level();
    }

    private static int explore(FloorSpec spec, int seconds, double pace, long seed) {
        FakeClock clock = new FakeClock();
        Random luck = new Random(seed);
        Encounters encounters = new Encounters(clock, VerminAmount.NORMAL, VerminKinds.shipped(), luck::nextInt);
        Progression progression = crawlerOn(spec);
        double walked = 0;
        int meetsAt = Integer.MAX_VALUE;
        int alive = 0;
        int fightsUntil = -1;
        for (int second = 0; second < seconds; second++) {
            if (second == meetsAt) {
                fightsUntil = second + alive * SECONDS_FOR_EACH;
            }
            if (second == fightsUntil) {
                for (int i = 0; i < alive; i++) {
                    if (luck.nextDouble() < SHARE_KILLED) {
                        progression.verminKilled(CRAWLER, spec.floor(), 1);
                    }
                }
                encounters.disturbed(CRAWLER);
                alive = 0;
                meetsAt = Integer.MAX_VALUE;
            }
            boolean fighting = second >= meetsAt;
            walked += fighting ? 0 : pace;
            var pack = encounters.look(CRAWLER, spec.floor(), new Lookout((int) walked, FloorLayout.FLOOR_Y + 1, 0, fighting, false, alive, alive));
            if (pack.isPresent()) {
                encounters.released(CRAWLER, pack.get().number());
                alive += pack.get().number();
                meetsAt = Math.min(meetsAt, second + SECONDS_UNTIL_THEY_MEET);
            }
            clock.advance(Clock.TICKS_PER_SECOND);
        }
        return level(progression);
    }

    @Test
    void fiveMinutesOfExploringFloorOneBringLevelTwoOrThree() {
        IntSummaryStatistics levels = IntStream.range(0, WORLDS)
                .map(world -> explore(FloorSpec.ALL.getFirst(), FIVE_MINUTES, EXPLORES_AT, world)).summaryStatistics();

        assertTrue(levels.getMin() >= 2 && levels.getMax() <= 3, levels.toString());
    }

    @Test
    void standingStillForTenMinutesDoesNotEvenBringLevelThree() {
        IntSummaryStatistics levels = IntStream.range(0, WORLDS)
                .map(world -> explore(FloorSpec.ALL.getFirst(), 2 * FIVE_MINUTES, 0, world)).summaryStatistics();

        assertTrue(levels.getMax() <= 2, levels.toString());
    }

    @Test
    void farmingForAWholeFloorNeverLeadsPastItsLastLevel() {
        for (FloorSpec spec : FloorSpec.ALL) {
            Progression progression = crawlerOn(spec);
            for (int kill = 0; kill < 5000; kill++) {
                progression.verminKilled(CRAWLER, spec.floor(), 1);
            }
            assertTrue(level(progression) <= spec.toLevel(), "Floor " + spec.floor() + ": " + level(progression));
        }
    }

    @Test
    void oneIsWorthClearlyLessThanAGrunt() {
        for (FloorSpec spec : FloorSpec.ALL) {
            assertTrue(RULES.verminAward(spec.floor()) <= 0.65 * RULES.killAward(Rank.GRUNT, spec.floor()));
        }
    }

    @Test
    void theyAreWorthLessTheHigherACrawlerStands() {
        FloorSpec first = FloorSpec.ALL.getFirst();
        List<Double> worth = IntStream.rangeClosed(first.fromLevel(), first.toLevel() + 3)
                .mapToObj(level -> VerminWorth.at(level, first)).toList();

        assertEquals(1, worth.get(0));
        assertEquals(1, worth.get(1));
        assertTrue(IntStream.range(2, worth.size()).allMatch(i -> worth.get(i) < worth.get(i - 1) || worth.get(i) == 0));
        assertEquals(0, worth.get(first.toLevel() - first.fromLevel()));
    }
}
