package dev.crawlmode.gametest;

import static dev.crawlmode.gametest.CallingGameTests.assertHurt;
import static dev.crawlmode.gametest.CallingGameTests.awake;
import static dev.crawlmode.gametest.CallingGameTests.called;
import static dev.crawlmode.gametest.CallingGameTests.grown;
import static dev.crawlmode.gametest.CallingGameTests.lost;
import static dev.crawlmode.gametest.CallingGameTests.strike;
import static dev.crawlmode.gametest.CallingGameTests.sturdy;
import static dev.crawlmode.gametest.CallingGameTests.view;

import dev.crawlmode.arms.Arms;
import dev.crawlmode.calling.Donations;
import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.engine.calling.CallingOffer;
import dev.crawlmode.engine.calling.CallingView;
import dev.crawlmode.network.ChooseSpellPayload;
import dev.crawlmode.npc.CrawlPet;
import dev.crawlmode.npc.NpcTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.EventHooks;

final class WorldCallingGameTests {
    private static final float DEADLY = 1000;
    private static final int NO_NATURAL_HEALING = 10;
    private static final int NOT_TWO_AT_ONCE = 22;

    private WorldCallingGameTests() {}

    private static CrawlPet pet(FloorArena arena, double x, double z) {
        CrawlPet pet = arena.place(NpcTypes.PET.get().create(arena.level(), EntitySpawnReason.COMMAND), x, z);
        pet.setNoAi(true);
        pet.tame(arena.crawler());
        return pet;
    }

    private static Mob rooted(FloorArena arena, double x, double z) {
        Mob monster = sturdy(arena.monster(x, z));
        monster.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        return monster;
    }

    private static float hitBy(ServerPlayer crawler, Mob monster, float damage) {
        crawler.setHealth(crawler.getMaxHealth());
        ArmsBench.strikeBack(crawler, monster, damage);
        return crawler.getMaxHealth() - crawler.getHealth();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void theAudienceThrowsThingsAtWhoFightsItsDarling(GameTestHelper helper) {
        FloorArena arena = called(helper, "internet_darling");
        Mob fighter = sturdy(arena.dummy(6.5, 6.5));
        Mob bystander = sturdy(arena.dummy(6.5, 9.5));
        fighter.setTarget(arena.crawler());
        awake(helper, arena)
                .thenWaitUntil(() -> assertHurt(helper, fighter))
                .thenExecute(() -> {
                    helper.assertValueEqual(lost(bystander), 0.0, "harm to a monster that fights nobody");
                    ArmsBench.assertUnhurt(helper, arena.crawler());
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void rottenTomatoesSlowWhoTheyHit(GameTestHelper helper) {
        FloorArena arena = grown(helper, "internet_darling", "rotten_tomatoes");
        Mob fighter = sturdy(arena.dummy(6.5, 6.5));
        fighter.setTarget(arena.crawler());
        awake(helper, arena)
                .thenWaitUntil(() -> helper.assertTrue(fighter.hasEffect(MobEffects.SLOWNESS), "no tomato yet"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void thePianoHitsTheFriendsToo(GameTestHelper helper) {
        FloorArena arena = grown(helper, "internet_darling", "piano_fund");
        Mob fighter = sturdy(arena.dummy(6.5, 6.5));
        Mob friend = sturdy(arena.dummy(6.5, 8.5));
        fighter.setTarget(arena.crawler());
        awake(helper, arena)
                .thenWaitUntil(() -> assertHurt(helper, friend))
                .thenExecute(() -> helper.assertTrue(lost(fighter) > 5, "the piano did " + lost(fighter)))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aBlowMissesADancerNowAndThen(GameTestHelper helper) {
        FloorArena arena = called(helper, "underdressed_dancer");
        Mob monster = arena.dummy(4.5, 6.5);
        awake(helper, arena)
                .thenExecute(() -> {
                    helper.assertValueEqual(hitBy(arena.crawler(), monster, 5), 0F, "harm of the first blow");
                    helper.assertTrue(hitBy(arena.crawler(), monster, 5) > 0, "nothing ever hits a dancer");
                })
                .thenIdle(70)
                .thenExecute(() -> helper.assertTrue(hitBy(arena.crawler(), monster, 5) > 0, "a second sidestep too soon"))
                .thenIdle(20)
                .thenExecute(() -> helper.assertValueEqual(hitBy(arena.crawler(), monster, 5), 0F, "harm after four seconds"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aPirouetteEndsBehindTheMonster(GameTestHelper helper) {
        FloorArena arena = grown(helper, "underdressed_dancer", "pirouette");
        Mob monster = arena.dummy(4.5, 6.5);
        monster.setYRot(90);
        hitBy(arena.crawler(), monster, 5);
        helper.assertTrue(arena.where(arena.crawler()).x > 5, "the Crawler stands at " + arena.where(arena.crawler()));
        helper.assertTrue(monster.hasEffect(Arms.DAZZLED), "the monster turns around at once");
        helper.succeed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aDancePartnerTakesTheBlow(GameTestHelper helper) {
        FloorArena arena = grown(helper, "underdressed_dancer", "dance_partner");
        Mob monster = sturdy(arena.dummy(4.5, 6.5));
        Mob partner = sturdy(arena.dummy(2.5, 8.5));
        awake(helper, arena)
                .thenExecute(() -> hitBy(arena.crawler(), monster, 5))
                .thenWaitUntil(() -> assertHurt(helper, partner))
                .thenExecute(() -> helper.assertValueEqual(lost(monster), 0.0, "harm to the one who struck"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aPetTakesPartOfTheHarmAndMakesItsParentFurious(GameTestHelper helper) {
        FloorArena arena = called(helper, "helicopter_parent");
        ServerPlayer crawler = arena.crawler();
        Mob monster = sturdy(arena.dummy(4.5, 6.5));
        double calm = ArmsBench.blow(crawler, monster);
        double alone = hitBy(crawler, monster, 6);
        CrawlPet pet = pet(arena, 2.5, 9.5);
        double shared = hitBy(crawler, monster, 6);
        helper.assertTrue(shared < 0.75 * alone && shared > 0, alone + " alone, " + shared + " with the pet");
        assertHurt(helper, pet);
        double furious = ArmsBench.blow(crawler, monster);
        helper.assertTrue(furious > 1.25 * calm, calm + " calm, " + furious + " furious");
        helper.succeed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void anEmotionalSupportPetTakesMostAndNobodyGetsAngry(GameTestHelper helper) {
        FloorArena arena = grown(helper, "helicopter_parent", "emotional_support");
        ServerPlayer crawler = arena.crawler();
        Mob monster = sturdy(arena.dummy(4.5, 6.5));
        double alone = hitBy(crawler, monster, 6);
        double calm = ArmsBench.blow(crawler, monster);
        pet(arena, 2.5, 9.5);
        double shared = hitBy(crawler, monster, 6);
        helper.assertTrue(shared < 0.5 * alone, alone + " alone, " + shared + " with the pet");
        helper.assertTrue(ArmsBench.blow(crawler, monster) < 1.1 * calm, "still angry");
        helper.succeed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aStageMothersPetRepeatsTheBlow(GameTestHelper helper) {
        FloorArena arena = grown(helper, "helicopter_parent", "stage_mother");
        Mob monster = sturdy(arena.dummy(4.5, 6.5));
        CrawlPet pet = pet(arena, 2.5, 9.5);
        double[] once = new double[1];
        awake(helper, arena)
                .thenExecute(() -> once[0] = ArmsBench.blow(arena.crawler(), monster))
                .thenWaitUntil(() -> helper.assertTrue(lost(monster) > 1.3 * once[0], "the pet did not repeat it"))
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(lost(monster) < 1.8 * once[0], "the pet repeats itself");
                    hitBy(arena.crawler(), monster, 6);
                    helper.assertValueEqual(lost(pet), 0.0, "harm to the pet");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aLectureSendsMonstersAheadToSleepUntilTheyAreHit(GameTestHelper helper) {
        FloorArena arena = called(helper, "insurance_evangelist");
        ServerPlayer crawler = arena.crawler();
        Mob ahead = sturdy(arena.dummy(5.5, 6.5));
        Mob behind = sturdy(arena.dummy(0.5, 6.5));
        ServerPlayer friend = arena.companion(4.5, 6.5);
        crawler.setShiftKeyDown(true);
        awake(helper, arena)
                .thenWaitUntil(() -> helper.assertTrue(ahead.hasEffect(Arms.DAZZLED), "it still listens"))
                .thenExecute(() -> {
                    helper.assertFalse(behind.hasEffect(Arms.DAZZLED), "it sleeps behind the speaker");
                    helper.assertFalse(friend.hasEffect(Arms.DAZZLED), "a Crawler sleeps");
                    ArmsBench.blow(crawler, ahead);
                    helper.assertFalse(ahead.hasEffect(Arms.DAZZLED), "it sleeps through a blow");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aGroupSeminarReachesThoseBehindToo(GameTestHelper helper) {
        FloorArena arena = grown(helper, "insurance_evangelist", "group_seminar");
        Mob behind = arena.dummy(0.5, 6.5);
        arena.crawler().setShiftKeyDown(true);
        awake(helper, arena)
                .thenWaitUntil(() -> helper.assertTrue(behind.hasEffect(Arms.DAZZLED), "it still listens"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void theFinePrintMakesTheWakingBlowHurt(GameTestHelper helper) {
        FloorArena arena = grown(helper, "insurance_evangelist", "fine_print_on_page_nine");
        ServerPlayer crawler = arena.crawler();
        Mob sleeper = sturdy(arena.dummy(4.5, 6.5));
        crawler.setShiftKeyDown(true);
        awake(helper, arena)
                .thenWaitUntil(() -> helper.assertTrue(sleeper.hasEffect(Arms.DAZZLED), "it still listens"))
                .thenExecute(() -> {
                    double waking = ArmsBench.blow(crawler, sleeper);
                    double next = ArmsBench.blow(crawler, sleeper);
                    helper.assertTrue(waking > 2 * next, waking + ", then " + next);
                })
                .thenSucceed();
    }

    private static GameTestSequence bleeding(GameTestHelper helper, FloorArena arena, Mob target) {
        ServerPlayer crawler = arena.crawler();
        SpellGameTests.read(crawler, "spite_bolt");
        crawler.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new ChooseSpellPayload("spite_bolt")));
        crawler.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return awake(helper, arena)
                .thenWaitUntil(() -> {
                    crawler.getFoodData().setFoodLevel(NO_NATURAL_HEALING);
                    SpellGameTests.cast(crawler);
                    helper.assertTrue(lost(crawler) > 0, "no Spell was paid in blood yet");
                });
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aDonorPaysInBloodButNeverWithTheLastHearts(GameTestHelper helper) {
        FloorArena arena = called(helper, "reckless_blood_donor");
        ServerPlayer crawler = arena.crawler();
        Mob target = sturdy(arena.dummy(8.5, 6.5));
        bleeding(helper, arena, target)
                .thenExecuteFor(400, () -> {
                    SpellGameTests.cast(crawler);
                    helper.assertTrue(crawler.getHealth() >= 4, "only " + crawler.getHealth() + " health left");
                })
                .thenExecute(() -> {
                    helper.assertTrue(crawler.getHealth() < 8, "the Spells stopped at " + crawler.getHealth());
                    assertHurt(helper, target);
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void rareBloodCostsMoreAndBuysAStrongerSpell(GameTestHelper helper) {
        FloorArena arena = grown(helper, "reckless_blood_donor", "rare_blood_type");
        ServerPlayer crawler = arena.crawler();
        Mob target = sturdy(arena.dummy(8.5, 6.5));
        SpellGameTests.read(crawler, "spite_bolt");
        crawler.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new ChooseSpellPayload("spite_bolt")));
        crawler.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        List<Double> harm = new ArrayList<>();
        List<Double> price = new ArrayList<>();
        double[] before = {crawler.getHealth(), target.getHealth()};
        awake(helper, arena)
                .thenExecuteFor(400, () -> {
                    if (before[0] > crawler.getHealth()) {
                        price.add(before[0] - crawler.getHealth());
                    }
                    if (before[1] > target.getHealth()) {
                        harm.add(before[1] - target.getHealth());
                    }
                    crawler.getFoodData().setFoodLevel(NO_NATURAL_HEALING);
                    target.setHealth(target.getMaxHealth());
                    target.damageCooldownTime = 0;
                    before[0] = crawler.getHealth();
                    before[1] = target.getHealth();
                    SpellGameTests.cast(crawler);
                })
                .thenExecute(() -> {
                    double dearest = price.stream().mapToDouble(Double::doubleValue).max().orElse(0);
                    helper.assertTrue(dearest > 2.1, "the dearest Spell cost " + dearest);
                    double strongest = harm.stream().mapToDouble(Double::doubleValue).max().orElse(0);
                    helper.assertTrue(strongest > 1.45 * harm.getFirst(), "a Spell in blood did " + strongest + ", one in Mana " + harm.getFirst());
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aPaymentPlanIsForgivenByAKill(GameTestHelper helper) {
        FloorArena arena = grown(helper, "reckless_blood_donor", "payment_plan");
        ServerPlayer crawler = arena.crawler();
        Mob target = sturdy(arena.dummy(8.5, 6.5));
        double[] health = new double[1];
        bleeding(helper, arena, target)
                .thenExecute(() -> {
                    helper.assertTrue(lost(crawler) < 1, "paid all at once: " + lost(crawler));
                    health[0] = crawler.getHealth();
                })
                .thenWaitUntil(() -> helper.assertTrue(crawler.getHealth() < health[0], "no second part"))
                .thenExecute(() -> {
                    strike(crawler, arena.dummy(4.5, 6.5), DEADLY);
                    health[0] = crawler.getHealth();
                })
                .thenExecuteFor(60, () -> helper.assertTrue(crawler.getHealth() >= health[0], "the debt was not forgiven"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aKillForgivesOnlyPartOfABigPaymentPlan(GameTestHelper helper) {
        FloorArena arena = grown(helper, "reckless_blood_donor", "payment_plan");
        ServerPlayer crawler = arena.crawler();
        awake(helper, arena)
                .thenExecute(() -> {
                    Donations.pay(crawler, 8, 2);
                    strike(crawler, arena.dummy(4.5, 6.5), DEADLY);
                    double debt = crawler.getHealth() - Donations.spendable(crawler);
                    helper.assertTrue(Math.abs(debt - 4) < 0.01, "a kill left a debt of " + debt + " out of 8");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void theCeilingFallsWhereTheCulpritStood(GameTestHelper helper) {
        FloorArena arena = called(helper, "walking_safety_violation");
        ServerPlayer crawler = arena.crawler();
        Mob culprit = sturdy(arena.dummy(5.5, 6.5));
        Mob other = sturdy(arena.dummy(5.5, 10.5));
        ServerPlayer friend = arena.companion(5.5, 7.5);
        awake(helper, arena)
                .thenExecute(() -> hitBy(crawler, culprit, 2)).thenIdle(10)
                .thenExecute(() -> helper.assertValueEqual(lost(culprit), 0.0, "harm without a warning"))
                .thenWaitUntil(() -> helper.assertTrue(lost(culprit) > 5, "nothing fell"))
                .thenExecute(() -> {
                    helper.assertValueEqual(lost(other), 0.0, "harm far away");
                    ArmsBench.assertUnhurt(helper, friend);
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void structuralDamageFallsAroundTheCulpritToo(GameTestHelper helper) {
        FloorArena arena = grown(helper, "walking_safety_violation", "structural_damage");
        Mob culprit = sturdy(arena.dummy(6.5, 6.5));
        Mob beside = sturdy(arena.dummy(8.9, 6.5));
        awake(helper, arena)
                .thenExecute(() -> hitBy(arena.crawler(), culprit, 2))
                .thenWaitUntil(() -> assertHurt(helper, beside))
                .thenExecute(() -> assertHurt(helper, culprit))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aLoadBearingBeamPinsTheCulprit(GameTestHelper helper) {
        FloorArena arena = grown(helper, "walking_safety_violation", "load_bearing_beam");
        Mob culprit = sturdy(arena.dummy(5.5, 6.5));
        awake(helper, arena)
                .thenExecute(() -> hitBy(arena.crawler(), culprit, 2))
                .thenWaitUntil(() -> helper.assertTrue(culprit.hasEffect(Arms.DAZZLED), "it walks on"))
                .thenSucceed();
    }

    private static ItemEntity toss(ServerPlayer crawler) {
        crawler.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        crawler.drop(true);
        return crawler.level().getEntitiesOfClass(ItemEntity.class, crawler.getBoundingBox().inflate(3),
                item -> item.getItem().is(Items.IRON_SWORD)).getFirst();
    }

    private static int swords(ServerPlayer crawler) {
        return crawler.getInventory().countItem(Items.IRON_SWORD);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aThrownSwordHurtsOneMonsterAndComesBack(GameTestHelper helper) {
        FloorArena arena = called(helper, "serial_litterbug");
        ServerPlayer crawler = arena.crawler();
        Mob first = sturdy(arena.dummy(6.5, 6.5));
        Mob second = sturdy(arena.dummy(8.5, 6.5));
        awake(helper, arena)
                .thenExecute(() -> {
                    toss(crawler);
                    helper.assertValueEqual(swords(crawler), 0, "swords in the hand after a throw");
                })
                .thenWaitUntil(() -> helper.assertTrue(lost(first) > 6, "the sword did " + lost(first)))
                .thenWaitUntil(() -> helper.assertValueEqual(swords(crawler), 1, "swords back in the inventory"))
                .thenExecute(() -> helper.assertValueEqual(lost(second), 0.0, "harm behind the first monster"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aCrouchingLitterbugJustDropsThings(GameTestHelper helper) {
        FloorArena arena = called(helper, "serial_litterbug");
        arena.crawler().setShiftKeyDown(true);
        helper.assertFalse(toss(arena.crawler()).isNoGravity(), "it flies");
        helper.succeed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aSwordOutOfTheAirIsNotLostWhenItsThrowerDies(GameTestHelper helper) {
        FloorArena arena = called(helper, "serial_litterbug");
        ItemEntity[] sword = new ItemEntity[1];
        awake(helper, arena)
                .thenExecute(() -> sword[0] = toss(arena.crawler())).thenIdle(3)
                .thenExecute(() -> Crawls.die(arena.crawler()))
                .thenWaitUntil(() -> helper.assertTrue(sword[0].isAlive() && !sword[0].isNoGravity(), "it flies on for ever"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aFrisbeeFliesThroughSeveralMonsters(GameTestHelper helper) {
        FloorArena arena = grown(helper, "serial_litterbug", "frisbee_golf");
        List<Mob> row = List.of(sturdy(arena.dummy(5.5, 6.5)), sturdy(arena.dummy(7.5, 6.5)), sturdy(arena.dummy(9.5, 6.5)));
        awake(helper, arena)
                .thenExecute(() -> toss(arena.crawler()))
                .thenWaitUntil(() -> row.forEach(monster -> assertHurt(helper, monster)))
                .thenExecute(() -> helper.assertTrue(lost(row.getLast()) < lost(row.getFirst()), "the last gets as much as the first"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void whatIsTippedNailsTheMonsterAndStaysThere(GameTestHelper helper) {
        FloorArena arena = grown(helper, "serial_litterbug", "fly_tipping");
        Mob monster = sturdy(arena.dummy(7.5, 6.5));
        ItemEntity[] sword = new ItemEntity[1];
        awake(helper, arena)
                .thenExecute(() -> sword[0] = toss(arena.crawler()))
                .thenWaitUntil(() -> helper.assertTrue(monster.hasEffect(Arms.DAZZLED), "not nailed"))
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertTrue(sword[0].isAlive() && arena.where(sword[0]).x > 5, "it came back");
                    helper.assertFalse(sword[0].hasPickUpDelay(), "nobody can fetch it");
                })
                .thenSucceed();
    }

    private static GameTestSequence trail(GameTestHelper helper, FloorArena arena) {
        return awake(helper, arena).thenIdle(5)
                .thenExecuteFor(12, () -> {
                    arena.crawler().setOnGround(true);
                    arena.crawler().setSprinting(true);
                })
                .thenExecute(() -> arena.crawler().setSprinting(false));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void monstersSlipOnAWetFloor(GameTestHelper helper) {
        FloorArena arena = called(helper, "overworked_janitor");
        Mob walker = rooted(arena, 9.5, 6.5);
        ServerPlayer friend = arena.companion(2.5, 6.5);
        trail(helper, arena)
                .thenExecute(() -> helper.assertFalse(walker.hasEffect(Arms.DAZZLED), "it slips on a dry floor"))
                .thenExecute(() -> walker.setPos(arena.crawler().position()))
                .thenWaitUntil(() -> helper.assertTrue(walker.hasEffect(Arms.DAZZLED), "it does not slip"))
                .thenExecute(() -> helper.assertFalse(friend.hasEffect(Arms.DAZZLED), "a Crawler slips"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void bleachDissolvesInsteadAndTheFloorDries(GameTestHelper helper) {
        FloorArena arena = grown(helper, "overworked_janitor", "industrial_bleach");
        Mob walker = rooted(arena, 9.5, 6.5);
        double[] harm = new double[1];
        trail(helper, arena)
                .thenExecuteFor(150, () -> walker.setPos(arena.crawler().position()))
                .thenExecute(() -> {
                    harm[0] = lost(walker);
                    helper.assertTrue(harm[0] > 5, "the bleach did " + harm[0]);
                    helper.assertFalse(walker.hasEffect(Arms.DAZZLED), "it slips");
                })
                .thenExecuteFor(40, () -> walker.setPos(arena.crawler().position()))
                .thenExecute(() -> helper.assertValueEqual(lost(walker), harm[0], "harm on a dry floor"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void aPolishedFloorMakesItsJanitorFasterForAWhile(GameTestHelper helper) {
        FloorArena arena = grown(helper, "overworked_janitor", "floor_polish");
        ServerPlayer crawler = arena.crawler();
        double[] usual = new double[1];
        awake(helper, arena).thenIdle(5)
                .thenExecute(() -> usual[0] = crawler.getAttributeValue(Attributes.MOVEMENT_SPEED))
                .thenExecuteFor(12, () -> {
                    crawler.setOnGround(true);
                    crawler.setSprinting(true);
                })
                .thenExecute(() -> crawler.setSprinting(false))
                .thenWaitUntil(() -> helper.assertTrue(crawler.getAttributeValue(Attributes.MOVEMENT_SPEED) > 1.3 * usual[0],
                        "the polish does nothing"))
                .thenIdle(170)
                .thenExecute(() -> helper.assertValueEqual(crawler.getAttributeValue(Attributes.MOVEMENT_SPEED), usual[0], "speed on a dry floor"))
                .thenSucceed();
    }

    private static void thenOffered(GameTestHelper helper, GameTestSequence sequence, ServerPlayer crawler, Set<String> callings) {
        sequence.thenExecute(() -> Crawls.visitFloor(crawler, 3))
                .thenWaitUntil(() -> helper.assertTrue(view(crawler) instanceof CallingView.Choosing, "no Calling is on offer"))
                .thenExecute(() -> {
                    Set<String> offers = ((CallingView.Choosing) view(crawler)).offers().stream().map(CallingOffer::calling)
                            .collect(Collectors.toSet());
                    helper.assertTrue(offers.containsAll(callings), "only " + offers + " for this record");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void litterFallsAndBareSkinAreOnTheRecord(GameTestHelper helper) {
        FloorArena arena = FloorArena.enter(helper);
        ServerPlayer crawler = arena.crawler();
        Mob monster = arena.dummy(4.5, 6.5);
        for (int i = 0; i < 60; i++) {
            crawler.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE));
            crawler.drop(true);
            hitBy(crawler, monster, 1);
            crawler.setHealth(crawler.getMaxHealth());
            crawler.damageCooldownTime = 0;
            crawler.hurtServer(crawler.level(), crawler.damageSources().fall(), 1);
        }
        thenOffered(helper, helper.startSequence(), crawler, Set.of("serial_litterbug", "underdressed_dancer", "walking_safety_violation"));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void bitesOfVerminAreNotOnTheRecord(GameTestHelper helper) {
        FloorArena arena = FloorArena.enter(helper);
        ServerPlayer crawler = arena.crawler();
        Mob vermin = arena.dummy(4.5, 6.5);
        Allegiance.enlistVermin(vermin);
        for (int i = 0; i < 60; i++) {
            hitBy(crawler, vermin, 1);
            crawler.setHealth(crawler.getMaxHealth());
        }
        crawler.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        awake(helper, arena)
                .thenExecute(() -> ArmsBench.use(crawler)).thenIdle(12)
                .thenExecute(() -> {
                    helper.assertTrue(crawler.isBlocking(), "the shield is not up");
                    for (int i = 0; i < 100; i++) {
                        ArmsBench.strikeBack(crawler, vermin, 1);
                    }
                    Crawls.visitFloor(crawler, 3);
                })
                .thenWaitUntil(() -> helper.assertTrue(view(crawler) instanceof CallingView.Choosing, "no Calling is on offer"))
                .thenExecute(() -> ((CallingView.Choosing) view(crawler)).offers().forEach(offer ->
                        helper.assertFalse(offer.reason().startsWith("you took") || offer.reason().startsWith("you hid"), offer.toString())))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void burningKillsPetKillsAndPotionsAreOnTheRecord(GameTestHelper helper) {
        FloorArena arena = FloorArena.enter(helper);
        ServerPlayer crawler = arena.crawler();
        CrawlPet pet = pet(arena, 2.5, 9.5);
        GameTestSequence deeds = awake(helper, arena);
        for (int i = 0; i < 20; i++) {
            deeds.thenExecute(() -> {
                Mob burning = arena.dummy(4.5, 6.5);
                burning.igniteForSeconds(5);
                strike(crawler, burning, DEADLY);
                EventHooks.onItemUseFinish(crawler, ArmsBench.stack("wallflower"), 0, ItemStack.EMPTY);
            }).thenIdle(NOT_TWO_AT_ONCE).thenExecute(() ->
                    arena.dummy(4.5, 6.5).hurtServer(arena.level(), arena.level().damageSources().mobAttack(pet), DEADLY))
                    .thenIdle(NOT_TWO_AT_ONCE);
        }
        thenOffered(helper, deeds, crawler, Set.of("retired_fire_inspector", "helicopter_parent", "unlicensed_mixologist"));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = 6000)
    static void blocksAreOnTheRecord(GameTestHelper helper) {
        FloorArena arena = FloorArena.enter(helper);
        ServerPlayer crawler = arena.crawler();
        Mob monster = arena.dummy(4.5, 6.5);
        crawler.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        GameTestSequence blocking = awake(helper, arena)
                .thenExecute(() -> ArmsBench.use(crawler)).thenIdle(12)
                .thenExecute(() -> {
                    for (int i = 0; i < 100; i++) {
                        ArmsBench.strikeBack(crawler, monster, 1);
                    }
                });
        thenOffered(helper, blocking, crawler, Set.of("professional_doormat"));
    }
}
