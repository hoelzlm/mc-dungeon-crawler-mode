package dev.crawlmode.gametest;

import static dev.crawlmode.gametest.CreatureGameTests.PATIENCE;
import static dev.crawlmode.gametest.CreatureGameTests.crawler;
import static dev.crawlmode.gametest.CreatureGameTests.fights;
import static dev.crawlmode.gametest.CreatureGameTests.isHurtBy;
import static dev.crawlmode.gametest.CreatureGameTests.onlyAbilities;
import static dev.crawlmode.gametest.CreatureGameTests.spawn;

import dev.crawlmode.creature.CrawlCreature;
import dev.crawlmode.creature.CreatureTypes;
import dev.crawlmode.creature.GroundMark;
import dev.crawlmode.engine.backlot.PlayDead;
import dev.crawlmode.engine.faction.AbilityKind;
import dev.crawlmode.engine.faction.Rank;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class BacklotCreatureGameTests {
    private static final String STUNTS = "backlot_stunts";
    private static final String PROPS = "backlot_props";
    private static final String CREW = "backlot_crew";
    private static final float BLOW = 10;
    private static final float DEADLY = 1000;

    private BacklotCreatureGameTests() {}

    @CrawlGameTest(maxTicks = PATIENCE)
    static void stairTumblerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, STUNTS, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void wireWalkerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, STUNTS, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void stuntCoordinatorFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, STUNTS, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void cardboardCactusFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, PROPS, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void playerPianoFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, PROPS, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void walkingWardrobeFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, PROPS, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void bestBoyFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, CREW, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void cameraDollyFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, CREW, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void continuityKeeperFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, CREW, Rank.SHAMAN);
    }

    private static boolean strikes(CrawlCreature creature, AbilityKind kind) {
        return !creature.isWindingUp() && creature.act().filter(kind::equals).isPresent();
    }

    private static boolean winds(CrawlCreature creature, AbilityKind kind) {
        return creature.isWindingUp() && creature.act().filter(kind::equals).isPresent();
    }

    private static GameTestSequence untilItWinds(GameTestHelper helper, GameTestSequence sequence, CrawlCreature creature, AbilityKind kind) {
        return sequence.thenWaitUntil(() -> helper.assertTrue(winds(creature, kind), kind + " never begins"));
    }

    private static GameTestSequence untilItStrikes(GameTestHelper helper, GameTestSequence sequence, CrawlCreature creature, AbilityKind kind) {
        return sequence.thenWaitUntil(() -> helper.assertTrue(strikes(creature, kind), kind + " never comes"));
    }

    private static GameTestSequence untilItRests(GameTestHelper helper, GameTestSequence sequence, CrawlCreature creature) {
        return sequence.thenWaitUntil(() -> helper.assertTrue(creature.act().isEmpty(), "it never ends"));
    }

    private static float hit(GameTestHelper helper, ServerPlayer crawler, CrawlCreature creature, float damage) {
        creature.damageCooldownTime = 0;
        float before = creature.getHealth();
        creature.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(crawler), damage);
        creature.damageCooldownTime = 0;
        return before - creature.getHealth();
    }

    private static void stand(GameTestHelper helper, Entity who, double x, double z) {
        Vec3 at = helper.absoluteVec(new Vec3(x, 1, z));
        who.teleportTo(at.x, at.y, at.z);
    }

    private static List<GroundMark> marks(GameTestHelper helper, GroundMark.Form form) {
        return helper.getLevel().getEntities(CreatureTypes.GROUND_MARK.get(),
                AABB.ofSize(helper.absoluteVec(new Vec3(4.5, 2, 4.5)), 16, 6, 16), mark -> mark.form() == form);
    }

    private static void assertUnhurt(GameTestHelper helper, ServerPlayer crawler, CrawlCreature by) {
        helper.assertFalse(isHurtBy(crawler, by), by.getName().getString() + " hurt who answered it well");
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aStairTumblerDiesTwiceAndTheFirstTimeOnlyForTheCamera(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature tumbler = onlyAbilities(spawn(helper, STUNTS, Rank.GRUNT, 6, 4));
        helper.startSequence().thenExecuteAfter(5, () -> {
            hit(helper, crawler, tumbler, DEADLY);
            helper.assertTrue(tumbler.isAlive() && tumbler.isHelpless(), "it does not lie down");
        }).thenIdle(PlayDead.LIES_TICKS / 2).thenExecute(() -> helper.assertTrue(tumbler.isHelpless(), "up too soon"))
                .thenWaitUntil(() -> helper.assertFalse(tumbler.isHelpless(), "it stays down"))
                .thenExecute(() -> {
                    helper.assertValueEqual(tumbler.getHealth(), tumbler.getMaxHealth() / 2, "health after its first death");
                    hit(helper, crawler, tumbler, DEADLY);
                    helper.assertFalse(tumbler.isAlive(), "it dies a third time");
                }).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void anyBlowFinishesATumblerThatLiesDown(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature tumbler = onlyAbilities(spawn(helper, STUNTS, Rank.GRUNT, 6, 4));
        helper.startSequence().thenExecuteAfter(5, () -> hit(helper, crawler, tumbler, DEADLY))
                .thenExecuteAfter(5, () -> {
                    hit(helper, crawler, tumbler, 1);
                    helper.assertFalse(tumbler.isAlive(), "it plays on");
                }).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aWireWalkerSwingsOutAndBackAndHitsBothTimes(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature walker = onlyAbilities(spawn(helper, STUNTS, Rank.ELITE, 7, 4));
        Vec3 start = walker.position();
        int[] hits = {0};
        helper.onEachTick(() -> {
            if (isHurtBy(crawler, walker)) {
                hits[0]++;
                crawler.setHealth(crawler.getMaxHealth());
                crawler.damageCooldownTime = 0;
                stand(helper, crawler, 1.5, 4.5);
            }
        });
        GameTestSequence swung = untilItStrikes(helper, helper.startSequence(), walker, AbilityKind.BACKLOT_SWING)
                .thenWaitUntil(() -> helper.assertTrue(walker.position().distanceTo(start) > 3, "it stays where it is"));
        untilItRests(helper, swung, walker).thenExecute(() -> {
            helper.assertValueEqual(hits[0], 2, "hits of one swing");
            helper.assertTrue(walker.position().subtract(start).horizontalDistance() < 1, "it does not swing back");
            helper.assertFalse(walker.isNoGravity(), "it hangs in the air");
        }).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void squibsAreMarkedInARowAndSpareWhoeverStepsAside(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature coordinator = onlyAbilities(spawn(helper, STUNTS, Rank.SHAMAN, 7, 4));
        GameTestSequence marked = untilItWinds(helper, helper.startSequence(), coordinator, AbilityKind.BACKLOT_SQUIBS).thenExecute(() -> {
            helper.assertTrue(marks(helper, GroundMark.Form.CIRCLE).size() >= 2, "squibs without marks");
            stand(helper, crawler, 1.5, 7.8);
        });
        untilItRests(helper, untilItStrikes(helper, marked, coordinator, AbilityKind.BACKLOT_SQUIBS), coordinator)
                .thenExecute(() -> assertUnhurt(helper, crawler, coordinator)).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void squibsHurtWhoeverStaysOnTheirMarks(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CreatureGameTests.succeedWhenHurt(helper, crawler, onlyAbilities(spawn(helper, STUNTS, Rank.SHAMAN, 7, 4)));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = PATIENCE)
    static void applauseCallsAFallenTumblerUpAgain(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature coordinator = onlyAbilities(spawn(helper, STUNTS, Rank.SHAMAN, 7, 6));
        CrawlCreature tumbler = onlyAbilities(spawn(helper, STUNTS, Rank.GRUNT, 7, 2));
        helper.onEachTick(() -> {
            crawler.setHealth(crawler.getMaxHealth());
            stand(helper, crawler, 1.5, 4.5);
        });
        untilItWinds(helper, helper.startSequence().thenExecuteAfter(2, () -> hit(helper, crawler, tumbler, BLOW)), coordinator, AbilityKind.BACKLOT_ENCORE)
                .thenExecute(() -> hit(helper, crawler, tumbler, DEADLY))
                .thenIdle(PlayDead.LIES_TICKS / 2)
                .thenExecute(() -> helper.assertFalse(tumbler.isHelpless(), "nobody claps it up"))
                .thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aCactusHurtsTwiceWhileItHoldsStillAndAHardBlowSpoilsItsPose(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature cactus = onlyAbilities(spawn(helper, PROPS, Rank.GRUNT, 3, 4));
        GameTestSequence posing = untilItStrikes(helper, helper.startSequence(), cactus, AbilityKind.BACKLOT_POSE).thenExecute(() -> {
            helper.assertValueEqual(hit(helper, crawler, cactus, BLOW / 2), BLOW, "harm to a cactus that holds still");
            helper.assertFalse(marks(helper, GroundMark.Form.CIRCLE).isEmpty(), "its reach is not marked");
            hit(helper, crawler, cactus, BLOW);
        }).thenExecuteAfter(2, () -> helper.assertTrue(cactus.act().isEmpty(), "it holds its pose"));
        posing.thenIdle(30).thenExecute(() -> {
            assertUnhurt(helper, crawler, cactus);
            helper.assertTrue(marks(helper, GroundMark.Form.CIRCLE).isEmpty(), "the mark stays");
        }).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aCactusIsPartOfTheSetUntilSomebodyComesClose(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        stand(helper, crawler, 0.5, 0.5);
        CrawlCreature cactus = spawn(helper, PROPS, Rank.GRUNT, 7, 7);
        Vec3 place = cactus.position();
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            helper.assertTrue(cactus.getTarget() == null && !cactus.isCustomNameVisible(), "it gave itself away");
            helper.assertTrue(cactus.position().distanceTo(place) < 0.1, "it walks about");
            stand(helper, crawler, 5.5, 5.5);
        }).thenWaitUntil(() -> helper.assertTrue(cactus.getTarget() == crawler && cactus.isCustomNameVisible(), "it stays a cactus")).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aPianoPlaysTheWhiteKeysFirstAndThenTheBlackOnes(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature piano = onlyAbilities(spawn(helper, PROPS, Rank.ELITE, 6, 4));
        int[] keys = {0};
        GameTestSequence white = untilItWinds(helper, helper.startSequence(), piano, AbilityKind.BACKLOT_SCALES)
                .thenExecute(() -> keys[0] = marks(helper, GroundMark.Form.LANE).size());
        untilItStrikes(helper, white, piano, AbilityKind.BACKLOT_SCALES).thenExecuteAfter(4, () -> {
            helper.assertValueEqual(keys[0], 4, "white keys");
            helper.assertValueEqual(marks(helper, GroundMark.Form.LANE).size(), 3, "black keys");
        }).thenWaitUntil(() -> helper.assertTrue(isHurtBy(crawler, piano), "no key was struck")).thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = PATIENCE)
    static void aWardrobeMendsWhomItTakesInUntilItIsHitHardEnough(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature wardrobe = onlyAbilities(spawn(helper, PROPS, Rank.SHAMAN, 7, 6));
        CrawlCreature piano = onlyAbilities(spawn(helper, PROPS, Rank.ELITE, 6, 1));
        float[] health = {0};
        GameTestSequence taken = helper.startSequence().thenExecuteAfter(2, () -> {
            hit(helper, crawler, piano, piano.getMaxHealth() / 2);
            health[0] = piano.getHealth();
        });
        untilItStrikes(helper, taken, wardrobe, AbilityKind.BACKLOT_FITTING).thenExecuteAfter(25, () -> {
            helper.assertTrue(piano.position().distanceTo(wardrobe.position()) < 1, "nobody in the wardrobe");
            helper.assertTrue(piano.getHealth() > health[0], "nobody is mended");
            hit(helper, crawler, wardrobe, 4 * BLOW);
        }).thenExecuteAfter(2, () -> helper.assertTrue(wardrobe.act().isEmpty(), "the doors stay open"))
                .thenExecuteAfter(10, () -> helper.assertTrue(wardrobe.act().isEmpty(), "it goes on at once")).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void everybodyInTheLimelightDealsAndTakesMore(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature bestBoy = onlyAbilities(spawn(helper, CREW, Rank.GRUNT, 7, 4));
        healthyUntil(helper, crawler, bestBoy, AbilityKind.BACKLOT_LIMELIGHT);
        untilItStrikes(helper, helper.startSequence(), bestBoy, AbilityKind.BACKLOT_LIMELIGHT).thenExecute(() -> {
            helper.assertValueEqual(marks(helper, GroundMark.Form.LIMELIGHT).size(), 1, "lights");
            helper.assertValueEqual(hit(helper, crawler, bestBoy, BLOW), 1.5F * BLOW, "harm done from the light");
            stand(helper, crawler, 1.5, 0.5);
            helper.assertValueEqual(hit(helper, crawler, bestBoy, BLOW), BLOW, "harm done from the dark");
        }).thenExecuteAfter(30, () -> {
            Vec3 light = marks(helper, GroundMark.Form.LIMELIGHT).getFirst().position();
            helper.assertTrue(light.distanceTo(crawler.position()) < 3, "the light does not follow");
            hit(helper, crawler, bestBoy, DEADLY);
        }).thenExecuteAfter(3, () -> helper.assertTrue(marks(helper, GroundMark.Form.LIMELIGHT).isEmpty(), "the light outlives him")).thenSucceed();
    }

    private static void faceTheFlash(GameTestHelper helper, boolean lookingIntoIt, BiConsumer<ServerPlayer, CrawlCreature> seen) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature dolly = onlyAbilities(spawn(helper, CREW, Rank.ELITE, 6, 4));
        helper.onEachTick(() -> {
            Vec3 ahead = dolly.position().subtract(crawler.position()).scale(lookingIntoIt ? 1 : -1);
            float yaw = (float) Math.toDegrees(Math.atan2(-ahead.x, ahead.z));
            crawler.setYRot(yaw);
            crawler.setYHeadRot(yaw);
            crawler.setXRot(0);
            if (!strikes(dolly, AbilityKind.BACKLOT_FLASH)) {
                crawler.setHealth(crawler.getMaxHealth());
                crawler.damageCooldownTime = 0;
                stand(helper, crawler, 1.5, 4.5);
            }
        });
        untilItStrikes(helper, untilItWinds(helper, helper.startSequence(), dolly, AbilityKind.BACKLOT_FLASH), dolly, AbilityKind.BACKLOT_FLASH)
                .thenExecute(() -> seen.accept(crawler, dolly)).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aFlashBlindsWhoeverLooksIntoIt(GameTestHelper helper) {
        faceTheFlash(helper, true, (crawler, dolly) -> {
            helper.assertTrue(isHurtBy(crawler, dolly), "no harm");
            helper.assertTrue(crawler.hasEffect(MobEffects.BLINDNESS), "not blinded");
        });
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aFlashDoesNothingToWhoeverLooksAway(GameTestHelper helper) {
        faceTheFlash(helper, false, (crawler, dolly) -> {
            assertUnhurt(helper, crawler, dolly);
            helper.assertFalse(crawler.hasEffect(MobEffects.BLINDNESS), "blinded from behind");
        });
    }

    private static void healthyUntil(GameTestHelper helper, ServerPlayer crawler, CrawlCreature creature, AbilityKind kind) {
        boolean[] begun = new boolean[1];
        helper.onEachTick(() -> {
            begun[0] |= winds(creature, kind);
            if (!begun[0]) {
                crawler.setHealth(crawler.getMaxHealth());
            }
        });
    }

    private static GameTestSequence marked(GameTestHelper helper, ServerPlayer crawler, CrawlCreature keeper) {
        healthyUntil(helper, crawler, keeper, AbilityKind.BACKLOT_CONTINUITY);
        return untilItStrikes(helper, helper.startSequence(), keeper, AbilityKind.BACKLOT_CONTINUITY)
                .thenExecute(() -> helper.assertValueEqual(marks(helper, GroundMark.Form.REFUGE).size(), 1, "marks to stand on"));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void whoeverIsBackOnTheirMarkInTimeKeepsTheContinuity(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature keeper = onlyAbilities(spawn(helper, CREW, Rank.SHAMAN, 7, 4));
        untilItRests(helper, marked(helper, crawler, keeper).thenExecute(() -> stand(helper, crawler, 1.5, 7.5))
                .thenExecuteAfter(40, () -> stand(helper, crawler, 1.5, 4.5)), keeper)
                .thenExecute(() -> assertUnhurt(helper, crawler, keeper)).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void whoeverLeavesTheirMarkIsAContinuityError(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature keeper = onlyAbilities(spawn(helper, CREW, Rank.SHAMAN, 7, 4));
        untilItRests(helper, marked(helper, crawler, keeper).thenExecute(() -> stand(helper, crawler, 1.5, 7.5)), keeper)
                .thenExecute(() -> helper.assertTrue(isHurtBy(crawler, keeper), "nobody noticed")).thenSucceed();
    }
}
