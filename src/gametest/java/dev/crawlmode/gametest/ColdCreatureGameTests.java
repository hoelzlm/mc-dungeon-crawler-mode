package dev.crawlmode.gametest;

import static dev.crawlmode.gametest.CreatureGameTests.PATIENCE;
import static dev.crawlmode.gametest.CreatureGameTests.crawler;
import static dev.crawlmode.gametest.CreatureGameTests.fights;
import static dev.crawlmode.gametest.CreatureGameTests.onlyAbilities;
import static dev.crawlmode.gametest.CreatureGameTests.succeedWhenHurt;

import dev.crawlmode.creature.CrawlCreature;
import dev.crawlmode.creature.CreatureTypes;
import dev.crawlmode.creature.GroundMark;
import dev.crawlmode.creature.ParcelCreature;
import dev.crawlmode.engine.faction.AbilityKind;
import dev.crawlmode.engine.faction.Rank;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

final class ColdCreatureGameTests {
    private static final String BUTCHERS = "cold_cuts";
    private static final String PARCELS = "cold_returns";
    private static final String TEAM = "cold_haul";
    private static final int STURDY = 100;

    private ColdCreatureGameTests() {}

    private static boolean does(CrawlCreature creature, AbilityKind kind) {
        return creature.act().filter(kind::equals).isPresent();
    }

    private static boolean winds(CrawlCreature creature, AbilityKind kind) {
        return creature.isWindingUp() && does(creature, kind);
    }

    private static ServerPlayer sturdy(GameTestHelper helper, double x, double z) {
        ServerPlayer crawler = crawler(helper);
        crawler.getAttribute(Attributes.MAX_HEALTH).setBaseValue(STURDY);
        crawler.setHealth(STURDY);
        move(helper, crawler, x, z);
        helper.onEachTick(() -> {
            if (crawler.getLastDamageSource() != null && crawler.getLastDamageSource().getEntity() != null
                    && !crawler.getLastDamageSource().getEntity().entityTags().contains(ownTag(helper))) {
                crawler.setHealth(crawler.getMaxHealth());
            }
        });
        return crawler;
    }

    private static String ownTag(GameTestHelper helper) {
        return "of" + helper.absolutePos(BlockPos.ZERO).asLong();
    }

    private static CrawlCreature spawn(GameTestHelper helper, String faction, Rank rank, int x, int z) {
        CrawlCreature creature = CreatureGameTests.spawn(helper, faction, rank, x, z);
        creature.addTag(ownTag(helper));
        return creature;
    }

    private static void move(GameTestHelper helper, ServerPlayer crawler, double x, double z) {
        crawler.snapTo(helper.absoluteVec(new Vec3(x, 1, z)), crawler.getYRot(), 0);
    }

    private static void face(ServerPlayer crawler, Vec3 at) {
        Vec3 way = at.subtract(crawler.position());
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        crawler.setYRot(yaw);
        crawler.setYHeadRot(yaw);
    }

    private static void hit(GameTestHelper helper, ServerPlayer from, LivingEntity creature, float damage) {
        creature.damageCooldownTime = 0;
        creature.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(from), damage);
    }

    private static List<? extends GroundMark> marks(CrawlCreature near, GroundMark.Form form) {
        return near.level().getEntitiesOfClass(GroundMark.class, near.getBoundingBox().inflate(9), mark -> mark.form() == form);
    }

    private static void unhurt(GameTestHelper helper, ServerPlayer crawler, String where) {
        helper.assertValueEqual(crawler.getHealth(), crawler.getMaxHealth(), "health " + where);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void blockHandFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, BUTCHERS, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void nightCarverFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, BUTCHERS, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void saltCurerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, BUTCHERS, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void snappingParcelOpensAndHurtsACrawler(GameTestHelper helper) {
        succeedWhenHurt(helper, crawler(helper), spawn(helper, PARCELS, Rank.GRUNT, 4, 4));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void fragileCrateFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, PARCELS, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void dispatchClerkFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, PARCELS, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void sledgeHoundFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, TEAM, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void driftOxFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, TEAM, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void sledgeDriverFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, TEAM, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aFlyingCleaverHitsOnItsWayOutAndOnItsWayBack(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 2.5, 4.5);
        CrawlCreature butcher = onlyAbilities(spawn(helper, BUTCHERS, Rank.GRUNT, 7, 4));
        int[] hits = {0};
        helper.onEachTick(() -> {
            if (winds(butcher, AbilityKind.COLD_BOOMERANG)) {
                hits[0] = 0;
                crawler.setHealth(crawler.getMaxHealth());
            } else if (crawler.getHealth() < crawler.getMaxHealth()) {
                hits[0]++;
                crawler.setHealth(crawler.getMaxHealth());
            }
        });
        helper.succeedWhen(() -> helper.assertValueEqual(hits[0], 2, "hits of one throw"));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void whoStepsOffTheLaneIsMissedByTheCleaver(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 2.5, 4.5);
        CrawlCreature butcher = onlyAbilities(spawn(helper, BUTCHERS, Rank.GRUNT, 7, 4));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(winds(butcher, AbilityKind.COLD_BOOMERANG), "no throw"))
                .thenIdle(5).thenExecute(() -> move(helper, crawler, 2.5, 7.5))
                .thenWaitUntil(() -> helper.assertFalse(does(butcher, AbilityKind.COLD_BOOMERANG), "still thrown"))
                .thenExecute(() -> unhurt(helper, crawler, "beside the lane")).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void threeMarkedCutsHitTheFrontAndSpareTheBack(GameTestHelper helper) {
        ServerPlayer front = sturdy(helper, 3.5, 4.5);
        ServerPlayer behind = sturdy(helper, 8.4, 4.5);
        behind.getAbilities().invulnerable = true;
        CrawlCreature carver = onlyAbilities(spawn(helper, BUTCHERS, Rank.ELITE, 6, 4));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(winds(carver, AbilityKind.COLD_CARVE), "no cut"))
                .thenExecute(() -> {
                    helper.assertValueEqual(marks(carver, GroundMark.Form.LANE).size(), 3, "lanes");
                    behind.getAbilities().invulnerable = false;
                    front.setHealth(front.getMaxHealth());
                })
                .thenWaitUntil(() -> helper.assertFalse(does(carver, AbilityKind.COLD_CARVE), "still cutting"))
                .thenExecute(() -> {
                    helper.assertTrue(front.getHealth() < front.getMaxHealth(), "the cuts missed");
                    unhurt(helper, behind, "behind the carver");
                }).thenSucceed();
    }

    private static CrawlCreature preserved(GameTestHelper helper, ServerPlayer crawler) {
        CrawlCreature mate = onlyAbilities(spawn(helper, BUTCHERS, Rank.GRUNT, 6, 2));
        onlyAbilities(spawn(helper, BUTCHERS, Rank.SHAMAN, 7, 6));
        hit(helper, crawler, mate, 30);
        return mate;
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aWoundedButcherHealsInsideTheThickIce(GameTestHelper helper) {
        CrawlCreature mate = preserved(helper, sturdy(helper, 1.5, 4.5));
        float[] before = {0};
        helper.startSequence().thenExecute(() -> before[0] = mate.getHealth())
                .thenWaitUntil(() -> helper.assertTrue(mate.isInThickIce(), "not on ice"))
                .thenWaitUntil(() -> helper.assertTrue(mate.getHealth() > before[0] + 10, "healed only to " + mate.getHealth()))
                .thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void breakingTheThickIceEndsTheHealing(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        CrawlCreature mate = preserved(helper, crawler);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(mate.isInThickIce(), "not on ice"))
                .thenExecute(() -> {
                    float before = mate.getHealth();
                    hit(helper, crawler, mate, 20);
                    helper.assertValueEqual(mate.getHealth(), before, "health inside the ice");
                    helper.assertTrue(mate.isInThickIce(), "one blow is enough");
                    hit(helper, crawler, mate, 20);
                    helper.assertFalse(mate.isInThickIce(), "the ice holds");
                }).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void hittingAFragileCrateMakesItBurst(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 4, 4.5);
        CrawlCreature crate = onlyAbilities(spawn(helper, PARCELS, Rank.ELITE, 6, 4));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!crate.isWindingUp() && does(crate, AbilityKind.COLD_FRAGILE), "not fragile"))
                .thenIdle(20).thenExecute(() -> {
                    unhurt(helper, crawler, "beside a crate nobody hits");
                    hit(helper, crawler, crate, 5);
                }).thenIdle(3).thenExecute(() -> helper.assertTrue(crawler.getHealth() < crawler.getMaxHealth(), "no shards"))
                .thenSucceed();
    }

    private static CrawlCreature colleague(GameTestHelper helper) {
        return onlyAbilities(spawn(helper, PARCELS, Rank.ELITE, 7, 1));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aDeliveredColleagueLandsOnTheMark(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        CrawlCreature colleague = colleague(helper);
        CrawlCreature clerk = onlyAbilities(spawn(helper, PARCELS, Rank.SHAMAN, 7, 6));
        succeedWhenHurt(helper, crawler, clerk);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(colleague.distanceTo(crawler) < 2.5F, "not delivered"));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aDeliveryNobodyWaitsForFreezesInItsPlace(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        CrawlCreature colleague = colleague(helper);
        CrawlCreature clerk = onlyAbilities(spawn(helper, PARCELS, Rank.SHAMAN, 7, 6));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(winds(clerk, AbilityKind.COLD_DELIVERY), "no delivery"))
                .thenIdle(5).thenExecute(() -> move(helper, crawler, 2, 0.7))
                .thenWaitUntil(() -> helper.assertTrue(colleague.isInIce(), "it stands ready to hit"))
                .thenExecute(() -> helper.assertTrue(helper.relativeVec(colleague.position()).distanceTo(new Vec3(1.5, 1, 4.5)) < 1.5,
                        "it landed at " + helper.relativeVec(colleague.position()))).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aRollingSnowballHitsWhoeverStaysInItsLane(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        CrawlCreature ox = onlyAbilities(spawn(helper, TEAM, Rank.ELITE, 6, 4));
        succeedWhenHurt(helper, crawler, ox);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void theWholeTeamRunsAtTheWhip(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        CrawlCreature one = onlyAbilities(spawn(helper, TEAM, Rank.ELITE, 5, 2));
        CrawlCreature other = onlyAbilities(spawn(helper, TEAM, Rank.ELITE, 5, 6));
        CrawlCreature driver = onlyAbilities(spawn(helper, TEAM, Rank.SHAMAN, 7, 4));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(winds(driver, AbilityKind.COLD_MUSH), "no whip"))
                .thenWaitUntil(() -> helper.assertTrue(marks(driver, GroundMark.Form.LANE).size() >= 2, "too few lanes"))
                .thenWaitUntil(() -> {
                    helper.assertTrue(Math.min(one.distanceTo(crawler), other.distanceTo(crawler)) < 2.5F, "nobody ran");
                    helper.assertTrue(crawler.getHealth() < crawler.getMaxHealth(), "nobody hit");
                }).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aHoundKeepsItsDistanceWhileItIsWatched(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        CrawlCreature hound = spawn(helper, TEAM, Rank.GRUNT, 6, 4);
        hound.setTarget(crawler);
        helper.onEachTick(() -> face(crawler, hound.position()));
        helper.startSequence().thenExecuteFor(80, () -> unhurt(helper, crawler, "in front of a watched hound"))
                .thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aHoundOnItsWayStopsWhenItIsWatched(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        crawler.setGameMode(GameType.CREATIVE);
        CrawlCreature hound = spawn(helper, TEAM, Rank.GRUNT, 6, 4);
        helper.onEachTick(() -> face(crawler, hound.position()));
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            crawler.setGameMode(GameType.SURVIVAL);
            hound.getNavigation().moveTo(crawler, 1);
            hound.setTarget(crawler);
        }).thenExecuteFor(80, () -> {
            unhurt(helper, crawler, "in front of a watched hound");
            helper.assertTrue(hound.distanceTo(crawler) > 4, "it comes as close as " + hound.distanceTo(crawler));
        }).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aHoundRushesInAsSoonAsNobodyLooks(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        CrawlCreature hound = spawn(helper, TEAM, Rank.GRUNT, 6, 4);
        helper.onEachTick(() -> face(crawler, crawler.position().scale(2).subtract(hound.position())));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(hound.getTarget() == crawler, "not noticed"))
                .thenIdle(70).thenExecute(() -> helper.assertTrue(crawler.getHealth() < crawler.getMaxHealth(), "it waits behind a turned back"))
                .thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aParcelStaysShutUntilSomebodyIsClose(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        ParcelCreature parcel = (ParcelCreature) spawn(helper, PARCELS, Rank.GRUNT, 7, 4);
        Vec3 before = parcel.position();
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            helper.assertTrue(parcel.isClosed(), "open at six blocks");
            helper.assertTrue(parcel.position().distanceTo(before) < 0.1, "a shut parcel walks");
            move(helper, crawler, 5, 4.5);
        }).thenWaitUntil(() -> helper.assertFalse(parcel.isClosed(), "still shut")).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aShutParcelTakesHalfTheHarmAndOpensWhenItIsHit(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 1.5, 4.5);
        ParcelCreature parcel = (ParcelCreature) spawn(helper, PARCELS, Rank.GRUNT, 7, 4);
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            hit(helper, crawler, parcel, 10);
            helper.assertValueEqual(parcel.getMaxHealth() - parcel.getHealth(), 5.0F, "harm through the lid");
        }).thenWaitUntil(() -> helper.assertFalse(parcel.isClosed(), "still shut")).thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aFrozenMonsterStandsStillAndIsBrittle(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 4.2, 4.5);
        CrawlCreature butcher = spawn(helper, BUTCHERS, Rank.GRUNT, 5, 4);
        butcher.freeze(60);
        Vec3 before = butcher.position();
        helper.startSequence().thenExecuteFor(50, () -> {
            unhurt(helper, crawler, "beside a frozen butcher");
            helper.assertTrue(butcher.position().distanceTo(before) < 0.01, "a frozen butcher walks");
        }).thenExecute(() -> {
            hit(helper, crawler, butcher, 10);
            helper.assertValueEqual(butcher.getMaxHealth() - butcher.getHealth(), 15.0F, "harm to a brittle butcher");
        }).thenWaitUntil(() -> helper.assertFalse(butcher.isInIce(), "still frozen"))
                .thenWaitUntil(() -> helper.assertTrue(crawler.getHealth() < crawler.getMaxHealth(), "it never thaws"))
                .thenSucceed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aThrownCleaverLeavesNothingBehind(GameTestHelper helper) {
        ServerPlayer crawler = sturdy(helper, 2.5, 4.5);
        CrawlCreature butcher = onlyAbilities(spawn(helper, BUTCHERS, Rank.GRUNT, 7, 4));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(cleavers(crawler) == 1, "no cleaver"))
                .thenExecute(butcher::discard).thenIdle(8)
                .thenExecute(() -> helper.assertValueEqual(cleavers(crawler), 0, "cleavers without a butcher")).thenSucceed();
    }

    private static int cleavers(ServerPlayer near) {
        return near.level().getEntities(CreatureTypes.COLD_PROP.get(), near.getBoundingBox().inflate(8), prop -> true).size();
    }
}
