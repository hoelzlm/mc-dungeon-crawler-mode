package dev.crawlmode.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.audience.KillStyle;
import dev.crawlmode.engine.floorgen.FloorLayout;
import dev.crawlmode.engine.progression.ProgressionRules;
import dev.crawlmode.engine.vermin.Lookout;
import dev.crawlmode.engine.vermin.VerminAmount;
import dev.crawlmode.engine.vermin.VerminKinds;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerminInTheCrawlTest {
    private static final UUID ANA = new UUID(0, 1);
    private static final int VERMIN = 7;
    private static final int LONG_ENOUGH = 60;

    private final FakeClock clock = new FakeClock();
    private final CrawlEngine engine = new CrawlEngine(clock, new CrawlConfig(72_000),
            topic -> Optional.of(new HostLine(topic, topic)), EliminationConfig.DEFAULT)
            .withProgression(ProgressionRules.load(new InputStreamReader(
                    VerminInTheCrawlTest.class.getResourceAsStream("/data/crawlmode/progression/progression.txt"), StandardCharsets.UTF_8)))
            .withVermin(VerminAmount.NORMAL, VerminKinds.shipped());

    private void begin() {
        engine.handle(new Event.CrawlerJoined(ANA));
        engine.handle(new Event.ApocalypseCommanded());
    }

    private int secondOfTheFirst() {
        for (int second = 0; second < LONG_ENOUGH; second++) {
            Event look = new Event.VerminLookedFor(ANA, new Lookout(second * 3, FloorLayout.FLOOR_Y + 1, 0, false, false, 0, 0));
            if (engine.handle(look).stream().anyMatch(effect -> effect instanceof Effect.ReleaseVermin release && release.crawler().equals(ANA))) {
                return second;
            }
            clock.advance(Clock.TICKS_PER_SECOND);
        }
        return LONG_ENOUGH;
    }

    @Test
    void nobodyMeetsVerminBeforeTheApocalypse() {
        engine.handle(new Event.CrawlerJoined(ANA));
        assertEquals(LONG_ENOUGH, secondOfTheFirst());
    }

    @Test
    void aCrawlerOnAFloorMeetsThemWithinAMinute() {
        begin();
        int second = secondOfTheFirst();
        assertTrue(second >= 10 && second < LONG_ENOUGH, "after " + second);
    }

    @Test
    void anEliminatedCrawlerMeetsNobody() {
        begin();
        engine.handle(new Event.CrawlerDied(ANA));
        assertEquals(LONG_ENOUGH, secondOfTheFirst());
    }

    @Test
    void aKillGivesALittleExperienceAndNoReward() {
        begin();
        List<Effect> effects = engine.handle(new Event.VerminKilled(ANA, KillStyle.WEAPON, Set.of()));
        assertFalse(effects.stream().anyMatch(effect -> effect instanceof Effect.GiveLootBox));
        assertTrue(effects.stream().anyMatch(effect -> effect instanceof Effect.ShowCharacterSheet shown
                && shown.sheet().experience() == VERMIN), effects.toString());
    }

    @Test
    void whoeverLeavesAndComesBackArrivesAnew() {
        begin();
        secondOfTheFirst();
        engine.handle(new Event.CrawlerLeft(ANA));
        engine.handle(new Event.CrawlerJoined(ANA));
        assertTrue(secondOfTheFirst() >= 10);
    }
}
