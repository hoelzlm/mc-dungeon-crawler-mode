package dev.crawlmode.gametest;

import dev.crawlmode.engine.floorgen.CellPos;
import dev.crawlmode.engine.floorgen.Side;
import dev.crawlmode.engine.train.TrainLine;
import dev.crawlmode.engine.train.TrainRun;
import dev.crawlmode.train.NightTrain;
import dev.crawlmode.train.Trains;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

final class NightTrainGameTests {
    private static final int LONG_ENOUGH = 1500;
    private static final int NOTICE = 95;

    private NightTrainGameTests() {}

    private static TrainRun depart(FloorArena arena, boolean forwards) {
        TrainLine line = new TrainLine(Side.EAST, arena.origin().getX(), arena.origin().getZ() + 8, 15, 2, List.of(new CellPos(0, 0)));
        TrainRun run = new TrainRun(line, forwards);
        NightTrain.depart(arena.level(), run, arena.origin().getY() + 1);
        return run;
    }

    private static double lost(LivingEntity victim) {
        return 1 - victim.getHealth() / victim.getMaxHealth();
    }

    private static boolean isGone(FloorArena arena) {
        return arena.all(Trains.NIGHT_TRAIN.get()).isEmpty();
    }

    @CrawlGameTest(maxTicks = LONG_ENOUGH, ownCrawl = true)
    static void aTrainHitsWhoeverStandsOnTheTrackOnceAndNobodyBesideIt(GameTestHelper helper) {
        FloorArena arena = FloorArena.enter(helper);
        ServerPlayer onTrack = arena.companion(7.5, 8);
        ServerPlayer beside = arena.companion(7.5, 11);
        Mob monster = arena.dummy(10.5, 8);
        Mob boss = arena.boss(4.5, 8);
        LivingEntity pet = arena.pet(12.5, 8);
        helper.startSequence().thenWaitUntil(arena::requireAwake).thenExecute(() -> depart(arena, true)).thenIdle(NOTICE).thenExecute(() -> {
            helper.assertValueEqual(lost(onTrack), 0.0, "lost before the train was due");
            helper.assertValueEqual(lost(monster), 0.0, "lost by the monster before the train was due");
        }).thenWaitUntil(() -> helper.assertTrue(isGone(arena), "the train is still passing")).thenExecute(() -> {
            helper.assertTrue(Math.abs(lost(onTrack) - TrainRun.CRAWLER_SHARE) < 0.1, "the Crawler on the track lost " + lost(onTrack));
            helper.assertTrue(Math.abs(lost(monster) - TrainRun.MONSTER_SHARE) < 0.01, "the monster lost " + lost(monster));
            helper.assertValueEqual(lost(beside), 0.0, "lost beside the track");
            helper.assertValueEqual(lost(boss), 0.0, "lost by the Boss");
            helper.assertValueEqual(lost(pet), 0.0, "lost by the pet");
        }).thenSucceed();
    }

    @CrawlGameTest(maxTicks = LONG_ENOUGH, ownCrawl = true)
    static void whoIsHitIsThrownOffTheTrack(GameTestHelper helper) {
        FloorArena arena = FloorArena.enter(helper);
        ServerPlayer onTrack = arena.companion(7.5, 8.6);
        helper.startSequence().thenWaitUntil(arena::requireAwake).thenExecute(() -> depart(arena, false))
                .thenWaitUntil(() -> helper.assertTrue(lost(onTrack) > 0, "not hit")).thenExecute(() ->
                        helper.assertTrue(onTrack.getDeltaMovement().z > 0.4, "thrown by " + onTrack.getDeltaMovement())).thenSucceed();
    }

    @CrawlGameTest(maxTicks = LONG_ENOUGH, ownCrawl = true)
    static void aTrainNobodyWouldSeeStaysAway(GameTestHelper helper) {
        FloorArena arena = FloorArena.enter(helper);
        TrainLine far = new TrainLine(Side.EAST, arena.origin().getX() + 4000, arena.origin().getZ(), 64, 2, List.of(new CellPos(0, 0)));
        NightTrain.depart(arena.level(), new TrainRun(far, true), arena.origin().getY() + 1);
        helper.assertTrue(isGone(arena), "a train ran for nobody");
        helper.succeed();
    }
}
