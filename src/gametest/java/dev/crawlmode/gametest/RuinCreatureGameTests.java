package dev.crawlmode.gametest;

import static dev.crawlmode.gametest.CreatureGameTests.PATIENCE;
import static dev.crawlmode.gametest.CreatureGameTests.crawler;
import static dev.crawlmode.gametest.CreatureGameTests.factions;
import static dev.crawlmode.gametest.CreatureGameTests.fights;
import static dev.crawlmode.gametest.CreatureGameTests.isHurtBy;
import static dev.crawlmode.gametest.CreatureGameTests.onlyAbilities;
import static dev.crawlmode.gametest.CreatureGameTests.spawn;
import static dev.crawlmode.gametest.CreatureGameTests.strikesFrom;

import dev.crawlmode.creature.CrawlCreature;
import dev.crawlmode.creature.GhostCreature;
import dev.crawlmode.engine.faction.AbilityKind;
import dev.crawlmode.engine.faction.Faction;
import dev.crawlmode.engine.faction.MobDef;
import dev.crawlmode.engine.faction.Rank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class RuinCreatureGameTests {
    private static final String GHOSTS = "ghost_bandits";
    private static final String BEASTS = "wild_beasts";
    private static final String CULT = "ash_cult";
    private static final int EVERY_TICK_OF_AN_OPENING = 15;

    private RuinCreatureGameTests() {}

    private static boolean strikes(CrawlCreature creature, AbilityKind kind) {
        return !creature.isWindingUp() && creature.act().filter(kind::equals).isPresent();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void ghostCutthroatFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, GHOSTS, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void ghostHighwaymanFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, GHOSTS, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void ghostFenceFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, GHOSTS, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void rubbleProwlerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, BEASTS, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void tuskBreakerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, BEASTS, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void beastcallerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, BEASTS, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void ashenAcolyteFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, CULT, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void lampZealotFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, CULT, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void lampOracleFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, CULT, Rank.SHAMAN);
    }

    private static final class FadeWatch {
        private boolean faded;
        private int solidFor;
        private int fades;
    }

    @CrawlGameTest(maxTicks = 1200)
    static void aFadedGhostIsSafeButHarmlessAndCanBeHitBeforeItStrikes(GameTestHelper helper) {
        walls(helper);
        ServerPlayer crawler = crawler(helper);
        GhostCreature ghost = (GhostCreature) spawn(helper, GHOSTS, Rank.GRUNT, 6, 4);
        FadeWatch watch = new FadeWatch();
        helper.onEachTick(() -> {
            Vec3 at = helper.relativeVec(ghost.position());
            helper.assertTrue(at.x > 0 && at.x < 9 && at.z > 0 && at.z < 9 && at.y >= 1 && at.y < 3, "the ghost left the room to " + at);
            helper.assertTrue(helper.getLevel().noCollision(ghost), "the ghost is stuck in a wall");
            boolean wasFaded = watch.faded;
            int openFor = ghost.isFaded() ? watch.solidFor : watch.solidFor + 1;
            if (ghost.isFaded()) {
                watch.fades += watch.faded ? 0 : 1;
                watch.faded = true;
                watch.solidFor = 0;
                helper.assertFalse(ghost.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(crawler), 1),
                        "a faded ghost was hit");
            } else {
                watch.faded = false;
                watch.solidFor++;
            }
            boolean hurt = isHurtBy(crawler, ghost);
            crawler.setHealth(crawler.getMaxHealth());
            helper.assertFalse(hurt && wasFaded && watch.faded, "struck while faded");
            boolean returnedBefore = watch.fades > (watch.faded ? 1 : 0);
            if (hurt && returnedBefore) {
                helper.assertTrue(openFor >= EVERY_TICK_OF_AN_OPENING, "struck " + openFor + " ticks after its return");
                if (watch.fades >= 2 && !watch.faded) {
                    helper.assertTrue(ghost.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(crawler), 1),
                            "a solid ghost could not be hit");
                    helper.succeed();
                }
            }
        });
    }

    static void walls(GameTestHelper helper) {
        for (int i = 0; i < 9; i++) {
            for (int y = 1; y < 5; y++) {
                for (BlockPos pos : new BlockPos[] {new BlockPos(i, y, 0), new BlockPos(i, y, 8), new BlockPos(0, y, i), new BlockPos(8, y, i)}) {
                    helper.setBlock(pos, Blocks.STONE_BRICKS);
                }
            }
        }
    }

    @CrawlGameTest
    static void onlyGhostsAreGivenAnAbilityToFade(GameTestHelper helper) {
        for (Faction faction : factions().all()) {
            for (MobDef mob : faction.mobs().values()) {
                if (mob.abilities().stream().anyMatch(ability -> ability.kind() == AbilityKind.FADE)) {
                    helper.assertTrue(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(mob.entity()))
                            .create(helper.getLevel(), EntitySpawnReason.EVENT) instanceof GhostCreature, mob.name() + " cannot fade");
                }
            }
        }
        helper.succeed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aBlunderbussHitsWithMoreThanOnePellet(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        onlyAbilities(spawn(helper, GHOSTS, Rank.ELITE, 4, 4));
        helper.succeedWhen(() -> helper.assertTrue(crawler.getHealth() <= crawler.getMaxHealth() - 4, "not hit by two pellets"));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aGraspingHandDragsTheCrawlerToTheFence(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        onlyAbilities(spawn(helper, GHOSTS, Rank.SHAMAN, 7, 4));
        helper.succeedWhen(() -> helper.assertTrue(crawler.getDeltaMovement().x > 0.4, "not dragged"));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aPounceCarriesTheProwlerOntoTheCrawler(GameTestHelper helper) {
        strikesFrom(helper, BEASTS, Rank.GRUNT, 7);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void tusksTossTheCrawlerIntoTheAir(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        onlyAbilities(spawn(helper, BEASTS, Rank.ELITE, 4, 4));
        helper.succeedWhen(() -> helper.assertTrue(crawler.getDeltaMovement().y > 0.5, "not tossed"));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aBrambleSnareHoldsTheCrawler(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        onlyAbilities(spawn(helper, BEASTS, Rank.SHAMAN, 7, 4));
        helper.succeedWhen(() -> helper.assertTrue(crawler.hasEffect(MobEffects.SLOWNESS), "not held"));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void anEruptionMissesACrawlerWhoLeavesTheMark(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature acolyte = onlyAbilities(spawn(helper, CULT, Rank.GRUNT, 7, 4));
        boolean[] marked = {false};
        helper.onEachTick(() -> {
            helper.assertValueEqual(crawler.getHealth(), crawler.getMaxHealth(), "health of a Crawler who moved");
            if (strikes(acolyte, AbilityKind.ERUPT) && !marked[0]) {
                marked[0] = true;
                crawler.snapTo(helper.absoluteVec(new Vec3(1.5, 1, 7.5)));
            } else if (marked[0] && !strikes(acolyte, AbilityKind.ERUPT)) {
                helper.succeed();
            }
        });
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aWhirlingLampReachesPastArmsLength(GameTestHelper helper) {
        strikesFrom(helper, CULT, Rank.ELITE, 4);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aLampRippleHitsTheGroundedAndPassesUnderTheRaised(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 7), Blocks.STONE);
        ServerPlayer raised = crawler(helper);
        raised.snapTo(helper.absoluteVec(new Vec3(1.5, 2, 7.5)));
        ServerPlayer grounded = crawler(helper);
        CrawlCreature oracle = onlyAbilities(spawn(helper, CULT, Rank.SHAMAN, 5, 4));
        boolean[] rippled = {false};
        helper.onEachTick(() -> {
            if (strikes(oracle, AbilityKind.RIPPLE)) {
                if (!rippled[0]) {
                    raised.setHealth(raised.getMaxHealth());
                    grounded.setHealth(grounded.getMaxHealth());
                }
                rippled[0] = true;
            } else if (rippled[0]) {
                helper.assertTrue(grounded.getHealth() < grounded.getMaxHealth(), "the ripple did no damage");
                helper.assertValueEqual(raised.getHealth(), raised.getMaxHealth(), "health above the ripple");
                helper.succeed();
            }
        });
    }
}
