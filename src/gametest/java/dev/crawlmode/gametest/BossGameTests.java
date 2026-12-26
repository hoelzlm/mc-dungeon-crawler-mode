package dev.crawlmode.gametest;

import dev.crawlmode.arms.Arms;
import dev.crawlmode.creature.BlindCreature;
import dev.crawlmode.creature.BossLook;
import dev.crawlmode.creature.CrawlCreature;
import dev.crawlmode.creature.CreatureTypes;
import dev.crawlmode.creature.FinaleProp;
import dev.crawlmode.creature.GroundMark;
import dev.crawlmode.creature.Territory;
import dev.crawlmode.engine.boss.Lair;
import dev.crawlmode.engine.faction.AbilityKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class BossGameTests {
    private static final int LONG = 6000;
    private static final int TOUGH = 100;
    private static final int WARLORD_HEALTH = 700;

    private BossGameTests() {}

    private static final class Fight {
        private final GameTestHelper helper;
        private final FloorArena arena;
        private final ServerPlayer crawler;
        private final Vec3 origin;
        private CrawlCreature boss;
        private boolean immortal = true;

        private Fight(GameTestHelper helper, String faction) {
            this.helper = helper;
            arena = FloorArena.enter(helper);
            crawler = arena.crawler();
            origin = Vec3.atLowerCornerOf(arena.origin());
            crawler.getAttribute(Attributes.MAX_HEALTH).setBaseValue(TOUGH);
            helper.onEachTick(() -> {
                if (immortal) {
                    crawler.setHealth(crawler.getMaxHealth());
                }
            });
            spawn(faction);
        }

        private void spawn(String faction) {
            CommandSourceStack source = arena.level().getServer().createCommandSourceStack().withLevel(arena.level())
                    .withPosition(origin.add(8.5, 1, 7.5));
            source.getServer().getCommands().performPrefixedCommand(source, "crawl spawn " + faction + " boss");
            List<CrawlCreature> found = arena.level().getEntitiesOfClass(CrawlCreature.class, crawler.getBoundingBox().inflate(14),
                    CrawlCreature::isBoss);
            helper.assertValueEqual(found.size(), 1, faction + " Bosses");
            boss = found.getFirst();
            int x = arena.origin().getX();
            int z = arena.origin().getZ();
            Territory.bindTo(boss, new Lair(x - 1, z - 1, x + 16, z + 16));
        }

        private GameTestSequence begin() {
            return helper.startSequence()
                    .thenWaitUntil(() -> helper.assertTrue(arena.isAwake(), "the Floor does not tick yet"));
        }

        private GameTestSequence fighting() {
            return begin().thenWaitUntil(() -> helper.assertTrue(is(BossLook.Mood.FIGHTING), "still " + boss.bossLook()));
        }

        private boolean is(BossLook.Mood mood) {
            return boss.bossLook().mood() == mood;
        }

        private boolean winds(AbilityKind kind) {
            return boss.isWindingUp() && boss.act().filter(kind::equals).isPresent();
        }

        private void hit(Entity victim, float damage) {
            victim.hurtServer(arena.level(), arena.level().damageSources().playerAttack(crawler), damage);
            if (victim instanceof CrawlCreature creature) {
                creature.damageCooldownTime = 0;
            }
        }

        private void stand(Vec3 at) {
            crawler.teleportTo(at.x, origin.y + 1, at.z);
        }

        private void leap() {
            crawler.teleportTo(crawler.getX(), origin.y + 2, crawler.getZ());
            crawler.setDeltaMovement(Vec3.ZERO);
            crawler.setOnGround(false);
        }

        private void standNearBoss(double away) {
            Vec3 centre = origin.add(7.5, 1, 7.5);
            Vec3 way = centre.subtract(boss.position()).multiply(1, 0, 1);
            stand(boss.position().add((way.length() < 0.5 ? new Vec3(1, 0, 0) : way.normalize()).scale(away)));
        }

        private List<CrawlCreature> others() {
            return arena.level().getEntitiesOfClass(CrawlCreature.class, boss.getBoundingBox().inflate(20),
                    other -> other != boss && other.isAlive());
        }

        private List<? extends GroundMark> marks(GroundMark.Form form) {
            return arena.level().getEntities(CreatureTypes.GROUND_MARK.get(), mark -> mark.form() == form);
        }

        private GameTestSequence until(GameTestSequence sequence, String missing, BooleanSupplier reached) {
            return sequence.thenWaitUntil(() -> helper.assertTrue(reached.getAsBoolean(), missing));
        }

        private void signature(AbilityKind kind, Consumer<GameTestSequence> rest) {
            rest.accept(until(fighting(), kind + " never comes", () -> winds(kind)));
        }

        private boolean hurtByBoss() {
            return crawler.getLastDamageSource() != null && crawler.getLastDamageSource().getEntity() == boss;
        }
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBossTakesNoHarmBeforeItsEntranceIsOver(GameTestHelper helper) {
        Fight fight = new Fight(helper, "marble_goblins");
        fight.until(fight.begin(), "no entrance", () -> fight.is(BossLook.Mood.ENTERING))
                .thenExecute(() -> {
                    fight.hit(fight.boss, 50);
                    helper.assertValueEqual(fight.boss.getHealth(), (float) WARLORD_HEALTH, "health during the entrance");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void oneBlowNeverSkipsAPhaseAndTheNewPhaseBringsHelpers(GameTestHelper helper) {
        Fight fight = new Fight(helper, "marble_goblins");
        GameTestSequence change = fight.fighting()
                .thenExecute(() -> {
                    fight.hit(fight.boss, 500);
                    helper.assertTrue(fight.boss.getHealth() > WARLORD_HEALTH * 0.5F, "one blow skipped a phase");
                });
        fight.until(change, "no phase change", () -> fight.is(BossLook.Mood.CHANGING))
                .thenExecute(() -> helper.assertValueEqual(fight.others().size(), 2, "helpers"))
                .thenExecute(() -> helper.assertValueEqual(fight.boss.bossLook().phase(), 1, "phase"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBossLeftAloneHealsAndSendsItsHelpersAway(GameTestHelper helper) {
        Fight fight = new Fight(helper, "marble_goblins");
        GameTestSequence alone = fight.until(fight.fighting().thenExecute(() -> fight.hit(fight.boss, 500)),
                "no helpers", () -> !fight.others().isEmpty())
                .thenExecute(() -> fight.stand(fight.origin.add(40, 0, 40)));
        fight.until(alone, "the Boss does not calm down", () -> fight.is(BossLook.Mood.CALM))
                .thenExecute(() -> {
                    helper.assertValueEqual(fight.boss.getHealth(), fight.boss.getMaxHealth(), "health");
                    helper.assertValueEqual(fight.boss.bossLook().phase(), 0, "phase");
                    helper.assertTrue(fight.others().isEmpty(), "helpers stayed");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBossDiesOverSecondsAndTakesItsHelpersWithIt(GameTestHelper helper) {
        Fight fight = new Fight(helper, "marble_goblins");
        fight.until(fight.fighting().thenExecute(() -> fight.hit(fight.boss, 500)), "no helpers", () -> !fight.others().isEmpty())
                .thenExecute(() -> fight.boss.kill(fight.arena.level()))
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertFalse(fight.boss.isRemoved(), "the Boss is gone at once");
                    helper.assertTrue(fight.others().isEmpty(), "helpers outlive the Boss");
                })
                .thenWaitUntil(() -> helper.assertTrue(fight.boss.isRemoved(), "the Boss never goes"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBossNeverLeavesItsLairAndCannotBeShotFromOutside(GameTestHelper helper) {
        Fight fight = new Fight(helper, "sour_llamas");
        int x = fight.arena.origin().getX();
        int z = fight.arena.origin().getZ();
        Lair small = new Lair(x + 4, z + 1, x + 15, z + 15);
        fight.fighting().thenExecute(() -> {
            fight.stand(fight.origin.add(9.5, 1, 7.5));
            Territory.bindTo(fight.boss, small);
        }).thenIdle(20).thenExecute(() -> fight.stand(fight.origin.add(1.5, 1, 7.5))).thenExecuteFor(60, () ->
                helper.assertTrue(small.holds(fight.boss.getX(), fight.boss.getZ(), fight.boss.getBbWidth() / 2),
                        "the Boss stands at " + fight.arena.where(fight.boss)))
                .thenExecute(() -> {
                    float before = fight.boss.getHealth();
                    fight.hit(fight.boss, 20);
                    helper.assertValueEqual(fight.boss.getHealth(), before, "health after a shot from outside");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theColumnCrushesWhoeverStaysInItsLane(GameTestHelper helper) {
        Fight fight = new Fight(helper, "marble_goblins");
        fight.signature(AbilityKind.TOPPLE, wound -> fight.until(wound.thenExecute(() ->
                helper.assertValueEqual(fight.marks(GroundMark.Form.LANE).size(), 1, "lanes")),
                "the column missed", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void noHouseFrontRisesOnASideWhereTheSetHidesIt(GameTestHelper helper) {
        Fight fight = new Fight(helper, "backlot_stunts");
        for (int x = 0; x <= 14; x++) {
            for (int up = 1; up <= 7; up++) {
                fight.arena.set(x, up, 2, Blocks.STONE_BRICKS);
            }
        }
        AtomicBoolean seeking = new AtomicBoolean(true);
        helper.onEachTick(() -> {
            if (seeking.get()) {
                fight.stand(fight.origin.add(7, 1, 4.5));
            }
        });
        fight.signature(AbilityKind.BACKLOT_FACADE, wound -> wound.thenExecute(() -> {
            seeking.set(false);
            List<? extends GroundMark> fronts = fight.marks(GroundMark.Form.FACADE);
            helper.assertValueEqual(fronts.size(), 1, "fronts");
            helper.assertTrue(fronts.getFirst().getZ() - fight.origin.z > 2, "the front rises behind the set");
        }).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBossThatLeapsOntoAPropDoesNotStayUpThere(GameTestHelper helper) {
        landsOnAProp(helper, 4);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBossWhoseLastStepOffAPropIsAShortOneDoesNotStayUpThere(GameTestHelper helper) {
        landsOnAProp(helper, 4.1);
    }

    private static void landsOnAProp(GameTestHelper helper, double prey) {
        Fight fight = new Fight(helper, "backlot_props");
        AtomicBoolean seeking = new AtomicBoolean(true);
        helper.onEachTick(() -> {
            if (seeking.get() && !fight.winds(AbilityKind.LEAP)) {
                fight.standNearBoss(6);
            }
        });
        fight.until(fight.until(fight.fighting(), "it never leaps", () -> fight.winds(AbilityKind.LEAP)).thenExecute(() -> {
            seeking.set(false);
            fight.boss.teleportTo(fight.origin.x + 9, fight.origin.y + 1, fight.origin.z + 7.5);
            fight.stand(fight.origin.add(prey, 1, 7.5));
            fight.arena.set(4, 1, 7, Blocks.STONE);
            fight.arena.set(4, 2, 7, Blocks.STONE);
        }), "it never lands on the prop", () -> fight.boss.onGround() && fight.boss.getY() > fight.origin.y + 2.5)
                .thenWaitUntil(() -> helper.assertTrue(fight.boss.isWindingUp(), "it never attacks again"))
                .thenExecute(() -> helper.assertTrue(fight.boss.getY() < fight.origin.y + 1.5,
                        "it winds up " + fight.boss.act().orElseThrow() + " " + (fight.boss.getY() - fight.origin.y - 1) + " above the floor"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void enoughBlowsBreakTheOverload(GameTestHelper helper) {
        Fight fight = new Fight(helper, "brass_constructs");
        fight.signature(AbilityKind.OVERLOAD, wound -> fight.until(wound.thenIdle(5).thenExecute(() -> {
            fight.hit(fight.boss, 16);
            fight.hit(fight.boss, 16);
        }), "the Overload went on", () -> fight.is(BossLook.Mood.STAGGERED)).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theOverloadSparesWhoeverHidesBehindAPillar(GameTestHelper helper) {
        Fight fight = new Fight(helper, "brass_constructs");
        fight.signature(AbilityKind.OVERLOAD, wound -> wound.thenExecute(() -> {
            fight.immortal = false;
            for (int y = 1; y < 7; y++) {
                for (int z = 0; z < 15; z++) {
                    fight.arena.set(2, y, z, Blocks.STONE);
                }
            }
            fight.stand(fight.origin.add(0.5, 1, 7.5));
            fight.crawler.setHealth(fight.crawler.getMaxHealth());
        }).thenIdle(100).thenExecute(() ->
                helper.assertValueEqual(fight.crawler.getHealth(), fight.crawler.getMaxHealth(), "health behind the pillar")).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theRampageEndsDazedAtTheWallWhenEverybodyDodged(GameTestHelper helper) {
        Fight fight = new Fight(helper, "sour_llamas");
        fight.signature(AbilityKind.RAMPAGE, wound -> fight.until(wound.thenIdle(5).thenExecute(() -> fight.stand(dodge(fight))),
                "the Overlord is not dazed", () -> fight.is(BossLook.Mood.STAGGERED)).thenSucceed());
    }

    private static Vec3 dodge(Fight fight) {
        Vec3 way = fight.boss.getLookAngle();
        Vec3 aside = new Vec3(-way.z, 0, way.x).normalize().scale(4);
        Vec3 one = fight.boss.position().add(aside);
        Vec3 inside = one.subtract(fight.origin);
        return inside.x > 0.5 && inside.x < 14 && inside.z > 0.5 && inside.z < 14 ? one : fight.boss.position().subtract(aside);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void broodEggsHatchUnlessTheyAreBroken(GameTestHelper helper) {
        Fight fight = new Fight(helper, "mash_grubs");
        fight.signature(AbilityKind.CLUTCH, wound -> {
            GameTestSequence laid = fight.until(wound, "no eggs", () -> !eggs(fight).isEmpty())
                    .thenExecute(() -> fight.hit(eggs(fight).getFirst(), 20));
            fight.until(laid, "no Broodling", () -> fight.others().stream()
                    .anyMatch(other -> other.getType() == CreatureTypes.all().get("vatborn").get())).thenSucceed();
        });
    }

    private static List<CrawlCreature> eggs(Fight fight) {
        return fight.others().stream().filter(other -> other.getType() == CreatureTypes.all().get("brood_egg").get()).toList();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theDingoKingIsGuardedWhileHisPackLives(GameTestHelper helper) {
        Fight fight = new Fight(helper, "dune_dingoes");
        fight.signature(AbilityKind.HOWL, wound -> {
            GameTestSequence guarded = fight.until(wound, "no guard", () -> fight.boss.bossLook().guarded()).thenExecute(() -> {
                float before = fight.boss.getHealth();
                fight.hit(fight.boss, 20);
                helper.assertTrue(before - fight.boss.getHealth() < 6, "the pack did not guard its king");
                fight.others().forEach(dingo -> fight.hit(dingo, 100));
            });
            fight.until(guarded, "still guarded", () -> !fight.boss.bossLook().guarded()).thenExecute(() -> {
                float before = fight.boss.getHealth();
                fight.hit(fight.boss, 20);
                helper.assertTrue(before - fight.boss.getHealth() > 15, "the king is guarded without a pack");
            }).thenSucceed();
        });
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aDodgedHiveQueenSticksInTheFloor(GameTestHelper helper) {
        Fight fight = new Fight(helper, "rust_wasps");
        fight.signature(AbilityKind.IMPALE, wound -> fight.until(wound.thenIdle(38).thenExecute(() -> fight.stand(farCorner(fight))),
                "the Queen is not stuck", () -> fight.is(BossLook.Mood.STAGGERED))
                .thenIdle(10)
                .thenExecute(() -> helper.assertTrue(fight.arena.where(fight.boss).y < 1.6, "she hangs at " + fight.arena.where(fight.boss)))
                .thenSucceed());
    }

    private static Vec3 farCorner(Fight fight) {
        Vec3 at = fight.arena.where(fight.crawler);
        return fight.origin.add(at.x < 7.5 ? 13.5 : 1.5, 1, at.z < 7.5 ? 13.5 : 1.5);
    }

    private static List<CrawlCreature> decoys(Fight fight) {
        return fight.others().stream().filter(other -> other.bossLook().decoy()).toList();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void hittingTheRealKingEndsTheShellGame(GameTestHelper helper) {
        Fight fight = new Fight(helper, "ghost_bandits");
        fight.signature(AbilityKind.DECOYS, wound -> fight.until(fight.until(wound, "no decoys", () -> decoys(fight).size() >= 2)
                .thenExecute(() -> fight.hit(fight.boss, 5)), "the King is not dazed",
                () -> fight.is(BossLook.Mood.STAGGERED) && decoys(fight).isEmpty()).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aStruckDecoyBurstsAndThrowsItsKnife(GameTestHelper helper) {
        Fight fight = new Fight(helper, "ghost_bandits");
        fight.signature(AbilityKind.DECOYS, wound -> fight.until(fight.until(wound, "no decoys", () -> decoys(fight).size() >= 2)
                .thenExecute(() -> fight.hit(decoys(fight).getFirst(), 5)), "no knife",
                () -> !fight.arena.all(CreatureTypes.MISSILE.get()).isEmpty()).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void rocksFallOnTheirCirclesOnly(GameTestHelper helper) {
        Fight fight = new Fight(helper, "wild_beasts");
        fight.signature(AbilityKind.ROCKFALL, wound -> fight.until(wound.thenExecute(() ->
                helper.assertTrue(fight.marks(GroundMark.Form.CIRCLE).size() >= 3, "too few circles")),
                "no rock hit", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theLastLightSparesOnlyWhoeverStandsInALamp(GameTestHelper helper) {
        Fight fight = new Fight(helper, "ash_cult");
        ServerPlayer other = fight.arena.companion(1.5, 1.5);
        other.getAttribute(Attributes.MAX_HEALTH).setBaseValue(TOUGH);
        fight.signature(AbilityKind.LAST_LIGHT, wound -> wound.thenExecute(() -> {
            fight.immortal = false;
            fight.crawler.setHealth(fight.crawler.getMaxHealth());
        }).thenExecuteFor(80, () -> {
            fight.stand(fight.marks(GroundMark.Form.REFUGE).getFirst().position());
            other.setHealth(other.getMaxHealth());
            Vec3 dark = darkSpot(fight);
            other.teleportTo(dark.x, dark.y, dark.z);
        }).thenIdle(20).thenExecute(() -> {
            helper.assertValueEqual(fight.crawler.getHealth(), fight.crawler.getMaxHealth(), "health in the lamp");
            helper.assertTrue(other.getHealth() < other.getMaxHealth(), "the dark did no harm");
        }).thenSucceed());
    }

    private static boolean covers(GroundMark lane, Vec3 at, double margin) {
        Vec3 way = Vec3.directionFromRotation(0, lane.turn());
        Vec3 to = at.subtract(lane.position());
        double along = to.x * way.x + to.z * way.z;
        return along > -margin && along < lane.length() + margin && Math.abs(to.x * way.z - to.z * way.x) < lane.halfWidth() + margin;
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void anExpressHitsWhoeverStaysOnItsTrack(GameTestHelper helper) {
        Fight fight = new Fight(helper, "night_shift");
        fight.signature(AbilityKind.RAIL_EXPRESS, wound -> fight.until(wound.thenExecute(() -> {
            GroundMark lane = fight.marks(GroundMark.Form.LANE).getFirst();
            Vec3 way = Vec3.directionFromRotation(0, lane.turn());
            fight.stand(lane.position().add(way.scale(lane.length() / 2)));
        }), "the express missed", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoReadsTheTracksIsMissedAndTheStationmasterIsDazed(GameTestHelper helper) {
        Fight fight = new Fight(helper, "night_shift");
        helper.onEachTick(() -> {
            List<? extends GroundMark> lanes = fight.marks(GroundMark.Form.LANE);
            if (fight.boss.act().filter(AbilityKind.RAIL_EXPRESS::equals).isPresent() && !lanes.isEmpty()
                    && lanes.stream().anyMatch(lane -> covers(lane, fight.crawler.position(), 0.4))) {
                IntStream.range(0, 14 * 14).mapToObj(i -> fight.origin.add(i % 14 + 0.9, 1, i / 14 + 0.9))
                        .filter(spot -> lanes.stream().noneMatch(lane -> covers(lane, spot, 0.4)))
                        .min(Comparator.comparingDouble(spot -> spot.distanceTo(fight.crawler.position())))
                        .ifPresent(fight::stand);
            }
        });
        fight.signature(AbilityKind.RAIL_EXPRESS, wound -> fight.until(wound, "the Stationmaster is not dazed",
                () -> fight.is(BossLook.Mood.STAGGERED)).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void grandmotherComesUpUnderTheLastNoise(GameTestHelper helper) {
        Fight fight = new Fight(helper, "night_burrowers");
        fight.signature(AbilityKind.RAIL_BREACH, wound -> fight.until(fight.until(wound, "she does not dive",
                () -> ((BlindCreature) fight.boss).isUnderground()).thenExecute(() -> {
                    float before = fight.boss.getHealth();
                    fight.hit(fight.boss, 20);
                    helper.assertValueEqual(fight.boss.getHealth(), before, "health under the ground");
                    fight.stand(fight.marks(GroundMark.Form.CIRCLE).getFirst().position());
                }), "she missed", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoLeavesEveryCircleDazesGrandmother(GameTestHelper helper) {
        Fight fight = new Fight(helper, "night_burrowers");
        helper.onEachTick(() -> {
            if (fight.boss.act().filter(AbilityKind.RAIL_BREACH::equals).isPresent()) {
                fight.marks(GroundMark.Form.CIRCLE).stream().filter(circle -> circle.distanceTo(fight.crawler) < 5).findFirst()
                        .ifPresent(circle -> fight.stand(farCorner(fight)));
            }
        });
        fight.signature(AbilityKind.RAIL_BREACH, wound -> fight.until(wound, "she is not dazed",
                () -> fight.is(BossLook.Mood.STAGGERED)).thenExecute(() ->
                        helper.assertTrue(fight.arena.level().noCollision(fight.boss), "she is stuck")).thenSucceed());
    }

    private static void standFiveAway(Fight fight, double above) {
        Vec3 inwards = fight.origin.add(7.5, 1, 7.5).subtract(fight.boss.position()).horizontal();
        Vec3 at = fight.boss.position().add((inwards.length() < 0.5 ? new Vec3(1, 0, 0) : inwards.normalize()).scale(5));
        fight.crawler.teleportTo(at.x, fight.origin.y + 1 + above, at.z);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theTurntableSweepsWhoeverStandsInItsWay(GameTestHelper helper) {
        Fight fight = new Fight(helper, "night_couplers");
        fight.signature(AbilityKind.RAIL_TURNTABLE, wound -> fight.until(wound, "both arms missed", () -> {
            standFiveAway(fight, 0);
            return fight.hurtByBoss();
        }).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theTurntablePassesUnderWhoeverIsInTheAir(GameTestHelper helper) {
        Fight fight = new Fight(helper, "night_couplers");
        fight.signature(AbilityKind.RAIL_TURNTABLE, wound -> wound.thenExecute(() -> {
            fight.immortal = false;
            fight.crawler.setHealth(fight.crawler.getMaxHealth());
        }).thenExecuteFor(150, () -> {
            standFiveAway(fight, 0.9);
            helper.assertValueEqual(fight.crawler.getHealth(), fight.crawler.getMaxHealth(), "health above the arms");
        }).thenSucceed());
    }

    private static void dodgesEveryLane(GameTestHelper helper, Fight fight, AbilityKind kind) {
        helper.onEachTick(() -> {
            List<? extends GroundMark> lanes = fight.marks(GroundMark.Form.LANE);
            if (fight.boss.act().filter(kind::equals).isPresent() && lanes.stream().anyMatch(lane -> covers(lane, fight.crawler.position(), 0.4))) {
                IntStream.range(0, 27 * 27).mapToObj(i -> fight.origin.add(i % 27 / 2.0 + 0.9, 1, i / 27 / 2.0 + 0.9))
                        .filter(spot -> lanes.stream().noneMatch(lane -> covers(lane, spot, 0.4)))
                        .min(Comparator.comparingDouble(spot -> spot.distanceTo(fight.crawler.position())))
                        .ifPresent(fight::stand);
            }
        });
    }

    private static void standsInTheLane(Fight fight) {
        GroundMark lane = fight.marks(GroundMark.Form.LANE).getFirst();
        fight.stand(lane.position().add(Vec3.directionFromRotation(0, lane.turn()).scale(lane.length() / 2)));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theChopperHitsWhoeverStaysOnAMarkedTile(GameTestHelper helper) {
        Fight fight = new Fight(helper, "cold_cuts");
        fight.signature(AbilityKind.COLD_CHOPPING_BOARD, wound -> fight.until(wound.thenExecute(() -> {
            helper.assertValueEqual(fight.marks(GroundMark.Form.LANE).size(), 8, "marked tiles");
            standsInTheLane(fight);
        }), "every chop missed", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoHopsToTheOtherTilesIsNeverChoppedAndTheChopperGetsStuck(GameTestHelper helper) {
        Fight fight = new Fight(helper, "cold_cuts");
        dodgesEveryLane(helper, fight, AbilityKind.COLD_CHOPPING_BOARD);
        fight.boss.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        fight.signature(AbilityKind.COLD_CHOPPING_BOARD, wound -> fight.until(wound.thenIdle(2).thenExecute(() -> {
            fight.immortal = false;
            fight.crawler.setHealth(fight.crawler.getMaxHealth());
        }), "the cleaver is not stuck", () -> fight.is(BossLook.Mood.STAGGERED)).thenExecute(() ->
                helper.assertValueEqual(fight.crawler.getHealth(), fight.crawler.getMaxHealth(), "health on the other tiles")).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aParcelHitsItsAddresseeUnlessTheyMove(GameTestHelper helper) {
        Fight fight = new Fight(helper, "cold_returns");
        fight.signature(AbilityKind.COLD_MISDELIVERY, wound -> fight.until(wound.thenExecute(() -> fight.stand(farCorner(fight))),
                "every parcel missed", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aParcelReturnedToItsSenderDazesTheBoss(GameTestHelper helper) {
        Fight fight = new Fight(helper, "cold_returns");
        fight.signature(AbilityKind.COLD_MISDELIVERY, wound -> fight.until(wound, "it never gets its own parcel", () -> {
            if (fight.boss.act().filter(AbilityKind.COLD_MISDELIVERY::equals).isPresent()) {
                fight.standNearBoss(2);
            }
            return fight.is(BossLook.Mood.STAGGERED);
        }).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theAvalancheRollsOverWhoeverStaysOnItsTrack(GameTestHelper helper) {
        Fight fight = new Fight(helper, "cold_haul");
        fight.signature(AbilityKind.COLD_AVALANCHE, wound -> fight.until(wound.thenExecute(() -> standsInTheLane(fight)),
                "the snowball missed", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void anAvalancheThatHitsNobodyExhaustsTheMammoth(GameTestHelper helper) {
        Fight fight = new Fight(helper, "cold_haul");
        dodgesEveryLane(helper, fight, AbilityKind.COLD_AVALANCHE);
        fight.signature(AbilityKind.COLD_AVALANCHE, wound -> fight.until(wound, "the mammoth is not dazed",
                () -> fight.is(BossLook.Mood.STAGGERED)).thenSucceed());
    }

    private static Vec3 darkSpot(Fight fight) {
        List<Vec3> lamps = fight.marks(GroundMark.Form.REFUGE).stream().map(Entity::position).toList();
        return IntStream.range(0, 14 * 14)
                .mapToObj(i -> fight.origin.add(i % 14 + 1.5, 1, i / 14 + 1.5))
                .filter(spot -> fight.arena.level().noCollision(fight.crawler.getDimensions(Pose.STANDING).makeBoundingBox(spot)))
                .max(Comparator.comparingDouble(spot -> lamps.stream().mapToDouble(spot::distanceTo).min().orElse(0)))
                .orElseThrow();
    }

    private static Vec3 onFirstRoots(Fight fight, double along, double turn) {
        GroundMark lane = fight.marks(GroundMark.Form.LANE).stream()
                .max(Comparator.comparingDouble(mark -> room(fight, mark, turn))).orElseThrow();
        return lane.position().add(Vec3.directionFromRotation(0, lane.turn() + (float) turn).scale(along));
    }

    private static double room(Fight fight, GroundMark lane, double turn) {
        Vec3 end = fight.arena.where(lane).add(Vec3.directionFromRotation(0, lane.turn() + (float) turn).scale(5));
        return Math.min(Math.min(end.x, 15 - end.x), Math.min(end.z, 15 - end.z));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theRootsComeUpWhereTheFirstWaveLeftRoom(GameTestHelper helper) {
        Fight fight = new Fight(helper, "hothouse_hungry_beds");
        fight.signature(AbilityKind.HOTHOUSE_RUNNERS, wound -> wound.thenExecute(() -> {
            helper.assertValueEqual(fight.marks(GroundMark.Form.LANE).size(), 4, "roots at once");
            fight.immortal = false;
            fight.crawler.setHealth(fight.crawler.getMaxHealth());
            fight.stand(onFirstRoots(fight, 5, 45));
        }).thenWaitUntil(() -> helper.assertFalse(fight.boss.isWindingUp(), "no roots")).thenIdle(3).thenExecute(() ->
                helper.assertValueEqual(fight.crawler.getHealth(), fight.crawler.getMaxHealth(), "health between the first roots"))
                .thenIdle(24).thenExecute(() ->
                        helper.assertTrue(fight.hurtByBoss(), "the second wave spares who does not move")).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theDeepBreathPullsAndThenBlowsAwayWhoeverIsNear(GameTestHelper helper) {
        Fight fight = new Fight(helper, "hothouse_damp_order");
        fight.signature(AbilityKind.HOTHOUSE_INHALE, wound -> fight.until(fight.until(wound.thenExecute(() -> fight.standNearBoss(4)),
                "nobody is pulled", () -> {
                    Vec3 way = fight.boss.position().subtract(fight.crawler.position()).horizontal().normalize();
                    return !fight.boss.isWindingUp() && MockCrawlers.timesMoved(fight.crawler, motion -> motion.horizontal().dot(way) > 0.03) > 10;
                }), "the breath hurts nobody", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theDeepBreathDoesNotReachBehindAPillar(GameTestHelper helper) {
        Fight fight = new Fight(helper, "hothouse_damp_order");
        fight.signature(AbilityKind.HOTHOUSE_INHALE, wound -> wound.thenExecute(() -> {
            fight.immortal = false;
            for (int y = 1; y < 7; y++) {
                for (int z = 0; z < 15; z++) {
                    fight.arena.set(2, y, z, Blocks.STONE);
                }
            }
            fight.stand(fight.origin.add(0.5, 1, 7.5));
            fight.crawler.setDeltaMovement(Vec3.ZERO);
            fight.crawler.setHealth(fight.crawler.getMaxHealth());
        }).thenExecuteFor(85, () -> helper.assertTrue(fight.crawler.getDeltaMovement().horizontalDistance() < 0.01, "pulled through a wall"))
                .thenExecute(() -> helper.assertValueEqual(fight.crawler.getHealth(), fight.crawler.getMaxHealth(), "health behind the pillar"))
                .thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theBellJarFallsWhereItsVictimStoodLast(GameTestHelper helper) {
        Fight fight = new Fight(helper, "hothouse_glass_keepers");
        fight.signature(AbilityKind.HOTHOUSE_BELL_JAR, wound -> fight.until(wound.thenExecute(() -> fight.standNearBoss(6)),
                "the jar missed", () -> !fight.marks(GroundMark.Form.JAR).isEmpty() && fight.hurtByBoss()).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aCollectorUnderItsOwnBellJarIsDazed(GameTestHelper helper) {
        Fight fight = new Fight(helper, "hothouse_glass_keepers");
        helper.onEachTick(() -> {
            if (fight.winds(AbilityKind.HOTHOUSE_BELL_JAR)) {
                fight.standNearBoss(1.2);
            }
        });
        fight.signature(AbilityKind.HOTHOUSE_BELL_JAR, wound -> fight.until(wound, "the Collector is not dazed",
                () -> fight.is(BossLook.Mood.STAGGERED)).thenSucceed());
    }

    private static void holdBoss(Fight fight, Vec3 at) {
        fight.boss.setPos(at.x, fight.origin.y + 1, at.z);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aFallingHouseFrontCrushesWhoeverIsUnderIt(GameTestHelper helper) {
        Fight fight = new Fight(helper, "backlot_stunts");
        fight.signature(AbilityKind.BACKLOT_FACADE, wound -> {
            GroundMark[] front = {null};
            GameTestSequence raised = wound.thenWaitUntil(() -> helper.assertFalse(fight.marks(GroundMark.Form.FACADE).isEmpty(), "no front"))
                    .thenExecute(() -> {
                        front[0] = fight.marks(GroundMark.Form.FACADE).getFirst();
                        helper.assertValueEqual(fight.marks(GroundMark.Form.REFUGE).size(), 3, "windows");
                    });
            fight.until(raised.thenExecute(() -> fight.stand(front[0].position().add(Vec3.directionFromRotation(0, front[0].turn()).scale(1)))),
                    "it fell on nobody", fight::hurtByBoss).thenSucceed();
        });
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoeverStandsInAWindowIsSparedAndBrunoUnderHisOwnFrontIsDazed(GameTestHelper helper) {
        Fight fight = new Fight(helper, "backlot_stunts");
        GroundMark[] front = {null};
        fight.boss.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        helper.onEachTick(() -> {
            if (front[0] != null && fight.winds(AbilityKind.BACKLOT_FACADE)) {
                Vec3 ahead = Vec3.directionFromRotation(0, front[0].turn());
                fight.stand(front[0].position().add(ahead.scale(3.5)));
                holdBoss(fight, front[0].position().add(ahead.scale(1.5)));
            }
        });
        fight.signature(AbilityKind.BACKLOT_FACADE, wound -> {
            GameTestSequence raised = wound.thenWaitUntil(() -> helper.assertFalse(fight.marks(GroundMark.Form.FACADE).isEmpty(), "no front"))
                    .thenExecute(() -> {
                        front[0] = fight.marks(GroundMark.Form.FACADE).getFirst();
                        fight.immortal = false;
                    });
            fight.until(raised, "Bruno is not dazed", () -> fight.is(BossLook.Mood.STAGGERED))
                    .thenExecute(() -> helper.assertValueEqual(fight.crawler.getHealth(), fight.crawler.getMaxHealth(), "health in a window")).thenSucceed();
        });
    }

    private static Vec3 mirrored(Fight fight, Vec3 at) {
        return new Vec3(2 * (fight.origin.x + 7.5) - at.x, at.y, 2 * (fight.origin.z + 7.5) - at.z);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aStandInWalkedIntoItsMonsterDazesIt(GameTestHelper helper) {
        Fight fight = new Fight(helper, "backlot_props");
        helper.onEachTick(() -> {
            if (fight.boss.act().filter(AbilityKind.BACKLOT_STAND_IN::equals).isPresent()) {
                holdBoss(fight, fight.origin.add(3.5, 1, 3.5));
                fight.stand(mirrored(fight, fight.origin.add(4.5, 1, 4.5)));
            }
        });
        fight.signature(AbilityKind.BACKLOT_STAND_IN, wound -> {
            GameTestSequence doubled = fight.until(wound, "no stand-in", () -> !fight.others().isEmpty()).thenExecute(() -> {
                CrawlCreature dummy = fight.others().getFirst();
                float before = dummy.getHealth();
                fight.hit(dummy, 100);
                helper.assertValueEqual(dummy.getHealth(), before, "health of a stand-in");
            });
            fight.until(doubled, "Zipperback is not dazed", () -> fight.is(BossLook.Mood.STAGGERED)).thenExecute(() -> {
                helper.assertFalse(fight.hurtByBoss(), "hurt from afar");
                helper.assertTrue(fight.others().isEmpty(), "the stand-in stays");
            }).thenSucceed();
        });
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aStandInHurtsWhoeverIsBesideItWhenItGoesOff(GameTestHelper helper) {
        Fight fight = new Fight(helper, "backlot_props");
        helper.onEachTick(() -> {
            if (fight.boss.act().filter(AbilityKind.BACKLOT_STAND_IN::equals).isPresent()) {
                fight.stand(fight.origin.add(7.5, 1, 7.5));
                holdBoss(fight, fight.origin.add(2, 1, 2));
            }
        });
        fight.signature(AbilityKind.BACKLOT_STAND_IN, wound -> fight.until(wound, "nobody hurt", fight::hurtByBoss).thenSucceed());
    }

    private static int quarter(Fight fight, Vec3 at) {
        return (at.x < fight.origin.x + 7.5 ? 0 : 1) + (at.z < fight.origin.z + 7.5 ? 0 : 2);
    }

    private static Vec3 corner(Fight fight, int quarter) {
        return fight.origin.add(quarter % 2 == 0 ? 2.5 : 12.5, 1, quarter < 2 ? 2.5 : 12.5);
    }

    private static void sitForTheAuteur(GameTestHelper helper, boolean inThePicture, Consumer<Fight> end) {
        Fight fight = new Fight(helper, "backlot_crew");
        List<Integer> shown = new ArrayList<>();
        helper.onEachTick(() -> {
            if (fight.winds(AbilityKind.BACKLOT_SHOT_LIST)) {
                fight.marks(GroundMark.Form.LANE).stream().map(frame -> quarter(fight, frame.position().add(0, 0, 1)))
                        .filter(quarter -> !shown.contains(quarter)).forEach(shown::add);
            }
        });
        fight.signature(AbilityKind.BACKLOT_SHOT_LIST, wound -> {
            GameTestSequence listed = fight.until(wound, "three shots", () -> shown.size() == 3).thenExecute(() -> {
                int spared = IntStream.range(0, 4).filter(quarter -> !shown.contains(quarter)).findFirst().orElseThrow();
                fight.stand(corner(fight, inThePicture ? shown.get(2) : spared));
            });
            listed.thenWaitUntil(() -> helper.assertTrue(fight.boss.act().filter(AbilityKind.BACKLOT_SHOT_LIST::equals).isEmpty(), "it never ends"))
                    .thenExecute(() -> end.accept(fight)).thenSucceed();
        });
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoeverIsInNoShotSpoilsTheListAndTheAuteurIsDazed(GameTestHelper helper) {
        sitForTheAuteur(helper, false, fight -> {
            helper.assertFalse(fight.hurtByBoss(), "hurt outside the picture");
            helper.assertTrue(fight.is(BossLook.Mood.STAGGERED), "the Auteur is not dazed");
        });
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoeverForgetsTheOrderOfTheShotsIsInOne(GameTestHelper helper) {
        sitForTheAuteur(helper, true, fight -> {
            helper.assertTrue(fight.hurtByBoss(), "not in the picture");
            helper.assertFalse(fight.is(BossLook.Mood.STAGGERED), "dazed after a good shot");
        });
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aShotFromTheDoorwayDoesNotHurtABoss(GameTestHelper helper) {
        Fight fight = new Fight(helper, "marble_goblins");
        int x = fight.arena.origin().getX();
        int z = fight.arena.origin().getZ();
        fight.fighting().thenExecute(() -> {
            Territory.bindTo(fight.boss, new Lair(x + 3, z - 1, x + 16, z + 16));
            float before = fight.boss.getHealth();
            fight.stand(fight.origin.add(2.6, 1, 7.5));
            fight.hit(fight.boss, 7);
            helper.assertValueEqual(fight.boss.getHealth(), before, "health after a shot from the doorway");
            fight.stand(fight.origin.add(3.2, 1, 7.5));
            fight.hit(fight.boss, 7);
            helper.assertTrue(fight.boss.getHealth() < before, "no harm from inside the Lair");
        }).thenSucceed();
    }

    private static void wallIn(Fight fight, Consumer<BlockPos> place) {
        fight.stand(fight.origin.add(1.5, 1, 7.5));
        fight.boss.setPos(fight.origin.add(11, 1, 7.5));
        for (int y = 1; y < 4; y++) {
            for (int x = 0; x < 3; x++) {
                for (int z = 6; z < 9; z++) {
                    if (x != 1 || z != 7 || y == 3) {
                        place.accept(fight.arena.origin().offset(x, y, z));
                    }
                }
            }
        }
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBossBreaksTheWallsACrawlerPuts(GameTestHelper helper) {
        Fight fight = new Fight(helper, "marble_goblins");
        Map<BlockPos, BlockState> before = new HashMap<>();
        fight.fighting().thenExecute(() -> {
            fight.arena.set(4, 1, 7, Blocks.STONE);
            before.putAll(fight.arena.blocks());
            ItemStack stones = new ItemStack(Items.COBBLESTONE, 64);
            fight.crawler.setItemInHand(InteractionHand.MAIN_HAND, stones);
            wallIn(fight, at -> {
                fight.crawler.gameMode.useItemOn(fight.crawler, fight.arena.level(), stones, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
                helper.assertTrue(fight.arena.level().getBlockState(at).is(Blocks.COBBLESTONE), "nothing placed at " + at);
            });
        }).thenWaitUntil(() -> helper.assertTrue(fight.boss.hasLineOfSight(fight.crawler), "the Crawler is still hidden"))
                .thenExecute(() -> {
                    helper.assertTrue(fight.is(BossLook.Mood.FIGHTING), "the Boss is " + fight.boss.bossLook());
                    fight.arena.blocks().forEach((at, block) -> helper.assertTrue(block.is(Blocks.COBBLESTONE) || block.equals(before.get(at)),
                            "the Boss changed what no Crawler placed at " + at));
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBossThatCannotGetAtAHiddenCrawlerStartsOver(GameTestHelper helper) {
        Fight fight = new Fight(helper, "marble_goblins");
        Map<BlockPos, BlockState> before = new HashMap<>();
        fight.until(fight.fighting().thenExecute(() -> {
            fight.hit(fight.boss, 20);
            wallIn(fight, at -> fight.arena.level().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()));
            before.putAll(fight.arena.blocks());
        }), "the fight goes on", () -> fight.is(BossLook.Mood.CALM))
                .thenExecute(() -> {
                    helper.assertValueEqual(fight.boss.getHealth(), fight.boss.getMaxHealth(), "health");
                    helper.assertTrue(before.equals(fight.arena.blocks()), "the Boss broke the Structure");
                })
                .thenExecuteFor(100, () -> helper.assertTrue(fight.is(BossLook.Mood.CALM), "it fights a Crawler it cannot see"))
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBossStaysWhenTheWorldTurnsPeaceful(GameTestHelper helper) {
        Fight fight = new Fight(helper, "marble_goblins");
        MinecraftServer server = fight.arena.level().getServer();
        Difficulty before = server.getWorldData().getDifficulty();
        fight.fighting().thenExecute(() -> server.setDifficulty(Difficulty.PEACEFUL, true))
                .thenIdle(10)
                .thenExecute(() -> {
                    server.setDifficulty(before, true);
                    helper.assertFalse(fight.boss.isRemoved(), "the Boss is gone");
                })
                .thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void noVehicleTakesABossOutOfItsLair(GameTestHelper helper) {
        Fight fight = new Fight(helper, "ghost_bandits");
        Minecart cart = EntityTypes.MINECART.create(fight.arena.level(), EntitySpawnReason.COMMAND);
        fight.fighting().thenExecute(() -> {
            cart.setPos(fight.boss.position());
            fight.arena.level().addFreshEntity(cart);
            helper.assertFalse(fight.boss.startRiding(cart), "the Boss got in");
        }).thenExecuteFor(20, () -> helper.assertFalse(fight.boss.isPassenger(), "the Boss rides")).thenSucceed();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aBlowBeforeTheDecoysStandDoesNotEndTheShellGame(GameTestHelper helper) {
        Fight fight = new Fight(helper, "ghost_bandits");
        fight.signature(AbilityKind.DECOYS, wound -> fight.until(wound.thenExecute(() -> fight.hit(fight.boss, 5)), "no decoys",
                () -> decoys(fight).size() >= 2 && !fight.is(BossLook.Mood.STAGGERED)).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aDecoyFeedsNoPassive(GameTestHelper helper) {
        Fight fight = new Fight(helper, "ghost_bandits");
        MinecraftServer server = fight.arena.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(fight.crawler), "crawl calling party_popper");
        Mob[] near = new Mob[1];
        fight.signature(AbilityKind.DECOYS, wound -> fight.until(wound, "no decoys", () -> decoys(fight).size() >= 2)
                .thenExecute(() -> {
                    CrawlCreature decoy = decoys(fight).getFirst();
                    Vec3 at = fight.arena.where(decoy);
                    Vec3 behind = at.subtract(fight.arena.where(fight.crawler)).horizontal().normalize().add(at);
                    near[0] = fight.arena.dummy(behind.x, behind.z);
                    decoy.hurtServer(fight.arena.level(), fight.arena.level().damageSources().source(Arms.BLAST_DAMAGE, fight.crawler), 5);
                    helper.assertTrue(decoy.isDeadOrDying(), "the decoy lives");
                })
                .thenIdle(20)
                .thenExecute(() -> helper.assertValueEqual(near[0].getHealth(), near[0].getMaxHealth(), "health beside the decoy"))
                .thenSucceed());
    }

    private static Vec3 untouched(Fight fight) {
        List<? extends GroundMark> lanes = fight.marks(GroundMark.Form.LANE);
        return IntStream.range(0, 14 * 14)
                .mapToObj(i -> fight.origin.add(i % 14 + 1, 1, i / 14 + 1))
                .max(Comparator.comparingDouble(spot -> lanes.stream().mapToDouble(lane -> besides(lane, spot)).min().orElse(0)))
                .orElseThrow();
    }

    private static double besides(GroundMark lane, Vec3 spot) {
        Vec3 way = Vec3.directionFromRotation(0, lane.turn());
        Vec3 there = spot.subtract(lane.position()).horizontal();
        double along = Math.clamp(there.dot(way), 0, lane.length());
        return there.distanceTo(way.scale(along)) - lane.halfWidth();
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theChainSweepsWhoeverStaysOnTheFloor(GameTestHelper helper) {
        Fight fight = new Fight(helper, "arcade_salvage_crew");
        fight.signature(AbilityKind.SWEEP, wound -> fight.until(wound.thenExecute(() -> {
            fight.standNearBoss(4);
            fight.crawler.setLastHurtByMob(null);
        }), "the chain missed", () -> fight.boss.act().filter(AbilityKind.SWEEP::equals).isPresent() && !fight.boss.isWindingUp()
                && fight.hurtByBoss()).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theChainPassesUnderWhoeverIsOffTheFloorAndThrowsTheDiver(GameTestHelper helper) {
        Fight fight = new Fight(helper, "arcade_salvage_crew");
        helper.onEachTick(() -> {
            if (fight.boss.act().filter(AbilityKind.SWEEP::equals).isPresent()) {
                fight.crawler.teleportTo(fight.origin.x + 1.5, fight.origin.y + 1.8, fight.origin.z + 1.5);
            }
        });
        fight.signature(AbilityKind.SWEEP, wound -> fight.until(wound, "the diver is steady", () -> fight.is(BossLook.Mood.STAGGERED))
                .thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theCarouselRunsDownWhoeverStaysOnItsLine(GameTestHelper helper) {
        Fight fight = new Fight(helper, "arcade_shoplifters");
        fight.signature(AbilityKind.CAROM, wound -> fight.until(wound.thenExecute(() ->
                helper.assertTrue(fight.marks(GroundMark.Form.LANE).size() > 1, "the ride has no rebound")),
                "the carousel missed", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theCarouselIsDizzyWhenEverybodyStoodBesideItsLines(GameTestHelper helper) {
        Fight fight = new Fight(helper, "arcade_shoplifters");
        fight.signature(AbilityKind.CAROM, wound -> fight.until(wound.thenIdle(2).thenExecute(() -> fight.stand(untouched(fight))),
                "the carousel is steady", () -> fight.is(BossLook.Mood.STAGGERED)).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void theWaveSparesOnlyItsGaps(GameTestHelper helper) {
        Fight fight = new Fight(helper, "arcade_chorus");
        fight.signature(AbilityKind.BREAKER, wound -> fight.until(wound.thenIdle(2).thenExecute(() -> {
            fight.immortal = false;
            fight.stand(untouched(fight));
            fight.crawler.setHealth(fight.crawler.getMaxHealth());
        }), "the wave never breaks", () -> fight.boss.act().isEmpty())
                .thenExecute(() -> helper.assertValueEqual(fight.crawler.getHealth(), fight.crawler.getMaxHealth(), "health in the gap"))
                .thenExecute(() -> fight.immortal = true)
                .thenWaitUntil(() -> helper.assertTrue(fight.winds(AbilityKind.BREAKER), "no second wave"))
                .thenIdle(2)
                .thenExecute(() -> {
                    GroundMark lane = fight.marks(GroundMark.Form.LANE).getFirst();
                    fight.stand(lane.position().add(Vec3.directionFromRotation(0, lane.turn()).scale(7)));
                    fight.immortal = false;
                    fight.crawler.setHealth(fight.crawler.getMaxHealth());
                })
                .thenWaitUntil(() -> helper.assertTrue(fight.crawler.getHealth() < fight.crawler.getMaxHealth(), "the wave missed"))
                .thenSucceed());
    }

    private static List<? extends FinaleProp> props(Fight fight, String look) {
        return fight.arena.level().getEntities(CreatureTypes.FINALE_PROP.get(), prop -> prop.look().equals(look));
    }

    private static void harmlessButForItsSignature(Fight fight) {
        fight.boss.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
    }

    private static Runnable mortal(Fight fight) {
        return () -> {
            fight.immortal = false;
            fight.crawler.setHealth(fight.crawler.getMaxHealth());
        };
    }

    private static void unhurt(GameTestHelper helper, Fight fight, String how) {
        helper.assertValueEqual(fight.crawler.getHealth(), fight.crawler.getMaxHealth(), "health " + how);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoHasNoChairWhenTheMusicStopsIsHurt(GameTestHelper helper) {
        Fight fight = new Fight(helper, "finale_court");
        harmlessButForItsSignature(fight);
        helper.onEachTick(() -> {
            if (fight.boss.act().filter(AbilityKind.FINALE_CHAIRS::equals).isPresent()) {
                fight.standNearBoss(1);
            }
        });
        fight.signature(AbilityKind.FINALE_CHAIRS, wound -> fight.until(wound, "nobody is hurt", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoAlwaysFindsAChairAndThenTheThroneDazesTheDuke(GameTestHelper helper) {
        Fight fight = new Fight(helper, "finale_court");
        harmlessButForItsSignature(fight);
        helper.onEachTick(() -> {
            List<? extends GroundMark> chairs = fight.marks(GroundMark.Form.REFUGE);
            List<? extends FinaleProp> thrones = props(fight, "throne");
            if (!chairs.isEmpty()) {
                fight.stand(thrones.isEmpty() ? chairs.getFirst().position() : thrones.getFirst().position());
            }
        });
        fight.signature(AbilityKind.FINALE_CHAIRS, wound -> fight.until(wound.thenIdle(20).thenExecute(mortal(fight)),
                "the Duke is not dazed", () -> fight.is(BossLook.Mood.STAGGERED))
                .thenExecute(() -> unhurt(helper, fight, "on the chairs"))
                .thenIdle(60).thenExecute(() -> helper.assertTrue(fight.is(BossLook.Mood.STAGGERED), "a lost throne is soon forgotten")).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void aKegWhoseSparkArrivesHurtsWhoeverIsNear(GameTestHelper helper) {
        Fight fight = new Fight(helper, "finale_fire");
        harmlessButForItsSignature(fight);
        fight.signature(AbilityKind.FINALE_POWDER_TRAIL, wound -> fight.until(wound.thenExecute(() -> {
            helper.assertValueEqual(fight.marks(GroundMark.Form.FUSE).size(), 3, "fuses");
            Vec3 keg = fight.marks(GroundMark.Form.CIRCLE).getFirst().position();
            Vec3 way = keg.subtract(fight.boss.position()).multiply(1, 0, 1).normalize();
            Vec3 middle = fight.origin.add(7.5, 0, 7.5);
            fight.stand(Stream.of(1, -1).map(side -> keg.add(-way.z * 2.5 * side, 0, way.x * 2.5 * side))
                    .min(Comparator.comparingDouble(middle::distanceToSqr)).orElseThrow());
        }), "no keg goes off", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void stampingOutEverySparkDazesMadameFlashpoint(GameTestHelper helper) {
        Fight fight = new Fight(helper, "finale_fire");
        harmlessButForItsSignature(fight);
        helper.onEachTick(() -> props(fight, "spark").stream().findFirst().ifPresent(spark -> fight.stand(spark.position())));
        fight.signature(AbilityKind.FINALE_POWDER_TRAIL, wound -> fight.until(wound, "she is not dazed",
                () -> fight.is(BossLook.Mood.STAGGERED))
                .thenExecute(() -> helper.assertTrue(fight.marks(GroundMark.Form.CIRCLE).isEmpty(), "a keg is still marked")).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoIgnoresTheMedleyIsHit(GameTestHelper helper) {
        Fight fight = new Fight(helper, "finale_champions");
        harmlessButForItsSignature(fight);
        helper.onEachTick(() -> fight.crawler.setOnGround(true));
        fight.signature(AbilityKind.FINALE_GREATEST_HITS, wound -> fight.until(wound.thenExecute(() -> fight.standNearBoss(3)),
                "every number missed", fight::hurtByBoss).thenSucceed());
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = LONG)
    static void whoAnswersEveryNumberOfTheMedleyIsNeverHitAndTiresTheChampion(GameTestHelper helper) {
        Fight fight = new Fight(helper, "finale_champions");
        harmlessButForItsSignature(fight);
        helper.onEachTick(() -> {
            if (!fight.marks(GroundMark.Form.HOP).isEmpty()) {
                fight.leap();
            } else if (!fight.marks(GroundMark.Form.CIRCLE).isEmpty()) {
                fight.standNearBoss(6.5);
            } else if (!fight.marks(GroundMark.Form.RING).isEmpty()) {
                fight.standNearBoss(3);
            }
        });
        fight.signature(AbilityKind.FINALE_GREATEST_HITS, wound -> fight.until(wound.thenIdle(20).thenExecute(mortal(fight)),
                "the champion is not tired", () -> fight.is(BossLook.Mood.STAGGERED))
                .thenExecute(() -> unhurt(helper, fight, "with the right answers")).thenSucceed());
    }
}
