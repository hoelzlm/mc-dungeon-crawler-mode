package dev.crawlmode.engine.settings;

import dev.crawlmode.engine.CrawlConfig;
import dev.crawlmode.engine.EliminationConfig;
import dev.crawlmode.engine.vermin.VerminAmount;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

public record CrawlSettings(double daysUntilApocalypse, double floorTimerMinutes, EliminationConfig.Mode elimination,
        Difficulty difficulty, VerminAmount vermin) {
    public static final String DAYS_PROPERTY = "crawlmode.apocalypseDelayDays";
    public static final String TIMER_PROPERTY = "crawlmode.floorTimerMinutes";
    public static final String ELIMINATION_PROPERTY = "crawlmode.elimination";
    public static final String DIFFICULTY_PROPERTY = "crawlmode.difficulty";
    public static final String VERMIN_PROPERTY = "crawlmode.vermin";
    public static final double FEWEST_DAYS = 0;
    public static final double MOST_DAYS = 1000;
    public static final double SHORTEST_TIMER = 0.1;
    public static final double LONGEST_TIMER = 1440;
    public static final CrawlSettings DEFAULT =
            new CrawlSettings(3, 45, EliminationConfig.Mode.PERMANENT, Difficulty.NORMAL, VerminAmount.NORMAL);

    public CrawlSettings {
        requireWithin("days until the Apocalypse", daysUntilApocalypse, FEWEST_DAYS, MOST_DAYS);
        requireWithin("Floor Timer minutes", floorTimerMinutes, SHORTEST_TIMER, LONGEST_TIMER);
    }

    private static void requireWithin(String what, double value, double least, double most) {
        if (!(value >= least && value <= most)) {
            throw new IllegalArgumentException(what + " must be from " + least + " to " + most + ", not " + value);
        }
    }

    public CrawlSettings overriddenBy(Function<String, Optional<String>> property) {
        return new CrawlSettings(
                read(property, DAYS_PROPERTY, Double::parseDouble, daysUntilApocalypse),
                read(property, TIMER_PROPERTY, Double::parseDouble, floorTimerMinutes),
                read(property, ELIMINATION_PROPERTY, text -> choice(EliminationConfig.Mode.values(), text), elimination),
                read(property, DIFFICULTY_PROPERTY, text -> choice(Difficulty.values(), text), difficulty),
                read(property, VERMIN_PROPERTY, text -> choice(VerminAmount.values(), text), vermin));
    }

    private static <T> T read(Function<String, Optional<String>> property, String key, Function<String, T> parse, T otherwise) {
        return property.apply(key).map(text -> {
            try {
                return parse.apply(text.strip());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Bad value '" + text + "' for the system property " + key, e);
            }
        }).orElse(otherwise);
    }

    private static <T extends Enum<T>> T choice(T[] choices, String text) {
        return List.of(choices).stream().filter(choice -> choice.name().equalsIgnoreCase(text)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("expected one of " + List.of(choices)));
    }

    public CrawlConfig crawlConfig() {
        long delay = Math.round(daysUntilApocalypse * CrawlConfig.TICKS_PER_DAY);
        long warningLead = delay > CrawlConfig.DEFAULT.warningLeadTicks() ? CrawlConfig.DEFAULT.warningLeadTicks() : 0;
        return new CrawlConfig(delay, warningLead, Math.round(floorTimerMinutes * CrawlConfig.TICKS_PER_MINUTE));
    }

    public EliminationConfig eliminationConfig(boolean singlePlayer) {
        return new EliminationConfig(elimination, singlePlayer);
    }

    public String describe() {
        return String.format(Locale.ROOT, "%s days until the Apocalypse, Floor Timer %s minutes, Elimination %s, difficulty %s, Vermin %s",
                number(daysUntilApocalypse), number(floorTimerMinutes), elimination.name().toLowerCase(Locale.ROOT),
                difficulty.describe(), vermin.describe());
    }

    public static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }
}
