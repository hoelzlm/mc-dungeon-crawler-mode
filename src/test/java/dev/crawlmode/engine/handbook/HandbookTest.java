package dev.crawlmode.engine.handbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.EliminationConfig;
import dev.crawlmode.engine.content.DataFile;
import dev.crawlmode.engine.content.DataFormatException;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.magic.SpellRules;
import dev.crawlmode.engine.progression.ProgressionRules;
import dev.crawlmode.engine.settings.CrawlSettings;
import dev.crawlmode.engine.settings.Difficulty;
import dev.crawlmode.engine.vermin.VerminAmount;
import java.io.StringReader;
import java.util.List;
import org.junit.jupiter.api.Test;

class HandbookTest {
    private static final CrawlSettings RESPAWN =
            new CrawlSettings(3, 45, EliminationConfig.Mode.RESPAWN, Difficulty.HARD, VerminAmount.NORMAL);

    private static DataFile pageOf(FloorSpec spec) {
        return new DataFile("handbook.txt", spec.floor() == 2 ? "page | Second Floor\nMind the grubs." : "");
    }

    private static List<HandbookPage> write(String text, CrawlSettings settings, boolean singlePlayer) {
        return Handbook.load(new DataFile("pages.txt", text), HandbookTest::pageOf).write(settings, singlePlayer,
                ProgressionRules.load(new StringReader(DataFile.read("/data/crawlmode/progression/progression.txt").text())),
                SpellRules.shipped());
    }

    @Test
    void thePagesOfTheFloorsStandWhereTheHandbookAsksForThem() {
        assertEquals(List.of("Before", "Second Floor", "After"),
                write("page | Before\nx\nfloor-pages\npage | After\nx", RESPAWN, true).stream().map(HandbookPage::title).toList());
    }

    private static List<String> titles(CrawlSettings settings, boolean singlePlayer) {
        return write("page | Always\nx\npage | Alone | permanent alone\nx\npage | Together | permanent together\nx\n"
                + "page | Back | respawn\nx", settings, singlePlayer).stream().map(HandbookPage::title).toList();
    }

    @Test
    void aPageHasATitleAndAParagraphPerLine() {
        assertEquals(List.of(new HandbookPage("Hello", List.of(
                        List.of(new HandbookPart.Words("One.")), List.of(new HandbookPart.Words("Two."))))),
                write("# note\npage | Hello\nOne.\n\nTwo.", CrawlSettings.DEFAULT, false));
    }

    @Test
    void keysAndNamesAreLeftForTheReadersOwnGame() {
        assertEquals(List.of(new HandbookPart.Words("Press "), new HandbookPart.Key("key.crawlmode.cast_spell"),
                        new HandbookPart.Words(" at "), new HandbookPart.Name("entity.crawlmode.wick"), new HandbookPart.Words(".")),
                write("page | A\nPress {key key.crawlmode.cast_spell} at {name entity.crawlmode.wick}.",
                        CrawlSettings.DEFAULT, false).getFirst().paragraphs().getFirst());
    }

    @Test
    void theNumbersAreThoseOfThisCrawl() {
        assertEquals(List.of(new HandbookPart.Words(
                        "45 of 9, last 10, hard: monsters have 130% health and deal 120% damage, not final")),
                write("page | A\n{floor-minutes} of {floors}, last {window-minutes}, {difficulty}, {elimination}",
                        RESPAWN, false).getFirst().paragraphs().getFirst());
    }

    @Test
    void onlyPagesThatFitTheCrawlAreWritten() {
        assertEquals(List.of("Always", "Alone"), titles(CrawlSettings.DEFAULT, true));
        assertEquals(List.of("Always", "Together"), titles(CrawlSettings.DEFAULT, false));
        assertEquals(List.of("Always", "Back"), titles(RESPAWN, true));
    }

    @Test
    void mistakesAreNamedWithTheirLine() {
        for (String bad : List.of("page | A | sometimes", "page |", "{tea-time}", "page")) {
            var e = assertThrows(DataFormatException.class, () -> write("page | Ok\n" + bad, RESPAWN, true));
            assertTrue(e.getMessage().contains("line 2"), e.getMessage());
        }
        assertThrows(DataFormatException.class, () -> write("text first", RESPAWN, true));
        assertThrows(DataFormatException.class, () -> write("page | A\npage | B\nx", RESPAWN, true));
    }
}
