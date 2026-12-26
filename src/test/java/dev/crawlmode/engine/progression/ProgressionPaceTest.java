package dev.crawlmode.engine.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.LootTier;
import dev.crawlmode.engine.faction.Bodies;
import dev.crawlmode.engine.faction.FactionAreas;
import dev.crawlmode.engine.faction.Factions;
import dev.crawlmode.engine.faction.PlannedSpawn;
import dev.crawlmode.engine.faction.SpawnPlanner;
import dev.crawlmode.engine.floorgen.FloorLayout;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.floorgen.TemplateLibrary;
import java.io.StringReader;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProgressionPaceTest {
    private static final UUID CRAWLER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final double SHARE_OF_MONSTERS_KILLED = 0.6;
    private static final int WORLDS = 20;
    private static final int LEVELS_OF_LUCK = 2;
    private static final int VERMIN_ON_A_FLOOR = 120;
    private static final Factions FACTIONS = Factions.shipped();

    private static List<PlannedSpawn> monstersOn(FloorSpec spec, long worldSeed) {
        long seed = spec.seedFor(worldSeed);
        FloorLayout layout = FloorLayout.generate(seed, TemplateLibrary.shipped(spec), spec);
        FactionAreas areas = FactionAreas.assign(FACTIONS.forFloor(spec.floor()), layout.areaCount());
        return layout.cells().stream().flatMap(cell -> SpawnPlanner.forCell(cell, areas, Bodies::of, seed).stream()).toList();
    }

    private static void clear(Progression progression, FloorSpec spec, long worldSeed) {
        List<PlannedSpawn> monsters = monstersOn(spec, worldSeed);
        monsters.stream().limit(Math.round(monsters.size() * SHARE_OF_MONSTERS_KILLED))
                .forEach(spawn -> progression.mobKilled(CRAWLER, spawn.mob().rank(), spec.floor()));
        for (int boss = 0; boss < 2; boss++) {
            progression.bossKilled(CRAWLER, LootTier.GOLD, spec.floor());
        }
    }

    private static int level(Progression progression) {
        return progression.sheet(CRAWLER).orElseThrow().level();
    }

    private static Progression crawler() {
        Progression progression = new Progression(ProgressionRules.load(new StringReader(ProgressionRulesTest.shippedText())));
        progression.begin(CRAWLER);
        return progression;
    }

    private static void play(Progression progression, FloorSpec spec, long world) {
        clear(progression, spec, world);
        progression.descended(CRAWLER, spec.floor());
    }

    private static void collectAchievements(Progression progression) {
        List.of(LootTier.COPPER, LootTier.COPPER, LootTier.SILVER, LootTier.SILVER, LootTier.SILVER,
                LootTier.SILVER, LootTier.GOLD, LootTier.GOLD).forEach(tier -> progression.achieved(CRAWLER, tier));
    }

    @Test
    void clearingMostOfAFloorLeadsFromItsFirstLevelToItsLast() {
        for (FloorSpec spec : FloorSpec.ALL) {
            for (long world = 0; world < WORLDS; world++) {
                Progression progression = crawler();
                progression.raiseTo(CRAWLER, spec.fromLevel());
                assertEquals(spec.fromLevel(), level(progression));
                if (spec.floor() == 1) {
                    collectAchievements(progression);
                }
                play(progression, spec, world);
                int after = level(progression);
                assertTrue(Math.abs(after - spec.toLevel()) <= LEVELS_OF_LUCK, "Floor " + spec.floor() + " world " + world + ": " + after);
            }
        }
    }

    private static void playWithVermin(Progression progression, FloorSpec spec, long world) {
        for (int kill = 0; kill < VERMIN_ON_A_FLOOR; kill++) {
            progression.verminKilled(CRAWLER, spec.floor(), 1);
        }
        play(progression, spec, world);
    }

    @Test
    void verminOnEveryFloorDoNotLetTheLevelsRunAway() {
        for (long world = 0; world < WORLDS; world++) {
            Progression progression = crawler();
            collectAchievements(progression);
            for (FloorSpec spec : FloorSpec.ALL) {
                playWithVermin(progression, spec, world);
                int after = level(progression);
                assertTrue(after <= spec.toLevel() + LEVELS_OF_LUCK + 1, "Floor " + spec.floor() + " world " + world + ": " + after);
            }
        }
    }

    @Test
    void everyFloorBeginsAtTheLevelTheOneAboveEndsWith() {
        assertEquals(1, FloorSpec.ALL.getFirst().fromLevel());
        for (int floor = 1; floor < FloorSpec.ALL.size(); floor++) {
            assertEquals(FloorSpec.ALL.get(floor - 1).toLevel(), FloorSpec.ALL.get(floor).fromLevel(), "Floor " + (floor + 1));
        }
    }

    @Test
    void aWholeCrawlEndsCloseBelowTheHighestLevel() {
        int highest = ProgressionRules.load(new StringReader(ProgressionRulesTest.shippedText())).maxLevel();
        for (long world = 0; world < WORLDS; world++) {
            Progression progression = crawler();
            collectAchievements(progression);
            for (FloorSpec spec : FloorSpec.ALL) {
                play(progression, spec, world);
            }
            assertTrue(level(progression) >= FloorSpec.last().toLevel() - 5 && level(progression) <= highest, "world " + world + ": " + level(progression));
        }
    }
}
