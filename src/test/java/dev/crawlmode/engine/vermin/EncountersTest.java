package dev.crawlmode.engine.vermin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.Clock;
import dev.crawlmode.engine.FakeClock;
import dev.crawlmode.engine.floorgen.FloorLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class EncountersTest {
    private static final int WALKING = 4;
    private static final int STANDING = 0;
    private static final int GROUND = FloorLayout.FLOOR_Y + 1;

    private final FakeClock clock = new FakeClock();
    private Encounters encounters = with(VerminAmount.NORMAL);
    private final Map<UUID, Integer> at = new HashMap<>();
    private int floor = 1;

    private Encounters with(VerminAmount amount) {
        return new Encounters(clock, amount, VerminKinds.shipped(), new Random(7)::nextInt);
    }

    private static UUID crawler(int number) {
        return new UUID(0, number);
    }

    private static final UUID ANA = crawler(1);

    private Optional<Pack> second(UUID crawler, int pace, boolean fighting, int near, int height) {
        return encounters.look(crawler, floor, new Lookout(at.merge(crawler, pace, Integer::sum), height, 0, fighting, false, near, near));
    }

    private List<Integer> met(int crawlers, int seconds, int pace) {
        List<Integer> times = new ArrayList<>();
        IntStream.rangeClosed(2, crawlers).forEach(number -> at.put(crawler(number), at.getOrDefault(ANA, 0)));
        for (int second = 0; second < seconds; second++) {
            for (int number = 1; number <= crawlers; number++) {
                UUID crawler = crawler(number);
                if (second(crawler, pace, false, 0, GROUND).isPresent()) {
                    encounters.released(crawler, 2);
                    times.add(second);
                }
            }
            clock.advance(Clock.TICKS_PER_SECOND);
        }
        return times;
    }

    @Test
    void theFirstComeWithinAMinuteButNotInTheFirstTenSeconds() {
        int walking = met(1, 120, WALKING).getFirst();
        encounters = with(VerminAmount.NORMAL);

        assertTrue(walking >= 10 && walking <= 20, "walking: " + walking);
    }

    @Test
    void whoeverCoversMoreGroundMeetsMore() {
        int walking = met(1, 600, WALKING).size();
        encounters = with(VerminAmount.NORMAL);
        int strolling = met(1, 600, 1).size();

        assertTrue(walking >= 25 && walking <= 55, "walking: " + walking);
        assertTrue(strolling <= walking * 0.6, "strolling: " + strolling);
    }

    @Test
    void afterAFightThereIsTimeToBreathe() {
        met(1, 9, WALKING);
        second(ANA, WALKING, true, 0, GROUND);
        clock.advance(Clock.TICKS_PER_SECOND);

        assertTrue(met(1, 40, WALKING).getFirst() >= Encounters.BREATHER_SECONDS - 1);
    }

    @Test
    void nobodyTurnsUpDuringAFight() {
        for (int second = 0; second < 300; second++) {
            assertEquals(Optional.empty(), second(ANA, WALKING, true, 0, GROUND));
            clock.advance(Clock.TICKS_PER_SECOND);
        }
    }

    @Test
    void aHurtCrawlerIsLeftAloneForAWhile() {
        met(1, 10, WALKING);
        encounters.disturbed(ANA);

        assertTrue(met(1, 40, WALKING).getFirst() >= Encounters.BREATHER_SECONDS - 1);
    }

    @Test
    void aNewFloorBeginsWithAQuietArrival() {
        met(1, 60, WALKING);
        floor = 2;

        assertTrue(met(1, 60, WALKING).stream().allMatch(second -> second >= 10));
    }

    @Test
    void aJumpAcrossTheFloorIsAnArrival() {
        met(1, 60, WALKING);
        at.merge(ANA, 200, Integer::sum);

        assertTrue(met(1, 60, WALKING).getFirst() >= 10);
    }

    @Test
    void enoughAroundACrawlerIsEnough() {
        IntStream.range(0, 200).forEach(second -> {
            assertEquals(Optional.empty(), second(ANA, WALKING, false, 4, GROUND));
            clock.advance(Clock.TICKS_PER_SECOND);
        });
    }

    @Test
    void aPackNeverGoesOverTheLimit() {
        for (int second = 0; second < 2000; second++) {
            second(ANA, WALKING, false, 3, GROUND).ifPresent(pack -> assertEquals(1, pack.number()));
            clock.advance(Clock.TICKS_PER_SECOND);
        }
    }

    @Test
    void nobodyGathersOutsideAShelter() {
        for (int second = 0; second < 200; second++) {
            assertEquals(Optional.empty(), encounters.look(ANA, 1, new Lookout(second * 4, GROUND, 0, false, true, 0, 0)));
            clock.advance(Clock.TICKS_PER_SECOND);
        }
    }

    @Test
    void whoeverFloatsHighAboveTheFloorMeetsNobody() {
        for (int second = 0; second < 200; second++) {
            assertEquals(Optional.empty(), second(ANA, WALKING, false, 0, 150));
            clock.advance(Clock.TICKS_PER_SECOND);
        }
    }

    @Test
    void moreCrawlersTogetherMeetMoreButNotAsManyTimesAsTheyAre() {
        int alone = met(1, 600, WALKING).size();
        encounters = with(VerminAmount.NORMAL);
        int four = met(4, 600, WALKING).size();
        encounters = with(VerminAmount.NORMAL);
        int ten = met(10, 600, WALKING).size();

        assertTrue(four > alone * 1.4 && four < alone * 2.2, alone + " alone, " + four + " for four");
        assertTrue(ten > four && ten < alone * 4, alone + " alone, " + ten + " for ten");
    }

    @Test
    void whoeverStandsStillIsLeftInPeace() {
        assertEquals(List.of(), met(1, 1200, STANDING));
        assertTrue(!met(1, 60, WALKING).isEmpty(), "nobody came once the Crawler went on");
    }

    @Test
    void aFewStepsBackAndForthAreNoWay() {
        List<Integer> met = new ArrayList<>();
        for (int second = 0; second < 600; second++) {
            if (second(ANA, second % 2 == 0 ? 1 : -1, false, 0, GROUND).isPresent()) {
                encounters.released(ANA, 1);
                met.add(second);
            }
            clock.advance(Clock.TICKS_PER_SECOND);
        }
        assertEquals(List.of(), met);
    }

    @Test
    void tenWhoComeDueTogetherStayBelowTheLimit() {
        for (int number = 1; number <= 10; number++) {
            at.put(crawler(number), 0);
        }
        int alive = 0;
        for (int second = 0; second < 120; second++) {
            int packs = 0;
            for (int number = 1; number <= 10; number++) {
                Optional<Pack> pack = second(crawler(number), WALKING, false, alive, GROUND);
                if (pack.isPresent()) {
                    encounters.released(crawler(number), pack.get().number());
                    alive += pack.get().number();
                    packs++;
                }
            }
            assertTrue(packs <= 1, packs + " packs in second " + second);
            assertTrue(alive <= 8, alive + " after " + second);
            clock.advance(Clock.TICKS_PER_SECOND);
        }
        assertEquals(8, alive);
    }

    @Test
    void whenThereWasNoPlaceItIsTriedAgainSoon() {
        List<Integer> asked = new ArrayList<>();
        for (int second = 0; second < 60; second++) {
            if (second(ANA, WALKING, false, 0, GROUND).isPresent()) {
                encounters.released(ANA, 0);
                asked.add(second);
            }
            clock.advance(Clock.TICKS_PER_SECOND);
        }

        assertTrue(asked.size() >= 10, asked.toString());
    }

    @Test
    void theSettingDecidesHowMany() {
        Map<VerminAmount, Integer> met = new HashMap<>();
        for (VerminAmount amount : VerminAmount.values()) {
            encounters = with(amount);
            met.put(amount, met(1, 900, WALKING).size());
        }

        assertEquals(0, met.get(VerminAmount.NONE));
        assertTrue(met.get(VerminAmount.FEW) < met.get(VerminAmount.NORMAL) * 0.65, met.toString());
        assertTrue(met.get(VerminAmount.MANY) > met.get(VerminAmount.NORMAL) * 1.4, met.toString());
    }
}
