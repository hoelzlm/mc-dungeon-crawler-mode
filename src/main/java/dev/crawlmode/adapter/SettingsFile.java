package dev.crawlmode.adapter;

import dev.crawlmode.engine.EliminationConfig;
import dev.crawlmode.engine.settings.CrawlSettings;
import dev.crawlmode.engine.settings.Difficulty;
import dev.crawlmode.engine.vermin.VerminAmount;
import java.util.Optional;
import java.util.stream.Stream;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

final class SettingsFile {
    private static final String FILE = "crawlmode-settings.toml";
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.DoubleValue DAYS = BUILDER
            .comment("Minecraft days (20 minutes each) until the Apocalypse starts the Crawl. 0 starts it at once.",
                    "Read when the world or server starts, like every setting in this file.",
                    "The system property -D" + CrawlSettings.DAYS_PROPERTY + "=N wins over this line.")
            .defineInRange("daysUntilApocalypse", CrawlSettings.DEFAULT.daysUntilApocalypse(),
                    CrawlSettings.FEWEST_DAYS, CrawlSettings.MOST_DAYS);
    private static final ModConfigSpec.DoubleValue TIMER = BUILDER
            .comment("Minutes a Floor lasts before it collapses. Stairwells open for the last 10 of them.",
                    "The system property -D" + CrawlSettings.TIMER_PROPERTY + "=N wins over this line.")
            .defineInRange("floorTimerMinutes", CrawlSettings.DEFAULT.floorTimerMinutes(),
                    CrawlSettings.SHORTEST_TIMER, CrawlSettings.LONGEST_TIMER);
    private static final ModConfigSpec.EnumValue<EliminationConfig.Mode> ELIMINATION = BUILDER
            .comment("What a death means. PERMANENT: the Crawler is out and spectates.",
                    "RESPAWN: the Crawler returns to the start of the Floor with everything they carry.",
                    "The collapse of a Floor is final either way.",
                    "The system property -D" + CrawlSettings.ELIMINATION_PROPERTY + "=permanent|respawn wins over this line.")
            .defineEnum("elimination", CrawlSettings.DEFAULT.elimination());
    private static final ModConfigSpec.EnumValue<Difficulty> DIFFICULTY = BUILDER
            .comment(Stream.concat(Stream.concat(
                            Stream.of("How tough the monsters of the Crawl are, Bosses included."),
                            Stream.of(Difficulty.values()).map(Difficulty::describe)),
                    Stream.of("Minecraft's own difficulty still counts on top of this.",
                            "The system property -D" + CrawlSettings.DIFFICULTY_PROPERTY + "=NAME wins over this line."))
                    .toArray(String[]::new))
            .defineEnum("difficulty", CrawlSettings.DEFAULT.difficulty());
    private static final ModConfigSpec.EnumValue<VerminAmount> VERMIN = BUILDER
            .comment(Stream.concat(Stream.concat(
                            Stream.of("How many Vermin roam the Floors, the weak monsters between the Factions."),
                            Stream.of(VerminAmount.values()).map(VerminAmount::describe)),
                    Stream.of("The system property -D" + CrawlSettings.VERMIN_PROPERTY + "=NAME wins over this line."))
                    .toArray(String[]::new))
            .defineEnum("vermin", CrawlSettings.DEFAULT.vermin());
    private static final ModConfigSpec SPEC = BUILDER.build();

    private SettingsFile() {}

    static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.LOCAL, SPEC, FILE);
    }

    static CrawlSettings read() {
        return new CrawlSettings(DAYS.get(), TIMER.get(), ELIMINATION.get(), DIFFICULTY.get(), VERMIN.get())
                .overriddenBy(key -> Optional.ofNullable(System.getProperty(key)));
    }
}
