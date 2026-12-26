package dev.crawlmode.adapter;

import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.creature.CrawlCreature;
import dev.crawlmode.engine.DoorPos;
import dev.crawlmode.engine.Event;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.progression.CharacterSheet;
import dev.crawlmode.engine.settings.CrawlSettings;
import dev.crawlmode.engine.vermin.Encounters;
import dev.crawlmode.engine.vermin.Haunts;
import dev.crawlmode.engine.vermin.Pack;
import dev.crawlmode.engine.vermin.VerminAmount;
import dev.crawlmode.engine.vermin.VerminKind;
import dev.crawlmode.engine.vermin.VerminKinds;
import dev.crawlmode.gametest.Awake;
import dev.crawlmode.gametest.CrawlGameTest;
import dev.crawlmode.gametest.Crawls;
import dev.crawlmode.gametest.Enchanted;
import dev.crawlmode.gametest.MockCrawlers;
import dev.crawlmode.network.CharacterSheetPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class VerminGameTests {
    private static final int LONG = 6000;
    private static final int AROUND = 28;
    private static final int TRIES = 40;
    private static final int MOST_HITS = 3;
    private static final int UNTIL_THE_WEAPON_COUNTS = 5;
    private static final int BITES_WATCHED = 4;
    private static final int BETWEEN_BITES = 28;
    private static final int FAR_AWAY = 100;
    private static final int WALK = 1600;
    private static final BlockPos STAND = new BlockPos(4, 1, 4);

    private VerminGameTests() {}

    private static VerminKind kind(int floor) {
        return VerminKinds.shipped().forFloor(floor).getFirst();
    }

    private static ServerPlayer crawlerOnFloorOne(GameTestHelper helper) {
        ServerPlayer crawler = MockCrawlers.join(helper);
        Crawls.apocalypse(helper.getLevel().getServer());
        return crawler;
    }

    private static void requireAwake(GameTestHelper helper, ServerPlayer crawler) {
        BlockPos at = crawler.blockPosition();
        helper.assertTrue(Awake.at(helper, crawler.level(), at.offset(AROUND, 0, AROUND), at.offset(-AROUND, 0, -AROUND),
                at.offset(AROUND, 0, -AROUND), at.offset(-AROUND, 0, AROUND)), "the Floor does not tick yet");
    }

    private static Haunts haunts(ServerPlayer crawler) {
        return TemplateFloorAdapter.hauntsOn(crawler.level()).orElseThrow();
    }

    private static int release(ServerPlayer crawler, int number) {
        List<Event> answers = new ArrayList<>();
        VerminAdapter.release(crawler, new Pack(kind(1), number), haunts(crawler), answers::add);
        return ((Event.VerminReleased) answers.getFirst()).number();
    }

    private static boolean sees(ServerPlayer crawler, Entity entity) {
        return crawler.level().clip(new ClipContext(crawler.getEyePosition(), entity.getEyePosition(), ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, crawler)).getType() == HitResult.Type.MISS;
    }

    private static void assertWellPlaced(GameTestHelper helper, ServerPlayer crawler, CrawlCreature mob) {
        String where = mob.position() + " for a Crawler at " + crawler.position();
        helper.assertTrue(haunts(crawler).allow(mob.getBlockX(), mob.getBlockZ(), Set.of()), "Vermin where none belong: " + where);
        helper.assertTrue(mob.distanceTo(crawler) >= Haunts.CLOSEST - 1, "Vermin too close: " + where);
        helper.assertTrue(!sees(crawler, mob) || mob.distanceTo(crawler) >= Haunts.CLOSEST_BEHIND - 1
                && VerminAdapter.isBehind(crawler, mob.position()), "Vermin in plain view: " + where);
        helper.assertTrue(crawler.level().noCollision(mob), "Vermin inside a wall: " + where);
    }

    private static int releaseManyTimes(GameTestHelper helper, ServerPlayer crawler) {
        int found = 0;
        for (int i = 0; i < TRIES; i++) {
            found += release(crawler, 3);
            for (CrawlCreature mob : VerminAdapter.verminOn(crawler.level())) {
                assertWellPlaced(helper, crawler, mob);
                mob.discard();
            }
        }
        return found;
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminStartOutOfSightAndOnlyWhereTheyBelong(GameTestHelper helper) {
        ServerPlayer crawler = crawlerOnFloorOne(helper);
        DoorPos door = SafeRoomAdapter.plannedDoors().get(1).getFirst();
        helper.startSequence()
                .thenWaitUntil(() -> requireAwake(helper, crawler))
                .thenExecute(() -> {
                    helper.assertTrue(releaseManyTimes(helper, crawler) > TRIES, "hardly any place around the arrival");
                    crawler.teleportTo(door.frontX() + 0.5, door.y(), door.frontZ() + 0.5);
                    MockCrawlers.arrive(crawler);
                })
                .thenWaitUntil(() -> requireAwake(helper, crawler))
                .thenExecute(() -> releaseManyTimes(helper, crawler))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminFindTheCrawlerAndBite(GameTestHelper helper) {
        ServerPlayer crawler = crawlerOnFloorOne(helper);
        helper.startSequence()
                .thenWaitUntil(() -> requireAwake(helper, crawler))
                .thenExecute(() -> helper.assertTrue(release(crawler, 3) > 0, "nobody came"))
                .thenWaitUntil(() -> helper.assertTrue(crawler.getHealth() < crawler.getMaxHealth(), "nobody has bitten yet"))
                .thenExecute(() -> helper.assertTrue(crawler.getLastDamageSource() != null
                        && Allegiance.isVermin(crawler.getLastDamageSource().getEntity()), "somebody else did it"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminTakeTurnsBiting(GameTestHelper helper) {
        ServerPlayer crawler = crawlerOnFloorOne(helper);
        List<Integer> bites = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> requireAwake(helper, crawler))
                .thenExecute(() -> List.of(2, 3, 4).forEach(east -> vermin(crawler, east).setTarget(crawler)))
                .thenWaitUntil(() -> {
                    if (crawler.getHealth() < crawler.getMaxHealth()) {
                        crawler.setHealth(crawler.getMaxHealth());
                        bites.add(crawler.tickCount);
                    }
                    helper.assertTrue(bites.size() >= BITES_WATCHED, "only " + bites.size() + " bites");
                })
                .thenExecute(() -> helper.assertTrue(IntStream.range(1, bites.size())
                        .allMatch(i -> bites.get(i) - bites.get(i - 1) >= BETWEEN_BITES), "bites at " + bites))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminLeftBehindAreForgotten(GameTestHelper helper) {
        ServerPlayer crawler = crawlerOnFloorOne(helper);
        ServerLevel level = crawler.level();
        helper.startSequence()
                .thenWaitUntil(() -> requireAwake(helper, crawler))
                .thenExecute(() -> {
                    helper.assertTrue(release(crawler, 3) > 0, "nobody came");
                    crawler.teleportTo(crawler.getX() + FAR_AWAY, crawler.getY(), crawler.getZ());
                    MockCrawlers.arrive(crawler);
                })
                .thenWaitUntil(() -> helper.assertTrue(VerminAdapter.verminOn(level).isEmpty(), "Vermin still wait where nobody is"))
                .thenSucceed();
    }

    private static Mob target(GameTestHelper helper, VerminKind kind) {
        BlockPos at = helper.absolutePos(STAND);
        Mob mob = FactionMobs.spawnVermin(helper.getLevel(), kind, at.getX(), at.getY(), at.getZ()).orElseThrow();
        mob.setNoAi(true);
        return mob;
    }

    private static CharacterSheet sheet(ServerPlayer crawler) {
        return MockCrawlers.received(crawler, CharacterSheetPayload.class).getLast().sheet().orElseThrow();
    }

    private static ServerPlayer armedFor(GameTestHelper helper, FloorSpec spec) {
        ServerPlayer crawler = MockCrawlers.join(helper);
        SparringGear.arriving(spec).equip(helper, crawler);
        if (spec.floor() == 1) {
            crawler.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_SWORD));
        }
        return crawler;
    }

    private static void assertDiesQuickly(GameTestHelper helper, ServerPlayer crawler, VerminKind kind) {
        Mob mob = target(helper, kind);
        double hits = Math.ceil(mob.getMaxHealth() / Enchanted.damageOfHit(crawler, crawler.getMainHandItem(), mob));
        mob.discard();
        helper.assertTrue(hits <= MOST_HITS, kind.name() + " takes " + hits + " hits");
    }

    @CrawlGameTest(ownCrawl = true)
    static void verminDieInAFewHits(GameTestHelper helper) {
        Map<Integer, ServerPlayer> crawlers = new HashMap<>();
        FloorSpec.ALL.forEach(spec -> crawlers.put(spec.floor(), armedFor(helper, spec)));
        helper.startSequence()
                .thenIdle(UNTIL_THE_WEAPON_COUNTS)
                .thenExecute(() -> VerminKinds.shipped().all().forEach(kind -> assertDiesQuickly(helper, crawlers.get(kind.floor()), kind)))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true)
    static void killingVerminGivesALittleExperienceAndNothingElse(GameTestHelper helper) {
        ServerPlayer crawler = crawlerOnFloorOne(helper);
        int before = sheet(crawler).experience();
        Mob mob = target(helper, kind(1));
        mob.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(crawler), Float.MAX_VALUE);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(sheet(crawler).experience() - before, 7, "experience"))
                .thenExecute(() -> helper.assertValueEqual(sheet(crawler).level(), 1, "Level"))
                .thenSucceed();
    }

    private static boolean isFollowing(CrawlCreature mob) {
        return mob.goalSelector.getAvailableGoals().stream()
                .anyMatch(goal -> goal.isRunning() && goal.getGoal().getClass().getSimpleName().equals("ProwlGoal"));
    }

    private static void whileFollowed(GameTestHelper helper, Consumer<ServerPlayer> breaksOff) {
        ServerPlayer watcher = MockCrawlers.join(helper);
        ServerPlayer crawler = crawlerOnFloorOne(helper);
        watcher.setGameMode(GameType.CREATIVE);
        watcher.teleportTo(crawler.getX(), crawler.getY(), crawler.getZ());
        ServerLevel level = crawler.level();
        level.getChunkSource().move(watcher);
        helper.startSequence()
                .thenWaitUntil(() -> requireAwake(helper, crawler))
                .thenExecute(() -> helper.assertTrue(release(crawler, 3) > 0, "nobody came"))
                .thenWaitUntil(() -> helper.assertTrue(VerminAdapter.verminOn(level).stream().anyMatch(VerminGameTests::isFollowing),
                        "nobody follows"))
                .thenExecute(() -> breaksOff.accept(crawler))
                .thenIdle(2 * Encounters.LOOKS_EVERY_TICKS)
                .thenExecute(() -> {
                    helper.assertFalse(VerminAdapter.verminOn(level).isEmpty(), "the Vermin are gone");
                    helper.assertTrue(VerminAdapter.verminOn(level).stream().noneMatch(VerminGameTests::isFollowing), "still following");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminLetGoOfACrawlerWhoDies(GameTestHelper helper) {
        whileFollowed(helper, Crawls::die);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminLetGoOfACrawlerWhoGoesDown(GameTestHelper helper) {
        whileFollowed(helper, crawler -> Crawls.visitFloor(crawler, 2));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminLetGoOfACrawlerWhoLeaves(GameTestHelper helper) {
        whileFollowed(helper, crawler -> crawler.level().getServer().getPlayerList().remove(crawler));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminDoNotFollowWhoeverChoosesACalling(GameTestHelper helper) {
        ServerPlayer crawler = crawlerOnFloorOne(helper);
        Crawls.visitFloor(crawler, 3);
        for (CrawlCreature mob : List.of(vermin(crawler, 3), vermin(crawler, 5))) {
            mob.prowlTowards(crawler);
        }
        ServerLevel level = crawler.level();
        helper.startSequence()
                .thenWaitUntil(() -> requireAwake(helper, crawler))
                .thenExecuteFor(5 * Encounters.LOOKS_EVERY_TICKS, () -> helper.assertTrue(
                        VerminAdapter.verminOn(level).stream().noneMatch(VerminGameTests::isFollowing), "a choosing Crawler is followed"))
                .thenSucceed();
    }

    private static CrawlCreature vermin(ServerPlayer crawler, int east) {
        return (CrawlCreature) FactionMobs.spawnVermin(crawler.level(), kind(1), crawler.getBlockX() + east, crawler.getBlockY(), crawler.getBlockZ())
                .orElseThrow();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminTireOfWhoeverStandsStill(GameTestHelper helper) {
        ServerPlayer crawler = crawlerOnFloorOne(helper);
        crawler.setGameMode(GameType.CREATIVE);
        ServerLevel level = crawler.level();
        helper.startSequence()
                .thenWaitUntil(() -> requireAwake(helper, crawler))
                .thenExecute(() -> vermin(crawler, 3).prowlTowards(crawler))
                .thenIdle(Encounters.IDLE_AFTER_SECONDS * Encounters.LOOKS_EVERY_TICKS)
                .thenExecute(() -> VerminAdapter.verminOn(level).forEach(mob ->
                        mob.teleportTo(crawler.getX() + Haunts.CLOSEST, crawler.getY(), crawler.getZ())))
                .thenExecuteFor(2 * Encounters.LOOKS_EVERY_TICKS, () -> helper.assertTrue(
                        VerminAdapter.verminOn(level).stream().noneMatch(VerminGameTests::isFollowing), "an idle Crawler is followed"))
                .thenExecute(() -> helper.assertFalse(VerminAdapter.verminOn(level).isEmpty(), "the Vermin are gone"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminDoNotWaitOnAnEmptyFloor(GameTestHelper helper) {
        ServerPlayer crawler = crawlerOnFloorOne(helper);
        ServerLevel level = crawler.level();
        helper.startSequence()
                .thenWaitUntil(() -> requireAwake(helper, crawler))
                .thenExecute(() -> {
                    helper.assertTrue(release(crawler, 3) > 0, "nobody came");
                    Crawls.visitFloor(crawler, 2);
                })
                .thenIdle(2 * Encounters.LOOKS_EVERY_TICKS)
                .thenExecute(() -> helper.assertTrue(VerminAdapter.verminOn(level).isEmpty(), "Vermin wait for somebody to come back"))
                .thenSucceed();
    }

    @CrawlGameTest
    static void aFenceIsNoGround(GameTestHelper helper) {
        helper.setBlock(STAND, Blocks.OAK_FENCE);
        BlockPos fence = helper.absolutePos(STAND);
        helper.assertTrue(VerminAdapter.stepOnto(helper.getLevel(), fence.getX(), fence.getY(), fence.getZ()).isEmpty(), "Vermin climb fences");
        helper.setBlock(STAND, Blocks.STONE);
        helper.assertValueEqual(VerminAdapter.stepOnto(helper.getLevel(), fence.getX(), fence.getY(), fence.getZ()).orElseThrow(),
                fence.getY() + 1, "a step up");
        helper.succeed();
    }

    private static int near(ServerPlayer crawler) {
        return (int) VerminAdapter.verminOn(crawler.level()).stream().filter(mob -> mob.distanceTo(crawler) <= Encounters.NEAR).count();
    }

    private static void walk(ServerPlayer crawler) {
        Vec3 start = TemplateFloorAdapter.arrivalOn(crawler.level(), 0, 0);
        crawler.teleportTo(start.x + 5 * Math.sin(crawler.level().getServer().getTickCount() / 25.0), start.y, start.z);
    }

    private static void walkAbout(GameTestHelper helper, int number, int most) {
        MinecraftServer server = helper.getLevel().getServer();
        List<ServerPlayer> crawlers = new ArrayList<>();
        int[] seen = new int[1];
        restartWith(server, VerminAmount.NORMAL, () -> {
            crawlers.add(crawlerOnFloorOne(helper));
            Stream.generate(() -> MockCrawlers.join(helper)).limit(number - 1).forEach(crawlers::add);
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(crawlers.isEmpty(), "still restarting"))
                .thenWaitUntil(() -> requireAwake(helper, crawlers.getFirst()))
                .thenExecuteFor(WALK, () -> {
                    crawlers.forEach(crawler -> {
                        crawler.setHealth(crawler.getMaxHealth());
                        walk(crawler);
                    });
                    seen[0] = Math.max(seen[0], near(crawlers.getFirst()));
                    helper.assertTrue(near(crawlers.getFirst()) <= most, near(crawlers.getFirst()) + " Vermin around " + number + " Crawlers");
                })
                .thenExecute(() -> helper.assertTrue(seen[0] > 0, "nobody came"))
                .thenExecute(() -> restartWith(server, VerminAmount.NONE, crawlers::clear))
                .thenWaitUntil(() -> helper.assertTrue(crawlers.isEmpty(), "still restarting"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void atMostFourVerminComeToOneCrawler(GameTestHelper helper) {
        walkAbout(helper, 1, 4);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void atMostEightVerminComeToTenCrawlers(GameTestHelper helper) {
        walkAbout(helper, 10, 8);
    }

    private static void restartWith(MinecraftServer server, VerminAmount amount, Runnable done) {
        String before = System.getProperty(CrawlSettings.VERMIN_PROPERTY);
        Restart.cleanly(server, () -> {
            System.setProperty(CrawlSettings.VERMIN_PROPERTY, before);
            done.run();
        });
        System.setProperty(CrawlSettings.VERMIN_PROPERTY, amount.name());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void verminComeByThemselvesButNotRightAtTheStart(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        List<ServerPlayer> crawlers = new ArrayList<>();
        List<Integer> arrivedAt = new ArrayList<>();
        restartWith(server, VerminAmount.NORMAL, () -> {
            crawlers.add(crawlerOnFloorOne(helper));
            arrivedAt.add(server.getTickCount());
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(crawlers.isEmpty(), "still restarting"))
                .thenWaitUntil(() -> {
                    walk(crawlers.getFirst());
                    helper.assertFalse(VerminAdapter.verminOn(crawlers.getFirst().level()).isEmpty(), "nobody yet");
                })
                .thenExecute(() -> {
                    int ticks = server.getTickCount() - arrivedAt.getFirst();
                    helper.assertTrue(ticks >= 10 * Encounters.LOOKS_EVERY_TICKS, "Vermin after " + ticks + " ticks");
                    VerminAdapter.verminOn(crawlers.getFirst().level())
                            .forEach(mob -> helper.assertFalse(mob.shouldBeSaved(), "Vermin would be saved"));
                })
                .thenExecute(() -> restartWith(server, VerminAmount.NONE, crawlers::clear))
                .thenWaitUntil(() -> helper.assertTrue(crawlers.isEmpty(), "still restarting"))
                .thenSucceed();
    }
}
