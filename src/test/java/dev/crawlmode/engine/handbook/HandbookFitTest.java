package dev.crawlmode.engine.handbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.EliminationConfig;
import dev.crawlmode.engine.content.DataFile;
import dev.crawlmode.engine.faction.LanguageFiles;
import dev.crawlmode.engine.magic.SpellRules;
import dev.crawlmode.engine.progression.ProgressionRules;
import dev.crawlmode.engine.settings.CrawlSettings;
import dev.crawlmode.engine.settings.Difficulty;
import dev.crawlmode.engine.vermin.VerminAmount;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class HandbookFitTest {
    private static final int PAGE_WIDTH = 114;
    private static final int LINES = 14;
    private static final int LINES_OF_THE_TITLE = 2;
    private static final String LONGEST_USUAL_KEY = "Right Button";
    private static final Pattern NAME = Pattern.compile("\"([a-z0-9_.]+)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    private static List<HandbookPage> everyPage() {
        Set<HandbookPage> pages = new LinkedHashSet<>();
        for (EliminationConfig.Mode mode : EliminationConfig.Mode.values()) {
            for (Difficulty difficulty : Difficulty.values()) {
                for (boolean alone : new boolean[] {true, false}) {
                    pages.addAll(Handbook.shipped().write(new CrawlSettings(3, 1440, mode, difficulty, VerminAmount.NORMAL), alone,
                            ProgressionRules.load(new StringReader(
                                    DataFile.read("/data/crawlmode/progression/progression.txt").text())),
                            SpellRules.shipped()));
                }
            }
        }
        return List.copyOf(pages);
    }

    private static String named(String key) {
        Matcher names = NAME.matcher(LanguageFiles.text());
        while (names.find()) {
            if (names.group(1).equals(key)) {
                return names.group(2);
            }
        }
        return "";
    }

    private static Stream<HandbookPart> parts() {
        return everyPage().stream().flatMap(page -> page.paragraphs().stream()).flatMap(List::stream);
    }

    private static int width(String text) {
        return text.chars().map(c -> switch (c) {
            case 'i', '!', '.', ',', ':', ';', '\'', '|' -> 2;
            case 'l' -> 3;
            case 't', 'I', ' ', '[', ']' -> 4;
            case 'f', 'k', '(', ')', '"' -> 5;
            default -> 6;
        }).sum();
    }

    private static int lines(String paragraph) {
        int lines = 1;
        int used = 0;
        for (String word : paragraph.split(" ")) {
            int needed = width(word);
            if (used > 0 && used + width(" ") + needed > PAGE_WIDTH) {
                lines++;
                used = needed;
            } else {
                used += (used > 0 ? width(" ") : 0) + needed;
            }
        }
        return lines;
    }

    private static String shown(HandbookPart part) {
        return switch (part) {
            case HandbookPart.Words words -> words.text();
            case HandbookPart.Name name -> named(name.key());
            case HandbookPart.Key key -> key.key().startsWith("key.crawlmode.") ? "M" : LONGEST_USUAL_KEY;
        };
    }

    @Test
    void everyPageFitsTheBook() {
        List<String> tooLong = new ArrayList<>();
        for (HandbookPage page : everyPage()) {
            int lines = LINES_OF_THE_TITLE + page.paragraphs().stream()
                    .mapToInt(paragraph -> lines(paragraph.stream().map(HandbookFitTest::shown).reduce("", String::concat))).sum();
            if (lines > LINES) {
                tooLong.add(page.title() + " needs " + lines + " lines");
            }
            assertTrue(width(page.title()) + page.title().length() <= PAGE_WIDTH, page.title() + " does not fit one line");
        }
        assertEquals(List.of(), tooLong);
    }

    @Test
    void everyNameAndKeyOfTheHandbookExists() {
        assertEquals(List.of(), parts().flatMap(part -> part instanceof HandbookPart.Name name ? Stream.of(name.key())
                : part instanceof HandbookPart.Key key && !key.key().equals("key.use") ? Stream.of(key.key()) : Stream.empty())
                .filter(key -> named(key).isEmpty()).toList());
    }

    @Test
    void everyKeyOfTheModIsExplained() {
        List<String> explained = parts().flatMap(part -> part instanceof HandbookPart.Key key ? Stream.of(key.key()) : Stream.empty())
                .toList();
        Matcher names = NAME.matcher(LanguageFiles.text());
        assertEquals(List.of(), names.results().map(found -> found.group(1)).filter(key -> key.startsWith("key.crawlmode."))
                .filter(key -> !explained.contains(key)).toList());
    }
}
