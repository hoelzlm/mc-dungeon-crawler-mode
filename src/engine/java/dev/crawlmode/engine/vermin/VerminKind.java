package dev.crawlmode.engine.vermin;

import dev.crawlmode.engine.content.DataFormatException;
import dev.crawlmode.engine.faction.OptionLine;
import java.util.Set;

public record VerminKind(int floor, String id, String entity, String name, int health, int damage, int weight, int most) {
    public static final int LARGEST_GROUP = 3;
    private static final Set<String> OPTIONS = Set.of("entity", "name", "health", "damage", "weight", "most");

    static VerminKind parse(int floor, OptionLine line) {
        if (line.tokens().size() < 2 || !line.tokens().getFirst().equals("vermin")) {
            throw new DataFormatException("expected 'vermin <id> ...'");
        }
        OptionLine.Options options = line.optionsFrom(2);
        options.allowOnly(OPTIONS);
        int most = options.has("most") ? options.count("most") : LARGEST_GROUP;
        if (most > LARGEST_GROUP) {
            throw new DataFormatException("most must be at most " + LARGEST_GROUP);
        }
        return new VerminKind(floor, line.tokens().get(1), options.id("entity"), options.text("name"), options.count("health"),
                options.count("damage"), options.count("weight"), most);
    }
}
