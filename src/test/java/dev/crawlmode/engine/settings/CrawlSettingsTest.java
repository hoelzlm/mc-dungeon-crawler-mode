package dev.crawlmode.engine.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.CrawlConfig;
import dev.crawlmode.engine.EliminationConfig;
import dev.crawlmode.engine.vermin.VerminAmount;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CrawlSettingsTest {
    private static final CrawlSettings FILE =
            new CrawlSettings(5, 45, EliminationConfig.Mode.RESPAWN, Difficulty.HARD, VerminAmount.NORMAL);

    private static CrawlSettings started(Map<String, String> properties) {
        return FILE.overriddenBy(key -> Optional.ofNullable(properties.get(key)));
    }

    @Test
    void theDefaultsAreTheRulesOfTheCrawl() {
        assertEquals(CrawlConfig.DEFAULT, CrawlSettings.DEFAULT.crawlConfig());
        assertEquals(EliminationConfig.DEFAULT, CrawlSettings.DEFAULT.eliminationConfig(false));
    }

    @Test
    void withoutSystemPropertiesTheFileDecides() {
        assertEquals(FILE, started(Map.of()));
    }

    @Test
    void eachSystemPropertyWinsOverTheFile() {
        assertEquals(new CrawlSettings(0.5, 45, EliminationConfig.Mode.RESPAWN, Difficulty.HARD, VerminAmount.NORMAL),
                started(Map.of("crawlmode.apocalypseDelayDays", "0.5")));
        assertEquals(new CrawlSettings(5, 20, EliminationConfig.Mode.RESPAWN, Difficulty.HARD, VerminAmount.NORMAL),
                started(Map.of("crawlmode.floorTimerMinutes", "20")));
        assertEquals(new CrawlSettings(5, 45, EliminationConfig.Mode.PERMANENT, Difficulty.HARD, VerminAmount.NORMAL),
                started(Map.of("crawlmode.elimination", "permanent")));
        assertEquals(new CrawlSettings(5, 45, EliminationConfig.Mode.RESPAWN, Difficulty.EASY, VerminAmount.NORMAL),
                started(Map.of("crawlmode.difficulty", "Easy")));
    }

    @Test
    void aBadSystemPropertyIsNamed() {
        for (var bad : Map.of("crawlmode.apocalypseDelayDays", "soon", "crawlmode.elimination", "maybe",
                "crawlmode.difficulty", "nightmare").entrySet()) {
            var e = assertThrows(IllegalArgumentException.class, () -> started(Map.of(bad.getKey(), bad.getValue())));
            assertTrue(e.getMessage().contains(bad.getKey()), e.getMessage());
        }
    }

    @Test
    void impossibleNumbersAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> started(Map.of("crawlmode.apocalypseDelayDays", "-1")));
        assertThrows(IllegalArgumentException.class, () -> started(Map.of("crawlmode.floorTimerMinutes", "0")));
        assertThrows(IllegalArgumentException.class, () -> started(Map.of("crawlmode.floorTimerMinutes", "NaN")));
    }

    @Test
    void daysAndMinutesBecomeTicks() {
        CrawlConfig config = FILE.crawlConfig();

        assertEquals(120_000, config.apocalypseDelayTicks());
        assertEquals(54_000, config.floorTimerTicks());
    }

    @Test
    void theFiveMinuteWarningIsLeftOutWhenThereAreNoFiveMinutes() {
        assertEquals(6000, FILE.crawlConfig().warningLeadTicks());
        assertEquals(0, started(Map.of("crawlmode.apocalypseDelayDays", "0.2")).crawlConfig().warningLeadTicks());
    }

    @Test
    void everyDifficultySaysWhatItDoes() {
        assertEquals("easy: monsters have 75% health and deal 60% damage", Difficulty.EASY.describe());
        assertEquals("normal: monsters have 100% health and deal 100% damage", Difficulty.NORMAL.describe());
        assertEquals("hard: monsters have 130% health and deal 120% damage", Difficulty.HARD.describe());
        assertEquals("brutal: monsters have 160% health and deal 140% damage", Difficulty.BRUTAL.describe());
    }
}
