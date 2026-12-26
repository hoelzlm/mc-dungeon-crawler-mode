package dev.crawlmode.gametest;

import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.engine.boss.Bosses;
import dev.crawlmode.engine.faction.Rank;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;

final class LastingWeaponGameTests {
    private static final float DOWN_AT_A_MONSTER = 15;
    private static final int LOAN_TICKS = 120;

    private LastingWeaponGameTests() {}

    private static ServerPlayer crawler(GameTestHelper helper, String weapon) {
        ArmsBench.wall(helper);
        ServerPlayer crawler = ArmsBench.crawlerHolding(helper, weapon);
        ArmsBench.turn(crawler, crawler.getYRot(), DOWN_AT_A_MONSTER);
        return crawler;
    }

    private static Mob toughMonster(GameTestHelper helper, int x, int z) {
        return ArmsBench.tough(ArmsBench.monster(helper, x, z));
    }

    @CrawlGameTest
    static void effectBurstsEveryMarkOfCauseFromTheOtherHand(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper, "cause");
        crawler.setItemInHand(InteractionHand.OFF_HAND, ArmsBench.stack("effect"));
        List<Mob> ahead = List.of(toughMonster(helper, 5, 4), toughMonster(helper, 7, 5));
        Mob behind = toughMonster(helper, 1, 6);
        ArmsBench.use(crawler);
        ArmsBench.assertHurt(helper, ahead);
        ahead.forEach(monster -> helper.assertTrue(monster.hasEffect(MobEffects.GLOWING), "no mark to be seen"));
        List<Float> before = ahead.stream().map(ArmsBench::lost).toList();
        helper.assertValueEqual(ArmsBench.use(crawler), InteractionResult.PASS, "Cause while it cools down");
        ArmsBench.useOffHand(crawler);
        for (int i = 0; i < ahead.size(); i++) {
            helper.assertTrue(ArmsBench.lost(ahead.get(i)) > before.get(i) + 9, "the mark did not burst");
            helper.assertFalse(ahead.get(i).hasEffect(MobEffects.GLOWING), "the mark is still there");
        }
        helper.assertValueEqual(ArmsBench.lost(behind), 0.0F, "harm to an unmarked monster");
        helper.succeed();
    }

    @CrawlGameTest
    static void aHitWithCauseMarksAndEffectAloneOnlyStings(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper, "cause");
        Mob monster = toughMonster(helper, 4, 4);
        crawler.attack(monster);
        helper.assertTrue(monster.hasEffect(MobEffects.GLOWING), "the hit left no mark");
        monster.removeAllEffects();
        monster.setHealth(monster.getMaxHealth());
        crawler.setItemInHand(InteractionHand.MAIN_HAND, ArmsBench.stack("effect"));
        ArmsBench.use(crawler);
        helper.assertTrue(ArmsBench.lost(monster) > 0 && ArmsBench.lost(monster) < 5, "lost " + ArmsBench.lost(monster));
        helper.succeed();
    }

    private static ServerPlayer understudyAfterKilling(GameTestHelper helper, String tag) {
        ServerPlayer crawler = crawler(helper, "understudy");
        Mob idol = ArmsBench.monster(helper, 4, 4);
        idol.addTag(tag);
        idol.hurtServer(crawler.level(), crawler.damageSources().playerAttack(crawler), 500);
        helper.assertTrue(idol.isDeadOrDying(), "the monster lives");
        idol.discard();
        return crawler;
    }

    @CrawlGameTest
    static void theUnderstudyStrikesLikeTheEliteItKilled(GameTestHelper helper) {
        ServerPlayer extra = crawler(helper, "understudy");
        Mob first = toughMonster(helper, 4, 4);
        ArmsBench.use(extra);
        float asAnExtra = ArmsBench.lost(first);
        helper.assertTrue(asAnExtra > 0, "an extra does nothing");
        first.discard();
        extra.discard();
        ServerPlayer crawler = understudyAfterKilling(helper, Rank.ELITE.tag());
        Mob second = toughMonster(helper, 4, 4);
        ArmsBench.use(crawler);
        helper.assertTrue(ArmsBench.lost(second) > 2 * asAnExtra, "extra " + asAnExtra + ", heavy " + ArmsBench.lost(second));
        helper.succeed();
    }

    @CrawlGameTest
    static void theUnderstudyKeepsItsRoleWhenItKillsVermin(GameTestHelper helper) {
        ServerPlayer crawler = understudyAfterKilling(helper, Rank.SHAMAN.tag());
        Mob vermin = ArmsBench.monster(helper, 4, 4);
        Allegiance.enlistVermin(vermin);
        vermin.hurtServer(crawler.level(), crawler.damageSources().playerAttack(crawler), 500);
        crawler.setHealth(10);
        ArmsBench.use(crawler);
        helper.assertValueEqual(crawler.getHealth(), 16.0F, "own health");
        helper.succeed();
    }

    @CrawlGameTest
    static void theUnderstudyHealsLikeTheShamanItKilled(GameTestHelper helper) {
        ServerPlayer crawler = understudyAfterKilling(helper, Rank.SHAMAN.tag());
        ServerPlayer companion = ArmsBench.companion(helper, 3.5, 5.5);
        crawler.setHealth(10);
        companion.setHealth(10);
        ArmsBench.use(crawler);
        helper.assertValueEqual(crawler.getHealth(), 16.0F, "own health");
        helper.assertValueEqual(companion.getHealth(), 16.0F, "health of the companion");
        helper.succeed();
    }

    @CrawlGameTest
    static void theUnderstudyLeadsAfterItKilledABoss(GameTestHelper helper) {
        ServerPlayer crawler = understudyAfterKilling(helper, Rank.MOB_TAG + Bosses.RANK_KEY);
        List<Mob> around = List.of(toughMonster(helper, 4, 4), toughMonster(helper, 1, 7));
        ArmsBench.use(crawler);
        ArmsBench.assertHurt(helper, around);
        helper.succeed();
    }

    @CrawlGameTest
    static void stageLeftMakesMonstersLoseTheCrawlerUntilItStrikes(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper, "stage_left");
        Mob monster = toughMonster(helper, 4, 4);
        monster.setTarget(crawler);
        helper.assertTrue(monster.getTarget() == crawler, "no hunt to begin with");
        ArmsBench.use(crawler);
        helper.assertTrue(monster.getTarget() == null, "still hunting");
        monster.setTarget(crawler);
        helper.assertTrue(monster.getTarget() == null, "found the Crawler again");
        crawler.attack(monster);
        helper.assertTrue(ArmsBench.lost(monster) > 15, "the ambush did " + ArmsBench.lost(monster));
        monster.setTarget(crawler);
        helper.assertTrue(monster.getTarget() == crawler, "still vanished after the strike");
        helper.succeed();
    }

    @CrawlGameTest
    static void redTapePassesHarmOnToEverybodyTiedUp(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper, "red_tape");
        ServerPlayer companion = ArmsBench.companion(helper, 5.5, 4.5);
        Mob near = toughMonster(helper, 4, 4);
        Mob far = toughMonster(helper, 7, 5);
        ArmsBench.use(crawler);
        helper.assertValueEqual(ArmsBench.lost(far), 0.0F, "harm by the tape alone");
        crawler.attack(near);
        helper.assertTrue(ArmsBench.lost(near) > 0, "the hit did nothing");
        helper.assertTrue(ArmsBench.lost(far) > 0 && ArmsBench.lost(far) < ArmsBench.lost(near),
                ArmsBench.lost(near) + " passed on as " + ArmsBench.lost(far));
        ArmsBench.assertUnhurt(helper, companion);
        helper.succeed();
    }

    @CrawlGameTest
    static void redTapeNeedsTwoMonsters(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper, "red_tape");
        toughMonster(helper, 4, 4);
        ArmsBench.use(crawler);
        helper.assertFalse(ArmsBench.coolsDown(crawler), "cools down without effect");
        helper.succeed();
    }

    @CrawlGameTest(maxTicks = 400)
    static void borrowedTimeSendsTheBillLaterEvenAfterARejoin(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper, "borrowed_time");
        Mob monster = toughMonster(helper, 4, 4);
        ServerPlayer[] back = new ServerPlayer[1];
        ArmsBench.use(crawler);
        ArmsBench.strikeBack(crawler, monster, 10);
        ArmsBench.strikeBack(crawler, monster, 10);
        ArmsBench.assertUnhurt(helper, crawler);
        helper.startSequence().thenIdle(20).thenExecute(() -> {
            back[0] = MockCrawlers.rejoin(helper, crawler);
            ArmsBench.assertUnhurt(helper, back[0]);
            helper.assertTrue(back[0].getCooldowns().isOnCooldown(ArmsBench.stack("borrowed_time")), "the cooldown is gone");
        }).thenIdle(LOAN_TICKS).thenExecute(() -> {
            float paid = back[0].getMaxHealth() - back[0].getHealth();
            helper.assertTrue(paid > 7 && paid <= 10, "paid " + paid);
        }).thenSucceed();
    }

    @CrawlGameTest(maxTicks = 400)
    static void borrowedTimeNeverTakesTheLastHeart(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper, "borrowed_time");
        Mob monster = toughMonster(helper, 4, 4);
        ArmsBench.use(crawler);
        ArmsBench.strikeBack(crawler, monster, 500);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(crawler.getHealth() < crawler.getMaxHealth(), "no bill yet"))
                .thenExecute(() -> helper.assertTrue(crawler.isAlive() && crawler.getHealth() == 1, "health " + crawler.getHealth()))
                .thenSucceed();
    }
}
