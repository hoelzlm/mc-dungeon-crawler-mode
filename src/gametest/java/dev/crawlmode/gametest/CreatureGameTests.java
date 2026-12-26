package dev.crawlmode.gametest;

import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.creature.CrawlCreature;
import dev.crawlmode.engine.faction.Factions;
import dev.crawlmode.engine.faction.MobDef;
import dev.crawlmode.engine.faction.Rank;
import dev.crawlmode.engine.floorgen.FloorTemplate;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class CreatureGameTests {
    private static final String GOBLINS = "marble_goblins";
    private static final String CONSTRUCTS = "brass_constructs";
    private static final String LLAMAS = "sour_llamas";
    private static final Vec3 CRAWLER_SPOT = new Vec3(1.5, 1, 4.5);
    static final int PATIENCE = 600;

    private CreatureGameTests() {}

    static Factions factions() {
        return Factions.shipped();
    }

    static ServerPlayer crawler(GameTestHelper helper) {
        ServerPlayer crawler = MockCrawlers.join(helper);
        crawler.snapTo(helper.absoluteVec(CRAWLER_SPOT), -90, 0);
        return crawler;
    }

    static CrawlCreature spawn(GameTestHelper helper, String faction, Rank rank, int x, int z) {
        CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack().withLevel(helper.getLevel())
                .withPosition(helper.absoluteVec(new Vec3(x + 0.5, 1, z + 0.5)));
        source.getServer().getCommands().performPrefixedCommand(source, "crawl spawn " + faction + " " + rank.key());
        BlockPos at = helper.absolutePos(new BlockPos(x, 1, z));
        String name = factions().faction(faction).mob(rank).name();
        List<CrawlCreature> found = helper.getLevel().getEntitiesOfClass(CrawlCreature.class,
                AABB.ofSize(Vec3.atCenterOf(at), 1, 2, 1),
                creature -> creature.hasCustomName() && creature.getCustomName().getString().equals(name));
        helper.assertValueEqual(found.size(), 1, name + " spawned");
        return found.get(0);
    }

    static <T extends Mob> T onlyAbilities(T mob) {
        mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        mob.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        return mob;
    }

    static boolean isHurtBy(ServerPlayer crawler, CrawlCreature creature) {
        return crawler.getHealth() < crawler.getMaxHealth() && crawler.getLastDamageSource() != null
                && crawler.getLastDamageSource().getEntity() == creature;
    }

    static void succeedWhenHurt(GameTestHelper helper, LivingEntity victim, Mob attacker) {
        helper.onEachTick(() -> {
            if (victim.getLastDamageSource() != null && victim.getLastDamageSource().getEntity() != attacker) {
                victim.setHealth(victim.getMaxHealth());
                victim.damageCooldownTime = 0;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(victim.getHealth() < victim.getMaxHealth(), attacker.getName().getString() + " did no damage");
            helper.assertTrue(victim.getLastDamageSource() != null && victim.getLastDamageSource().getEntity() == attacker,
                    "hurt by something else");
        });
    }

    static void fights(GameTestHelper helper, String faction, Rank rank) {
        ServerPlayer crawler = crawler(helper);
        succeedWhenHurt(helper, crawler, spawn(helper, faction, rank, 6, 4));
    }

    static void strikesFrom(GameTestHelper helper, String faction, Rank rank, int x) {
        ServerPlayer crawler = crawler(helper);
        succeedWhenHurt(helper, crawler, onlyAbilities(spawn(helper, faction, rank, x, 4)));
    }

    @CrawlGameTest
    static void aMonsterDoesNotNoticeACrawlerInTheNextRoom(GameTestHelper helper) {
        double sees = spawn(helper, GOBLINS, Rank.GRUNT, 6, 4).getAttributeValue(Attributes.FOLLOW_RANGE);
        helper.assertTrue(sees > FloorTemplate.SIZE / 2.0 && sees < FloorTemplate.SIZE, "a Grunt sees " + sees + " blocks far");
        helper.succeed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void hallGoblinFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, GOBLINS, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void goblinBruteFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, GOBLINS, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void goblinHexerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, GOBLINS, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void clockworkSkitterFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, CONSTRUCTS, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void gearworkSentinelFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, CONSTRUCTS, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void sparkcallerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, CONSTRUCTS, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void llamaRustlerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, LLAMAS, Rank.GRUNT);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void llamaEnforcerFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, LLAMAS, Rank.ELITE);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void llamaAlchemistFindsAndHurtsACrawler(GameTestHelper helper) {
        fights(helper, LLAMAS, Rank.SHAMAN);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aThrownBombHurtsTheCrawlerButNeitherBlocksNorGoblins(GameTestHelper helper) {
        BlockPos glass = new BlockPos(1, 1, 5);
        helper.setBlock(glass, Blocks.GLASS);
        ServerPlayer crawler = crawler(helper);
        CrawlCreature bystander = spawn(helper, GOBLINS, Rank.ELITE, 2, 3);
        bystander.setNoAi(true);
        CrawlCreature thrower = onlyAbilities(spawn(helper, GOBLINS, Rank.GRUNT, 7, 4));
        helper.succeedWhen(() -> {
            helper.assertTrue(crawler.getHealth() < crawler.getMaxHealth(), "no bomb hit");
            helper.assertTrue(crawler.getLastDamageSource().getEntity() == thrower, "hurt by something else");
            helper.assertBlockPresent(Blocks.GLASS, glass);
            helper.assertValueEqual(bystander.getHealth(), bystander.getMaxHealth(), "health of the goblin in the blast");
        });
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aChargeCarriesTheBruteIntoTheCrawler(GameTestHelper helper) {
        strikesFrom(helper, GOBLINS, Rank.ELITE, 7);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aGroundSlamReachesPastArmsLength(GameTestHelper helper) {
        strikesFrom(helper, CONSTRUCTS, Rank.ELITE, 4);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aGroundSlamPushesNobodyItDoesNotHurt(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        Mob unhurt = helper.spawnWithNoFreeWill(EntityTypes.COW, new BlockPos(2, 1, 2));
        unhurt.setNoAi(true);
        unhurt.setPermanentlyInvulnerable(true);
        onlyAbilities(spawn(helper, CONSTRUCTS, Rank.ELITE, 4, 4));
        Vec3 spot = unhurt.position();
        helper.succeedWhen(() -> {
            helper.assertTrue(crawler.hasEffect(MobEffects.SLOWNESS), "no slam yet");
            helper.assertValueEqual(unhurt.getDeltaMovement().horizontalDistance(), 0.0, "push of the cow");
            helper.assertValueEqual(unhurt.position(), spot, "place of the cow");
        });
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aSteamJetBurnsWhatStandsBeyondTheSlam(GameTestHelper helper) {
        strikesFrom(helper, CONSTRUCTS, Rank.ELITE, 6);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aLlamasSpitSlowsTheCrawler(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        onlyAbilities(spawn(helper, LLAMAS, Rank.GRUNT, 7, 4));
        helper.succeedWhen(() -> helper.assertTrue(crawler.hasEffect(MobEffects.SLOWNESS), "not slowed"));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aShotThatStopsRightBeforeTheCrawlerDoesNotPassThrough(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature llama = onlyAbilities(spawn(helper, LLAMAS, Rank.GRUNT, 6, 4));
        llama.snapTo(helper.absoluteVec(new Vec3(6.060814703814685, 1, 4.939185296185315)), 90, 0);
        succeedWhenHurt(helper, crawler, llama);
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aBatteredSkitterBlowsItselfUp(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        CrawlCreature skitter = onlyAbilities(spawn(helper, CONSTRUCTS, Rank.GRUNT, 3, 4));
        skitter.setHealth(skitter.getMaxHealth() / 3);
        helper.succeedWhen(() -> {
            helper.assertFalse(skitter.isAlive(), "still ticking");
            helper.assertTrue(crawler.getHealth() < crawler.getMaxHealth(), "the blast did no damage");
        });
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aShamanMendsAWoundedAlly(GameTestHelper helper) {
        CrawlCreature wounded = spawn(helper, GOBLINS, Rank.ELITE, 2, 4);
        wounded.setNoAi(true);
        wounded.setHealth(5);
        spawn(helper, GOBLINS, Rank.SHAMAN, 6, 4);
        helper.succeedWhen(() -> helper.assertTrue(wounded.hasEffect(MobEffects.REGENERATION), "no healing"));
    }

    @CrawlGameTest
    static void aFactionDoesNotFightItself(GameTestHelper helper) {
        CrawlCreature one = spawn(helper, GOBLINS, Rank.GRUNT, 2, 4);
        CrawlCreature other = spawn(helper, GOBLINS, Rank.ELITE, 6, 4);
        one.setTarget(other);
        helper.assertTrue(one.getTarget() == null, "a goblin targets a goblin");
        other.hurtServer(helper.getLevel(), helper.getLevel().damageSources().mobAttack(one), 5);
        helper.assertValueEqual(other.getHealth(), other.getMaxHealth(), "health after a friendly hit");
        helper.succeed();
    }

    @CrawlGameTest
    static void creaturesNeitherDespawnNorBurnInDaylight(GameTestHelper helper) {
        int x = 1;
        for (String faction : List.of(GOBLINS, CONSTRUCTS, LLAMAS)) {
            int z = 1;
            for (Rank rank : Rank.values()) {
                CrawlCreature creature = spawn(helper, faction, rank, x, z);
                helper.assertTrue(creature.isPersistenceRequired() && !creature.removeWhenFarAway(1.0e6), rank + " despawns");
                helper.assertFalse(creature.is(EntityTypeTags.BURN_IN_DAYLIGHT), rank + " burns in daylight");
                z += 3;
            }
            x += 3;
        }
        helper.succeed();
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void theLargestCreatureWalksThroughAFloorDoor(GameTestHelper helper) {
        for (int z = 0; z < 9; z++) {
            for (int y = 1; y < 6; y++) {
                if (z < 3 || z > 6 || y > 3) {
                    helper.setBlock(new BlockPos(4, y, z), Blocks.QUARTZ_BRICKS);
                }
            }
        }
        ServerPlayer crawler = crawler(helper);
        crawler.snapTo(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        CrawlCreature sentinel = spawn(helper, CONSTRUCTS, Rank.ELITE, 7, 7);
        helper.succeedWhen(() -> helper.assertTrue(helper.relativeVec(sentinel.position()).x < 3.2, "did not get through the door"));
    }

    @CrawlGameTest(maxTicks = PATIENCE)
    static void aVanillaMobUsesTheAbilitiesOfItsData(GameTestHelper helper) {
        ServerPlayer crawler = crawler(helper);
        Mob husk = EntityTypes.HUSK.create(helper.getLevel(), EntitySpawnReason.EVENT);
        husk.snapTo(helper.absoluteVec(new Vec3(7.5, 1, 4.5)));
        Allegiance.enlist(husk, new MobDef(GOBLINS, Rank.SHAMAN, "minecraft:husk", "Guest", 20, 1, 1, Map.of(),
                List.of(factions().ability("fireball").orElseThrow())));
        onlyAbilities(husk);
        helper.getLevel().addFreshEntity(husk);
        succeedWhenHurt(helper, crawler, husk);
    }
}
