package dev.crawlmode.gametest;

import dev.crawlmode.arms.Arms;
import dev.crawlmode.engine.calling.CallingOffer;
import dev.crawlmode.engine.calling.CallingView;
import dev.crawlmode.engine.magic.KnownSpell;
import dev.crawlmode.magic.Magic;
import dev.crawlmode.network.CallingPayload;
import dev.crawlmode.network.CastSpellPayload;
import dev.crawlmode.network.ChooseCallingPayload;
import dev.crawlmode.network.SpellbookPayload;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

final class CallingGameTests {
    private static final int BLOWS_NO_CALLING_DODGES = 3;
    private static final float DEADLY = 1000;
    private static final int PUNCH_RECOVERY = 12;

    private CallingGameTests() {}

    static FloorArena called(GameTestHelper helper, String calling) {
        FloorArena arena = FloorArena.enter(helper);
        Crawls.call(arena.crawler(), calling);
        helper.assertValueEqual(view(arena.crawler()), new CallingView.Called(calling), "Calling");
        arena.crawler().setHealth(arena.crawler().getMaxHealth());
        return arena;
    }

    static FloorArena grown(GameTestHelper helper, String calling, String improvement) {
        FloorArena arena = called(helper, calling);
        MinecraftServer server = helper.getLevel().getServer();
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withEntity(arena.crawler()), "crawl calling " + improvement);
        helper.assertValueEqual(view(arena.crawler()), new CallingView.Grown(calling, improvement), "improved Calling");
        return arena;
    }

    static GameTestSequence awake(GameTestHelper helper, FloorArena arena) {
        return helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(arena.isAwake(), "the Floor does not tick yet"));
    }

    static CallingView view(ServerPlayer crawler) {
        List<CallingPayload> shown = MockCrawlers.received(crawler, CallingPayload.class);
        return shown.isEmpty() ? new CallingView.None() : shown.getLast().view();
    }

    private static List<CallingOffer> offers(GameTestHelper helper, ServerPlayer crawler) {
        helper.assertTrue(view(crawler) instanceof CallingView.Choosing, "no Calling is on offer");
        return ((CallingView.Choosing) view(crawler)).offers();
    }

    static boolean strike(ServerPlayer crawler, LivingEntity monster, float damage) {
        return monster.hurtServer(crawler.level(), crawler.damageSources().playerAttack(crawler), damage);
    }

    static Mob sturdy(Mob monster) {
        monster.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
        monster.setHealth(400);
        return monster;
    }

    static double lost(LivingEntity hurt) {
        return hurt.getMaxHealth() - hurt.getHealth();
    }

    static void assertHurt(GameTestHelper helper, LivingEntity monster) {
        helper.assertTrue(lost(monster) > 0, "the monster is unhurt");
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aCannonballRidesTheBlastAndLandsHard(GameTestHelper helper) {
        FloorArena arena = called(helper, "human_cannonball");
        ServerPlayer crawler = arena.crawler();
        Mob monster = arena.dummy(4.5, 6.5);
        crawler.setItemInHand(InteractionHand.MAIN_HAND, ArmsBench.stack("short_fuse"));
        crawler.setXRot(80);
        awake(helper, arena)
                .thenExecute(() -> ArmsBench.use(crawler))
                .thenWaitUntil(() -> helper.assertTrue(crawler.getDeltaMovement().y > 0.5 && crawler.getDeltaMovement().x > 0.5,
                        "the Crawler was not thrown ahead"))
                .thenExecute(() -> {
                    ArmsBench.assertUnhurt(helper, crawler);
                    monster.setHealth(monster.getMaxHealth());
                    crawler.causeFallDamage(6, 1, crawler.damageSources().fall());
                    ArmsBench.assertUnhurt(helper, crawler);
                    assertHurt(helper, monster);
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aPoppedMonsterPopsTheNextOne(GameTestHelper helper) {
        FloorArena arena = called(helper, "party_popper");
        ServerPlayer crawler = arena.crawler();
        Mob first = arena.dummy(5.5, 6.5);
        Mob second = arena.dummy(8.5, 6.5);
        Mob outOfReachOfTheFirst = arena.dummy(11.5, 6.5);
        second.setHealth(1);
        awake(helper, arena)
                .thenExecute(() -> first.hurtServer(arena.level(),
                        arena.level().damageSources().source(Arms.BLAST_DAMAGE, crawler), DEADLY))
                .thenWaitUntil(() -> assertHurt(helper, outOfReachOfTheFirst))
                .thenExecute(() -> {
                    helper.assertTrue(second.isDeadOrDying(), "the second monster lives");
                    ArmsBench.assertUnhurt(helper, crawler);
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aSpellKillMakesTheStartingSpellReadyAgain(GameTestHelper helper) {
        FloorArena arena = called(helper, "encore_addict");
        ServerPlayer crawler = arena.crawler();
        Mob monster = arena.dummy(6.5, 6.5);
        monster.setHealth(1);
        awake(helper, arena)
                .thenExecute(() -> crawler.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new CastSpellPayload())))
                .thenWaitUntil(() -> helper.assertTrue(monster.isDeadOrDying(), "the Spell did not kill"))
                .thenWaitUntil(() -> {
                    KnownSpell spell = MockCrawlers.received(crawler, SpellbookPayload.class).getLast().book().orElseThrow()
                            .selected().orElseThrow();
                    helper.assertValueEqual(spell.id(), "chain_gossip", "starting Spell");
                    helper.assertTrue(spell.experience() > 0, "the cast is not resolved");
                    helper.assertValueEqual(spell.cooldownLeft(), 0, "cooldown");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void theFourthPunchIsAKnockout(GameTestHelper helper) {
        FloorArena arena = called(helper, "unlicensed_boxer");
        ServerPlayer crawler = arena.crawler();
        Mob monster = sturdy(arena.dummy(4.5, 6.5));
        double[] afterThree = new double[1];
        double[] afterOne = new double[1];
        crawler.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        awake(helper, arena)
                .thenIdle(PUNCH_RECOVERY)
                .thenExecute(() -> crawler.attack(monster))
                .thenExecute(() -> afterOne[0] = lost(monster)).thenIdle(PUNCH_RECOVERY)
                .thenExecute(() -> crawler.attack(monster)).thenIdle(PUNCH_RECOVERY)
                .thenExecute(() -> crawler.attack(monster))
                .thenExecute(() -> afterThree[0] = lost(monster)).thenIdle(PUNCH_RECOVERY)
                .thenExecute(() -> {
                    helper.assertTrue(afterOne[0] > 5, "a bare punch only did " + afterOne[0]);
                    crawler.attack(monster);
                    double fourth = lost(monster) - afterThree[0];
                    helper.assertTrue(fourth > 2 * afterOne[0], "the fourth punch did " + fourth + ", the first " + afterOne[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(monster.getDeltaMovement().horizontalDistance() > 1, "it was not sent flying"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void monstersOverlookAStrangerUntilTheStrangerIsClose(GameTestHelper helper) {
        FloorArena arena = called(helper, "professional_stranger");
        Mob monster = arena.monster(11.5, 6.5);
        monster.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        awake(helper, arena)
                .thenExecuteFor(100, () -> helper.assertTrue(monster.getTarget() == null, "noticed from far away"))
                .thenExecute(() -> monster.setPos(arena.crawler().position().add(3, 0, 0)))
                .thenWaitUntil(() -> helper.assertTrue(monster.getTarget() == arena.crawler(), "not noticed up close"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aStrangersFirstStrikeHurtsThreeTimesAsMuch(GameTestHelper helper) {
        FloorArena arena = called(helper, "professional_stranger");
        Mob unaware = sturdy(arena.dummy(4.5, 6.5));
        Mob aware = sturdy(arena.dummy(4.5, 8.5));
        aware.setTarget(arena.crawler());
        strike(arena.crawler(), unaware, 10);
        strike(arena.crawler(), aware, 10);
        helper.assertTrue(lost(unaware) > 2.5 * lost(aware), lost(unaware) + " unaware, " + lost(aware) + " aware");
        helper.succeed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void killsCallAPackOfThreeAtMost(GameTestHelper helper) {
        FloorArena arena = called(helper, "overbooked_dog_sitter");
        awake(helper, arena)
                .thenExecute(() -> strike(arena.crawler(), arena.dummy(5.5, 6.5), DEADLY))
                .thenWaitUntil(() -> helper.assertValueEqual(arena.all(Magic.HOUND.get()).size(), 1, "hounds after one kill"))
                .thenExecute(() -> {
                    for (int i = 0; i < 4; i++) {
                        strike(arena.crawler(), arena.dummy(5.5, 2.5 + 2 * i), DEADLY);
                    }
                })
                .thenWaitUntil(() -> helper.assertValueEqual(arena.all(Magic.HOUND.get()).size(), 3, "hounds after five kills"))
                .thenExecuteFor(20, () -> helper.assertValueEqual(arena.all(Magic.HOUND.get()).size(), 3, "hounds"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aBadlyHurtPatientHealsByHitting(GameTestHelper helper) {
        FloorArena arena = called(helper, "difficult_patient");
        ServerPlayer crawler = arena.crawler();
        crawler.setHealth(15);
        strike(crawler, sturdy(arena.dummy(4.5, 6.5)), 10);
        helper.assertValueEqual(crawler.getHealth(), 15F, "health of a patient in good shape");
        crawler.setHealth(4);
        strike(crawler, sturdy(arena.dummy(4.5, 8.5)), 10);
        helper.assertTrue(crawler.getHealth() > 7 && crawler.getHealth() <= 9, "health after a hit is " + crawler.getHealth());
        helper.succeed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void anArrowBouncesToTwoMoreMonsters(GameTestHelper helper) {
        FloorArena arena = called(helper, "trick_shot_uncle");
        ServerPlayer crawler = arena.crawler();
        List<Mob> monsters = List.of(sturdy(arena.dummy(6.5, 6.5)), sturdy(arena.dummy(8.5, 10.5)), sturdy(arena.dummy(8.5, 2.5)),
                sturdy(arena.dummy(12.5, 2.5)));
        awake(helper, arena)
                .thenExecute(() -> {
                    Arrow arrow = new Arrow(arena.level(), crawler, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
                    arrow.shootFromRotation(crawler, 0, crawler.getYRot(), 0, 3, 0);
                    arena.level().addFreshEntity(arrow);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(monsters.stream().filter(monster -> lost(monster) > 0).count(), 3L,
                        "monsters hit by one arrow"))
                .thenExecuteFor(40, () -> helper.assertValueEqual(monsters.stream().filter(monster -> lost(monster) > 0).count(), 3L,
                        "monsters hit by one arrow"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void threeQuickKillsFrightenTheRest(GameTestHelper helper) {
        FloorArena arena = called(helper, "scene_stealer");
        Mob witness = arena.monster(9.5, 6.5);
        awake(helper, arena)
                .thenExecute(() -> {
                    strike(arena.crawler(), arena.dummy(5.5, 4.5), DEADLY);
                    strike(arena.crawler(), arena.dummy(5.5, 6.5), DEADLY);
                })
                .thenExecuteFor(10, () -> helper.assertFalse(witness.hasEffect(Magic.STAGE_FRIGHT), "frightened by two kills"))
                .thenExecute(() -> strike(arena.crawler(), arena.dummy(5.5, 8.5), DEADLY))
                .thenWaitUntil(() -> helper.assertTrue(witness.hasEffect(Magic.STAGE_FRIGHT), "the witness is calm"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void anEaterIsNeverFullAndBurpsMonstersAway(GameTestHelper helper) {
        FloorArena arena = called(helper, "competitive_eater");
        ServerPlayer crawler = arena.crawler();
        ServerPlayer companion = arena.companion(2.5, 8.5);
        Mob monster = arena.dummy(5.5, 6.5);
        crawler.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PUMPKIN_PIE));
        awake(helper, arena)
                .thenWaitUntil(() -> helper.assertTrue(crawler.canEat(false), "the eater is full"))
                .thenExecute(() -> ArmsBench.use(crawler))
                .thenWaitUntil(() -> assertHurt(helper, monster))
                .thenExecute(() -> ArmsBench.assertUnhurt(helper, companion))
                .thenSucceed();
    }

    private static GameTestSequence downTo(GameTestHelper helper, GameTestSequence sequence, ServerPlayer walker, ServerPlayer staysBehind) {
        MinecraftServer server = helper.getLevel().getServer();
        return sequence
                .thenExecute(() -> Crawls.skipTimer(server, 10)).thenIdle(2)
                .thenExecute(() -> {
                    Crawls.useStairwell(walker);
                    Crawls.skipTimer(server, 0);
                })
                .thenWaitUntil(() -> helper.assertTrue(staysBehind.isSpectator(), "the Floor did not collapse"));
    }

    private static GameTestSequence onFloorThree(GameTestHelper helper, ServerPlayer walker) {
        ServerPlayer staysOnFloorOne = MockCrawlers.join(helper);
        ServerPlayer staysOnFloorTwo = MockCrawlers.join(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Crawls.apocalypse(server);
        GameTestSequence start = helper.startSequence()
                .thenExecute(() -> Crawls.skipTimer(server, 10)).thenIdle(2)
                .thenExecute(() -> Crawls.useStairwell(staysOnFloorTwo));
        return downTo(helper, downTo(helper, start, walker, staysOnFloorOne), walker, staysOnFloorTwo);
    }

    static void choose(ServerPlayer crawler, String calling) {
        crawler.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new ChooseCallingPayload(calling)));
    }

    private static boolean hurtByOneOf(int blows, ServerPlayer crawler) {
        return IntStream.range(0, blows).anyMatch(blow -> hurtByMonster(crawler));
    }

    private static boolean hurtByMonster(ServerPlayer crawler) {
        Mob monster = EntityTypes.HUSK.create(crawler.level(),
                EntitySpawnReason.COMMAND);
        return crawler.hurtServer(crawler.level(), crawler.damageSources().mobAttack(monster), 1);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aCrawlerIsLeftAloneUntilTheChoiceIsMade(GameTestHelper helper) {
        ServerPlayer crawler = MockCrawlers.join(helper);
        Mob[] monster = new Mob[1];
        onFloorThree(helper, crawler)
                .thenExecute(() -> {
                    monster[0] = EntityTypes.HUSK.create(crawler.level(),
                            EntitySpawnReason.COMMAND);
                    monster[0].setPos(crawler.position().add(1, 0, 0));
                    monster[0].setTarget(crawler);
                    helper.assertTrue(monster[0].getTarget() == null, "a choosing Crawler became a target");
                    helper.assertFalse(hurtByMonster(crawler), "a choosing Crawler was hurt");
                    helper.assertFalse(strike(crawler, monster[0], 1), "a choosing Crawler hurt a monster");
                    choose(crawler, offers(helper, crawler).get(1).calling());
                })
                .thenWaitUntil(() -> helper.assertTrue(view(crawler) instanceof CallingView.Called, "no Calling yet"))
                .thenExecute(() -> {
                    monster[0].setTarget(crawler);
                    helper.assertTrue(monster[0].getTarget() == crawler, "the truce goes on");
                    helper.assertTrue(hurtByOneOf(BLOWS_NO_CALLING_DODGES, crawler), "the truce goes on");
                    helper.assertTrue(strike(crawler, monster[0], 1), "the truce goes on");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aLateCrawlerChoosesTooAndMayRejoinMeanwhile(GameTestHelper helper) {
        ServerPlayer walker = MockCrawlers.join(helper);
        ServerPlayer[] late = new ServerPlayer[1];
        onFloorThree(helper, walker)
                .thenExecute(() -> {
                    late[0] = MockCrawlers.join(helper);
                    helper.assertTrue(late[0].level() == walker.level(), "the late Crawler is not on Floor 3");
                    List<CallingOffer> before = offers(helper, late[0]);
                    helper.assertValueEqual(before.stream().map(CallingOffer::calling).distinct().count(), 3L, "different offers");
                    late[0] = MockCrawlers.rejoin(helper, late[0]);
                    helper.assertValueEqual(offers(helper, late[0]), before, "offers after rejoining");
                    helper.assertFalse(hurtByMonster(late[0]), "a choosing Crawler was hurt after rejoining");
                    choose(late[0], before.getLast().calling());
                })
                .thenWaitUntil(() -> helper.assertTrue(view(late[0]) instanceof CallingView.Called, "no Calling yet"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void theHostPicksAfterAMinute(GameTestHelper helper) {
        ServerPlayer crawler = MockCrawlers.join(helper);
        onFloorThree(helper, crawler)
                .thenIdle(1150)
                .thenExecute(() -> helper.assertTrue(view(crawler) instanceof CallingView.Choosing, "the Host was hasty"))
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(view(crawler) instanceof CallingView.Called, "the Host did not pick");
                    helper.assertTrue(hurtByOneOf(BLOWS_NO_CALLING_DODGES, crawler), "the truce goes on");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aBounceIsWeakerThanTheShotOfAnEnchantedBow(GameTestHelper helper) {
        FloorArena arena = called(helper, "trick_shot_uncle");
        ServerPlayer crawler = arena.crawler();
        Mob first = sturdy(arena.dummy(6.5, 6.5));
        List<Mob> others = List.of(sturdy(arena.dummy(8.5, 10.5)), sturdy(arena.dummy(8.5, 2.5)));
        ItemStack bow = new ItemStack(Items.BOW);
        bow.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.POWER), 5);
        awake(helper, arena)
                .thenExecute(() -> {
                    Arrow arrow = new Arrow(arena.level(), crawler, new ItemStack(Items.ARROW), bow);
                    arrow.shootFromRotation(crawler, 0, crawler.getYRot(), 0, 3, 0);
                    arena.level().addFreshEntity(arrow);
                })
                .thenWaitUntil(() -> others.forEach(monster -> assertHurt(helper, monster)))
                .thenExecute(() -> others.forEach(monster ->
                        helper.assertTrue(lost(monster) < lost(first), lost(first) + " by the shot, " + lost(monster) + " by a bounce")))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aStrangerSurprisesAMonsterOnlyOnce(GameTestHelper helper) {
        FloorArena arena = called(helper, "professional_stranger");
        ServerPlayer friend = arena.companion(2.5, 8.5);
        Mob monster = sturdy(arena.dummy(4.5, 6.5));
        monster.setTarget(friend);
        double first = strikeBeside(friend, arena.crawler(), monster);
        double second = strikeBeside(friend, arena.crawler(), monster);
        helper.assertTrue(first > 2.5 * second, first + " at first, then " + second);
        helper.succeed();
    }

    private static double strikeBeside(ServerPlayer friend, ServerPlayer stranger, Mob monster) {
        monster.damageCooldownTime = 0;
        strike(friend, monster, 1);
        monster.damageCooldownTime = 0;
        double before = lost(monster);
        strike(stranger, monster, 10);
        return lost(monster) - before;
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aPetKeepsTheTruceOfItsOwner(GameTestHelper helper) {
        ServerPlayer crawler = MockCrawlers.join(helper);
        onFloorThree(helper, crawler).thenExecute(() -> {
            helper.assertTrue(view(crawler) instanceof CallingView.Choosing, "no Calling is on offer");
            Mob monster = EntityTypes.HUSK.create(crawler.level(), EntitySpawnReason.COMMAND);
            monster.setPos(crawler.position().add(1, 0, 0));
            Wolf dog = EntityTypes.WOLF.create(crawler.level(), EntitySpawnReason.COMMAND);
            dog.tame(crawler);
            helper.assertFalse(monster.hurtServer(crawler.level(), crawler.damageSources().mobAttack(dog), 5), "the pet bit");
        }).thenSucceed();
    }
}
