package dev.crawlmode.engine.progression;

import dev.crawlmode.engine.LootTier;
import dev.crawlmode.engine.boss.Bosses;
import dev.crawlmode.engine.content.DataFile;
import dev.crawlmode.engine.content.DataFormatException;
import dev.crawlmode.engine.faction.Rank;
import dev.crawlmode.engine.floorgen.FloorSpec;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class ProgressionRules {
    private static final String AWARD = "award";
    private static final String PER_POINT = "per-point";
    private static final String DESCENT = "descent";
    private static final String VERMIN = "kill.vermin";
    private static final List<String> SINGLE_KEYS = List.of("max-level", "points-per-level", "max-stat", "curve", "late-levels", "mana");

    private final Map<String, double[]> entries;

    private ProgressionRules(Map<String, double[]> entries) {
        this.entries = Map.copyOf(entries);
    }

    public static ProgressionRules load(Reader reader) {
        Map<String, double[]> entries = new HashMap<>();
        DataFile.of("progression.txt", reader).forEachLine(line -> parse(line.split("\\s*\\|\\s*", -1), entries));
        for (String required : requiredEntries()) {
            if (!entries.containsKey(required)) {
                throw new DataFormatException("missing '" + required + "'");
            }
        }
        return new ProgressionRules(entries);
    }

    private static List<String> awards() {
        List<String> awards = new ArrayList<>(List.of(DESCENT, VERMIN));
        Stream.of(LootTier.values()).filter(tier -> tier.compareTo(Bosses.LEAST_TIER) >= 0).forEach(tier -> awards.add(boss(tier)));
        for (Rank rank : Rank.values()) {
            awards.add(kill(rank));
        }
        for (LootTier tier : LootTier.values()) {
            awards.add(achievement(tier));
        }
        return awards;
    }

    private static List<String> requiredEntries() {
        List<String> required = new ArrayList<>(SINGLE_KEYS);
        awards().forEach(award -> required.add(entry(AWARD, award)));
        for (Bonus bonus : Bonus.values()) {
            required.add(entry(PER_POINT, bonus.key()));
        }
        return required;
    }

    private static void parse(String[] fields, Map<String, double[]> entries) {
        String key = fields[0];
        switch (key) {
            case "max-level" -> put(entries, key, key, whole(fields, 1, 2, 2));
            case "points-per-level", "max-stat" -> put(entries, key, key, whole(fields, 1, 2, 1));
            case "curve" -> put(entries, key, key, whole(fields, 1, 3, 1), whole(fields, 2, 3, 0));
            case "late-levels" -> put(entries, key, key, whole(fields, 1, 3, 2), decimal(fields, 2, 3));
            case "mana" -> put(entries, key, key, whole(fields, 1, 3, 1), decimal(fields, 2, 3));
            case AWARD -> {
                int amount = whole(fields, 2, 3, 0);
                if (!awards().contains(fields[1])) {
                    throw new DataFormatException("unknown award '" + fields[1] + "'");
                }
                put(entries, entry(AWARD, fields[1]), fields[1], amount);
            }
            case PER_POINT -> {
                double amount = decimal(fields, 2, 3);
                if (Bonus.fromKey(fields[1]).isEmpty()) {
                    throw new DataFormatException("unknown bonus '" + fields[1] + "'");
                }
                put(entries, entry(PER_POINT, fields[1]), fields[1], amount);
            }
            default -> throw new DataFormatException("unknown key '" + key + "'");
        }
    }

    private static void put(Map<String, double[]> entries, String entry, String name, double... values) {
        if (entries.putIfAbsent(entry, values) != null) {
            throw new DataFormatException("'" + name + "' is already set");
        }
    }

    private static int whole(String[] fields, int index, int expected, int atLeast) {
        String text = field(fields, index, expected);
        try {
            int value = Integer.parseInt(text);
            if (value < atLeast) {
                throw new DataFormatException("must be at least " + atLeast);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new DataFormatException("not a number '" + text + "'");
        }
    }

    private static double decimal(String[] fields, int index, int expected) {
        String text = field(fields, index, expected);
        if (!text.matches("\\d+(\\.\\d+)?")) {
            throw new DataFormatException("not a number '" + text + "'");
        }
        return Double.parseDouble(text);
    }

    private static String field(String[] fields, int index, int expected) {
        if (fields.length != expected) {
            throw new DataFormatException("expected " + expected + " fields");
        }
        return fields[index];
    }

    private static String entry(String key, String name) {
        return key + " | " + name;
    }

    private double value(String entry, int index) {
        return entries.get(entry)[index];
    }

    public int maxLevel() {
        return (int) value("max-level", 0);
    }

    public int pointsPerLevel() {
        return (int) value("points-per-level", 0);
    }

    int maxStat() {
        return (int) value("max-stat", 0);
    }

    int experienceToLeave(int level) {
        if (level >= maxLevel()) {
            return 0;
        }
        double late = level >= value("late-levels", 0) ? value("late-levels", 1) : 1;
        return (int) (late * (value("curve", 0) + value("curve", 1) * (level - 1)));
    }

    double baseMana() {
        return value("mana", 0);
    }

    double baseManaPerSecond() {
        return value("mana", 1);
    }

    double perPoint(Bonus bonus) {
        return value(entry(PER_POINT, bonus.key()), 0);
    }

    int killAward(Rank rank, int floor) {
        return onFloor(kill(rank), floor);
    }

    int verminAward(int floor) {
        return onFloor(VERMIN, floor);
    }

    int bossAward(LootTier tier, int floor) {
        return onFloor(boss(tier), floor);
    }

    int descentAward(int floor) {
        return onFloor(DESCENT, floor);
    }

    int achievementAward(LootTier tier) {
        return (int) value(entry(AWARD, achievement(tier)), 0);
    }

    private int onFloor(String award, int floor) {
        return (int) Math.round(value(entry(AWARD, award), 0) * FloorSpec.nearest(floor).experienceFactor());
    }

    private static String kill(Rank rank) {
        return "kill." + rank.key();
    }

    private static String boss(LootTier tier) {
        return "boss." + tier.key();
    }

    private static String achievement(LootTier tier) {
        return "achievement." + tier.key();
    }
}
