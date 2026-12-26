package dev.crawlmode.engine.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.crawlmode.engine.Effect;
import dev.crawlmode.engine.HostLine;
import dev.crawlmode.engine.HostLineSource;
import dev.crawlmode.engine.LootTier;
import dev.crawlmode.engine.faction.Rank;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProgressionTest {
    private static final UUID CRAWLER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final HostLineSource HOST = topic -> Optional.of(new HostLine(topic, topic + " {level}"));
    private static final String RULES = """
            max-level | 4
            points-per-level | 3
            max-stat | 5
            curve | 100 | 50
            late-levels | 3 | 1
            award | kill.grunt | 10
            award | kill.elite | 20
            award | kill.shaman | 30
            award | kill.vermin | 4
            award | boss.gold | 100
            award | boss.radiant | 200
            award | boss.midnight | 300
            award | boss.jackpot | 400
            award | descent | 80
            award | achievement.copper | 1
            award | achievement.silver | 2
            award | achievement.gold | 3
            award | achievement.radiant | 5000
            award | achievement.midnight | 6000
            award | achievement.jackpot | 7000
            mana | 40 | 2
            per-point | melee-damage | 0.5
            per-point | movement-speed | 0.02
            per-point | attack-speed | 0.03
            per-point | max-health | 2
            per-point | max-mana | 10
            per-point | mana-regeneration | 1
            per-point | spell-power | 0.1
            per-point | audience-growth | 0.2
            per-point | price-discount | 0.04
            """;

    private final Progression progression = new Progression(ProgressionRules.load(new StringReader(RULES)));

    @BeforeEach
    void begin() {
        progression.begin(CRAWLER);
    }

    private CharacterSheet sheet() {
        return progression.sheet(CRAWLER).orElseThrow();
    }

    @Test
    void aCrawlerBeginsAtLevelOneWithFullManaAndNothingToSpend() {
        assertEquals(1, sheet().level());
        assertEquals(100, sheet().experienceForNextLevel());
        assertEquals(0, sheet().unspentPoints());
        assertEquals(40, sheet().mana());
        assertEquals(40, sheet().maxMana());
    }

    @Test
    void killsGiveExperienceByRankTimesTheFloorFactor() {
        progression.mobKilled(CRAWLER, Rank.GRUNT, 1);
        assertEquals(10, sheet().experience());
        progression.mobKilled(CRAWLER, Rank.SHAMAN, 2);
        assertEquals(2, sheet().level());
        assertEquals(0, sheet().experience());
    }

    @Test
    void bossesGiveExperienceByTierTimesTheFloorFactor() {
        progression.bossKilled(CRAWLER, LootTier.GOLD, 1);
        assertEquals(2, sheet().level());
        progression.bossKilled(CRAWLER, LootTier.RADIANT, 2);
        assertEquals(4, sheet().level());
    }

    @Test
    void experienceBeyondALevelCarriesOverAndEachLevelCostsMore() {
        progression.descended(CRAWLER, 1);
        progression.descended(CRAWLER, 1);
        assertEquals(2, sheet().level());
        assertEquals(60, sheet().experience());
        assertEquals(150, sheet().experienceForNextLevel());
        assertEquals(3, sheet().unspentPoints());
    }

    @Test
    void raisingToALevelGivesItsPointsAndNeverLowersOne() {
        progression.mobKilled(CRAWLER, Rank.GRUNT, 1);
        progression.raiseTo(CRAWLER, 3);
        assertEquals(3, sheet().level());
        assertEquals(0, sheet().experience());
        assertEquals(6, sheet().unspentPoints());
        progression.raiseTo(CRAWLER, 2);
        assertEquals(3, sheet().level());
        progression.raiseTo(CRAWLER, 99);
        assertEquals(4, sheet().level());
    }

    @Test
    void lateLevelsCostMore() {
        Progression slower = new Progression(ProgressionRules.load(new StringReader(RULES.replace("late-levels | 3 | 1", "late-levels | 3 | 2"))));
        slower.begin(CRAWLER);
        slower.raiseTo(CRAWLER, 2);
        assertEquals(150, slower.sheet(CRAWLER).orElseThrow().experienceForNextLevel());
        slower.raiseTo(CRAWLER, 3);
        assertEquals(400, slower.sheet(CRAWLER).orElseThrow().experienceForNextLevel());
    }

    @Test
    void levelsStopAtTheHighestLevel() {
        progression.achieved(CRAWLER, LootTier.RADIANT);
        assertEquals(4, sheet().level());
        assertEquals(0, sheet().experience());
        assertTrue(sheet().atMaxLevel());
        assertEquals(9, sheet().unspentPoints());
    }

    @Test
    void theHostAnnouncesTheLevelReachedOnceEvenForSeveralLevels() {
        progression.updates(HOST);
        progression.achieved(CRAWLER, LootTier.RADIANT);
        assertEquals(List.of(new Effect.HostSays(CRAWLER, new HostLine("level-up", "level-up 4")),
                new Effect.ShowCharacterSheet(CRAWLER, sheet())), progression.updates(HOST));
    }

    @Test
    void pointsRaiseAStatAndItsBonuses() {
        progression.achieved(CRAWLER, LootTier.RADIANT);
        progression.spendPoints(CRAWLER, "might", 2);
        progression.spendPoints(CRAWLER, "agility", 1);
        assertEquals(2, sheet().stat(Stat.MIGHT));
        assertEquals(6, sheet().unspentPoints());
        assertEquals(1.0, progression.bonus(CRAWLER, Bonus.MELEE_DAMAGE), 1e-9);
        assertEquals(0.02, progression.bonus(CRAWLER, Bonus.MOVEMENT_SPEED), 1e-9);
        assertEquals(0.03, sheet().bonus(Bonus.ATTACK_SPEED), 1e-9);
        assertEquals(0.0, progression.bonus(CRAWLER, Bonus.MAX_HEALTH), 1e-9);
    }

    @Test
    void anInvalidSpendingChangesNothing() {
        progression.achieved(CRAWLER, LootTier.RADIANT);
        progression.updates(HOST);
        CharacterSheet before = sheet();
        progression.spendPoints(CRAWLER, "might", 0);
        progression.spendPoints(CRAWLER, "might", -3);
        progression.spendPoints(CRAWLER, "might", 6);
        progression.spendPoints(CRAWLER, "might", 10);
        progression.spendPoints(CRAWLER, "might", Integer.MAX_VALUE);
        progression.spendPoints(CRAWLER, "luck", 1);
        progression.spendPoints(STRANGER, "might", 1);
        assertEquals(before, sheet());
        assertEquals(List.of(), progression.updates(HOST));
    }

    @Test
    void theSheetTellsHowManyPointsAStatStillTakes() {
        progression.descended(CRAWLER, 2);
        assertEquals(3, sheet().spendableOn(Stat.VIGOR));
        progression.achieved(CRAWLER, LootTier.RADIANT);
        progression.spendPoints(CRAWLER, "vigor", 3);
        assertEquals(2, sheet().spendableOn(Stat.VIGOR));
        progression.boost(CRAWLER, Map.of(Stat.VIGOR, 9), Map.of());
        assertEquals(0, sheet().spendableOn(Stat.VIGOR));
    }

    @Test
    void morePointsThanLeftAreRefusedAsAWhole() {
        progression.descended(CRAWLER, 2);
        progression.spendPoints(CRAWLER, "vigor", 4);
        assertEquals(0, sheet().stat(Stat.VIGOR));
        assertEquals(3, sheet().unspentPoints());
    }

    @Test
    void manaIsSpentOnlyWhenThereIsEnough() {
        assertTrue(progression.spendMana(CRAWLER, 30));
        assertEquals(10, sheet().mana());
        assertFalse(progression.spendMana(CRAWLER, 11));
        assertEquals(10, sheet().mana());
        assertFalse(progression.spendMana(STRANGER, 0));
    }

    @Test
    void manaComesBackOverTimeUpToThePool() {
        progression.tick(1000, Set.of(CRAWLER));
        progression.spendMana(CRAWLER, 30);
        progression.tick(1100, Set.of(CRAWLER));
        assertEquals(20, sheet().mana());
        progression.tick(5000, Set.of(CRAWLER));
        assertEquals(40, sheet().mana());
    }

    @Test
    void restoredManaFillsThePoolButNeverOverfillsIt() {
        progression.spendMana(CRAWLER, 30);
        progression.restoreMana(CRAWLER, 20);
        assertEquals(30, sheet().mana());
        progression.restoreMana(CRAWLER, 20);
        assertEquals(40, sheet().mana());
    }

    @Test
    void manaDoesNotComeBackWhileTheCrawlerIsAway() {
        progression.tick(0, Set.of(CRAWLER));
        progression.spendMana(CRAWLER, 30);
        progression.tick(200, Set.of());
        assertEquals(10, sheet().mana());
    }

    @Test
    void witsDeepenThePoolAndSpeedUpItsReturn() {
        progression.achieved(CRAWLER, LootTier.RADIANT);
        progression.spendPoints(CRAWLER, "wits", 3);
        assertEquals(70, sheet().maxMana());
        assertEquals(40, sheet().mana());
        progression.tick(0, Set.of(CRAWLER));
        progression.tick(20, Set.of(CRAWLER));
        assertEquals(45, sheet().mana());
    }

    @Test
    void aBoostAddsStatsAndPassivesBeyondPointsAndMaximum() {
        progression.achieved(CRAWLER, LootTier.RADIANT);
        progression.spendPoints(CRAWLER, "might", 5);
        progression.boost(CRAWLER, Map.of(Stat.MIGHT, 2, Stat.WITS, -4), Map.of(Bonus.MAX_HEALTH, 6.0));
        assertEquals(7, sheet().stat(Stat.MIGHT));
        assertEquals(3.5, progression.bonus(CRAWLER, Bonus.MELEE_DAMAGE), 1e-9);
        assertEquals(6.0, progression.bonus(CRAWLER, Bonus.MAX_HEALTH), 1e-9);
        assertEquals(0, sheet().stat(Stat.WITS));
        assertEquals(40, sheet().maxMana());
    }

    @Test
    void updatesAreSentOnlyWhenSomethingVisibleChanged() {
        assertEquals(List.of(new Effect.ShowCharacterSheet(CRAWLER, sheet())), progression.updates(HOST));
        progression.tick(0, Set.of(CRAWLER));
        progression.tick(50, Set.of(CRAWLER));
        assertEquals(List.of(), progression.updates(HOST));
    }

    @Test
    void endingForgetsEverythingAndSaysSoOnce() {
        progression.descended(CRAWLER, 2);
        progression.updates(HOST);
        progression.end(CRAWLER);
        assertEquals(List.of(new Effect.ClearCharacterSheet(CRAWLER)), progression.updates(HOST));
        assertEquals(Optional.empty(), progression.sheet(CRAWLER));
        assertEquals(0.0, progression.bonus(CRAWLER, Bonus.MELEE_DAMAGE), 1e-9);
        assertEquals(List.of(), progression.updates(HOST));
        progression.begin(CRAWLER);
        assertEquals(1, sheet().level());
    }

    @Test
    void beginningTwiceKeepsTheProgress() {
        progression.mobKilled(CRAWLER, Rank.GRUNT, 1);
        progression.begin(CRAWLER);
        assertEquals(10, sheet().experience());
    }
}
