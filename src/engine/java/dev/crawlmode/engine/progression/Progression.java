package dev.crawlmode.engine.progression;

import dev.crawlmode.engine.Clock;
import dev.crawlmode.engine.Effect;
import dev.crawlmode.engine.HostLine;
import dev.crawlmode.engine.HostLineSource;
import dev.crawlmode.engine.LootTier;
import dev.crawlmode.engine.faction.Rank;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.save.Saved;
import dev.crawlmode.engine.vermin.VerminWorth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class Progression implements Saved<Progression.Snapshot> {
    private static final String LEVEL_UP_TOPIC = "level-up";
    private static final String LEVEL_PLACEHOLDER = "{level}";

    private record SavedProgress(int level, int experience, int unspentPoints, double mana, Map<Stat, Integer> stats,
            Map<Bonus, Double> passives) {}

    public record Snapshot(Map<UUID, SavedProgress> byCrawler, long lastTick) {
        public static final Snapshot NONE = new Snapshot(Map.of(), 0);

        public Snapshot {
            byCrawler = Map.copyOf(byCrawler);
        }
    }

    private static final class Progress {
        private int level = 1;
        private int experience;
        private int unspentPoints;
        private double mana;
        private boolean levelledUp;
        private CharacterSheet shown;
        private final Map<Stat, Integer> stats = new EnumMap<>(Stat.class);
        private final Map<Bonus, Double> passives = new EnumMap<>(Bonus.class);
    }

    private final ProgressionRules rules;
    private final Map<UUID, Progress> byCrawler = new LinkedHashMap<>();
    private final Set<UUID> cleared = new LinkedHashSet<>();
    private long lastTick;

    public Progression(ProgressionRules rules) {
        this.rules = rules;
    }

    public void begin(UUID crawler) {
        cleared.remove(crawler);
        byCrawler.computeIfAbsent(crawler, id -> {
            Progress progress = new Progress();
            progress.mana = rules.baseMana();
            return progress;
        });
    }

    public void end(UUID crawler) {
        byCrawler.remove(crawler);
        cleared.add(crawler);
    }

    public void endAll() {
        List.copyOf(byCrawler.keySet()).forEach(this::end);
    }

    public void showAgain(UUID crawler) {
        Progress progress = byCrawler.get(crawler);
        if (progress == null) {
            cleared.add(crawler);
        } else {
            progress.shown = null;
        }
    }

    public void mobKilled(UUID crawler, Rank rank, int floor) {
        mobKilled(crawler, rank, floor, 1);
    }

    public void mobKilled(UUID crawler, Rank rank, int floor, double worth) {
        gain(crawler, (int) Math.round(rules.killAward(rank, floor) * worth));
    }

    public void verminKilled(UUID crawler, int floor, double worth) {
        Progress progress = byCrawler.get(crawler);
        if (progress != null) {
            gain(crawler, (int) Math.round(rules.verminAward(floor) * worth * VerminWorth.at(progress.level, FloorSpec.nearest(floor))));
        }
    }

    public void bossKilled(UUID crawler, LootTier tier, int floor) {
        gain(crawler, rules.bossAward(tier, floor));
    }

    public void descended(UUID crawler, int floor) {
        gain(crawler, rules.descentAward(floor));
    }

    public void achieved(UUID crawler, LootTier tier) {
        gain(crawler, rules.achievementAward(tier));
    }

    public void raiseTo(UUID crawler, int level) {
        Progress progress = byCrawler.get(crawler);
        while (progress != null && progress.level < Math.min(level, rules.maxLevel())) {
            gain(crawler, rules.experienceToLeave(progress.level) - progress.experience);
        }
    }

    public void spendPoints(UUID crawler, String statKey, int points) {
        Progress progress = byCrawler.get(crawler);
        Optional<Stat> stat = Stat.fromKey(statKey);
        if (progress == null || stat.isEmpty() || points < 1 || points > progress.unspentPoints
                || progress.stats.getOrDefault(stat.get(), 0) + points > rules.maxStat()) {
            return;
        }
        progress.unspentPoints -= points;
        progress.stats.merge(stat.get(), points, Integer::sum);
    }

    public boolean spendMana(UUID crawler, int amount) {
        Progress progress = byCrawler.get(crawler);
        if (progress == null || amount < 0 || progress.mana < amount) {
            return false;
        }
        progress.mana -= amount;
        return true;
    }

    public void restoreMana(UUID crawler, double amount) {
        Progress progress = byCrawler.get(crawler);
        if (progress != null) {
            progress.mana = Math.clamp(progress.mana + amount, 0, maxMana(progress));
        }
    }

    public void boost(UUID crawler, Map<Stat, Integer> stats, Map<Bonus, Double> passives) {
        Progress progress = byCrawler.get(crawler);
        if (progress == null) {
            return;
        }
        stats.forEach((stat, change) ->
                progress.stats.put(stat, Math.max(0, progress.stats.getOrDefault(stat, 0) + change)));
        passives.forEach((bonus, change) -> progress.passives.merge(bonus, change, Double::sum));
        progress.mana = Math.min(progress.mana, maxMana(progress));
    }

    public double bonus(UUID crawler, Bonus bonus) {
        Progress progress = byCrawler.get(crawler);
        return progress == null ? 0 : bonus(progress, bonus);
    }

    public Optional<CharacterSheet> sheet(UUID crawler) {
        return Optional.ofNullable(byCrawler.get(crawler)).map(this::sheetOf);
    }

    public void tick(long nowTicks, Set<UUID> present) {
        double seconds = (double) (nowTicks - lastTick) / Clock.TICKS_PER_SECOND;
        lastTick = nowTicks;
        byCrawler.forEach((crawler, progress) -> {
            if (present.contains(crawler)) {
                double perSecond = rules.baseManaPerSecond() + bonus(progress, Bonus.MANA_REGENERATION);
                progress.mana = Math.clamp(progress.mana + perSecond * seconds, 0, maxMana(progress));
            }
        });
    }

    public List<Effect> updates(HostLineSource host) {
        List<Effect> effects = new ArrayList<>();
        cleared.forEach(crawler -> effects.add(new Effect.ClearCharacterSheet(crawler)));
        cleared.clear();
        byCrawler.forEach((crawler, progress) -> {
            if (progress.levelledUp) {
                progress.levelledUp = false;
                host.lineFor(LEVEL_UP_TOPIC).ifPresent(line -> effects.add(new Effect.HostSays(crawler, new HostLine(
                        line.topic(), line.text().replace(LEVEL_PLACEHOLDER, String.valueOf(progress.level))))));
            }
            CharacterSheet sheet = sheetOf(progress);
            if (!sheet.equals(progress.shown)) {
                progress.shown = sheet;
                effects.add(new Effect.ShowCharacterSheet(crawler, sheet));
            }
        });
        return effects;
    }

    private void gain(UUID crawler, int experience) {
        Progress progress = byCrawler.get(crawler);
        if (progress == null) {
            return;
        }
        progress.experience += experience;
        while (progress.level < rules.maxLevel()
                && progress.experience >= rules.experienceToLeave(progress.level)) {
            progress.experience -= rules.experienceToLeave(progress.level);
            progress.level++;
            progress.unspentPoints += rules.pointsPerLevel();
            progress.levelledUp = true;
        }
        if (progress.level == rules.maxLevel()) {
            progress.experience = 0;
        }
    }

    private double bonus(Progress progress, Bonus bonus) {
        return progress.stats.getOrDefault(bonus.stat(), 0) * rules.perPoint(bonus)
                + progress.passives.getOrDefault(bonus, 0.0);
    }

    private double maxMana(Progress progress) {
        return Math.max(0, rules.baseMana() + bonus(progress, Bonus.MAX_MANA));
    }

    private CharacterSheet sheetOf(Progress progress) {
        Map<Stat, Integer> stats = new EnumMap<>(Stat.class);
        for (Stat stat : Stat.values()) {
            stats.put(stat, progress.stats.getOrDefault(stat, 0));
        }
        Map<Bonus, Double> bonuses = new EnumMap<>(Bonus.class);
        for (Bonus bonus : Bonus.values()) {
            bonuses.put(bonus, bonus(progress, bonus));
        }
        return new CharacterSheet(progress.level, progress.experience, rules.experienceToLeave(progress.level),
                progress.unspentPoints, rules.maxStat(), (int) progress.mana, (int) maxMana(progress), stats, bonuses);
    }

    @Override
    public Snapshot snapshot() {
        Map<UUID, SavedProgress> all = new HashMap<>();
        byCrawler.forEach((crawler, progress) -> all.put(crawler, new SavedProgress(progress.level, progress.experience,
                progress.unspentPoints, progress.mana, Map.copyOf(progress.stats), Map.copyOf(progress.passives))));
        return new Snapshot(all, lastTick);
    }

    @Override
    public void restore(Snapshot snapshot) {
        lastTick = snapshot.lastTick();
        byCrawler.clear();
        snapshot.byCrawler().forEach((crawler, saved) -> {
            Progress progress = new Progress();
            progress.level = saved.level();
            progress.experience = saved.experience();
            progress.unspentPoints = saved.unspentPoints();
            progress.mana = saved.mana();
            progress.stats.putAll(saved.stats());
            progress.passives.putAll(saved.passives());
            byCrawler.put(crawler, progress);
        });
    }
}
