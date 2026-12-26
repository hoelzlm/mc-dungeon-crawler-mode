package dev.crawlmode.adapter;

import com.mojang.logging.LogUtils;
import dev.crawlmode.adapter.SparringBout.Result;
import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.engine.boss.Bosses;
import dev.crawlmode.engine.faction.Faction;
import dev.crawlmode.engine.faction.Rank;
import dev.crawlmode.engine.floorgen.Cell;
import dev.crawlmode.engine.floorgen.CellPos;
import dev.crawlmode.engine.floorgen.FloorLayout;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.floorgen.FloorTemplate;
import dev.crawlmode.engine.vermin.VerminKind;
import dev.crawlmode.engine.vermin.VerminKinds;
import dev.crawlmode.gametest.CrawlGameTest;
import dev.crawlmode.gametest.Crawls;
import dev.crawlmode.gametest.MockCrawlers;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.slf4j.Logger;

final class BalanceGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_TICKS = SparringBout.TIME_LIMIT * 4;
    private static final int APART = 32;
    private static final int PER_ROW = 8;
    private static final int RINGS = 80;
    private static final BlockPos FIRST = new BlockPos(1000, 120, 1000);
    private static final double CAREFUL = 0.75;
    private static final double CARELESS = 0;
    private static final int ROUNDS = Integer.getInteger("crawlmode.balance.rounds", 1);
    private static final int ONLY_FLOOR = Integer.getInteger("crawlmode.balance.floor", 0);
    private static final int ROUNDS_PER_ROOM = Math.max(ROUNDS, 20);
    private static final int ROUNDS_PER_BOSS = Math.max(ROUNDS, 6);
    private static final int ROUNDS_PER_CARELESS_BOSS = Math.max(ROUNDS, 2);
    private static final int ABOVE_THE_FLOOR = 150;
    private static final List<String> CALLING_AND_IMPROVEMENT = List.of("sore_loser", "long_list");
    private static final String HEALTH_BARS = "health bars lost";
    private static final double HARDEST_BOSS_HIT_AT_LEAST = 0.4;
    private static final boolean EVERY_GROUP = Boolean.getBoolean("crawlmode.balance.groups");
    private static final List<Integer> GROUPS = List.of(3, 5, 10);
    private static final List<Integer> SAMPLED_FLOORS = List.of(1, 5, 9);

    private BalanceGameTests() {}

    private record Match(String label, List<SparringBout> rounds) {
        private boolean isOver() {
            return rounds.stream().allMatch(bout -> bout.result().isPresent());
        }

        private Stream<Result> results() {
            return rounds.stream().map(bout -> bout.result().orElseThrow());
        }

        private double mean(ToDoubleFunction<Result> measure) {
            return results().mapToDouble(measure).average().orElseThrow();
        }

        private Result worstHit() {
            return results().max(Comparator.comparingDouble(Result::biggestShare)).orElseThrow();
        }

        private String sources() {
            Map<String, Double> bars = new HashMap<>();
            results().forEach(result -> result.sources().forEach((from, damage) ->
                    bars.merge(from, damage / result.maxHealth() / rounds.size(), Double::sum)));
            return bars.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(4)
                    .map(from -> String.format(Locale.ROOT, "%s %.2f", from.getKey(), from.getValue())).collect(Collectors.joining(", "));
        }

        private String row() {
            return String.format(Locale.ROOT, "%-60s %5.1f s | %5.2f dmg/s | %4.2f bars | worst hit %3.0f%% (%s) | %s%s", label,
                    mean(Result::seconds), mean(result -> result.damage() / result.seconds()), mean(Result::healthBars),
                    worstHit().biggestShare() * 100, worstHit().biggestHitFrom(), sources(), results().allMatch(Result::won) ? "" : " NOT WON");
        }
    }

    private static final class Card {
        private final GameTestHelper helper;
        private final Map<SparringBout.Ring, SparringBout> rings = new LinkedHashMap<>();
        private final Set<Match> reported = new HashSet<>();
        private final Deque<SparringBout> waiting = new ArrayDeque<>();
        private final List<Match> matches = new ArrayList<>();

        private Card(GameTestHelper helper) {
            this.helper = helper;
        }

        private Match match(SparringGear gear, double attention, String... opponents) {
            return match(ROUNDS, gear, attention, opponents);
        }

        private Match match(int times, SparringGear gear, double attention, String... opponents) {
            List<SparringBout> rounds = new ArrayList<>();
            for (int round = 0; round < times; round++) {
                rounds.add(new SparringBout(gear, List.of(opponents), attention));
            }
            Match match = new Match(gear + (attention == CARELESS ? " careless" : "") + " vs " + String.join(" + ", opponents), rounds);
            matches.add(match);
            rounds.forEach(Stream.of(opponents).anyMatch(name -> name.endsWith(Bosses.RANK_KEY)) ? waiting::addFirst : waiting::addLast);
            return match;
        }

        private Match together(int crawlers, SparringGear gear, String boss, BlockPos corner) {
            SparringBout.Ring first = SparringBout.Ring.build(helper, corner);
            SparringBout lead = new SparringBout(gear, List.of(boss), CAREFUL);
            rings.put(first, lead);
            lead.enter(first);
            for (int i = 1; i < crawlers; i++) {
                SparringBout.Ring ring = new SparringBout.Ring(helper, first.level(), MockCrawlers.join(helper), corner);
                SparringBout bout = new SparringBout(gear, List.of(), CAREFUL);
                rings.put(ring, bout);
                bout.enter(ring);
            }
            Match match = new Match(crawlers + " x " + gear + " vs " + boss, List.of(lead));
            matches.add(match);
            return match;
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        void onDamage(LivingDamageEvent.Pre event) {
            rings.forEach((ring, bout) -> {
                if (ring.crawler() == event.getEntity()) {
                    bout.hurt(event.getNewDamage(), event.getSource().getEntity(), event.getSource().getMsgId());
                    event.setNewDamage(0);
                }
            });
        }

        private void report() {
            matches.stream().filter(match -> match.isOver() && reported.add(match))
                    .forEach(match -> LOGGER.info("[Balance] {}", match.row()));
        }

        private void tick() {
            report();
            for (Map.Entry<SparringBout.Ring, SparringBout> taken : rings.entrySet()) {
                taken.getKey().rest();
                taken.getValue().tick();
                if (taken.getValue().result().isPresent() && !waiting.isEmpty()) {
                    taken.setValue(waiting.poll());
                    taken.getValue().enter(taken.getKey());
                }
            }
        }

        private void fight(Runnable judge) {
            for (int i = 0; i < RINGS && !waiting.isEmpty(); i++) {
                SparringBout.Ring ring = SparringBout.Ring.build(helper, FIRST.offset(i % PER_ROW * APART, 0, i / PER_ROW * APART));
                rings.put(ring, waiting.poll());
                rings.get(ring).enter(ring);
            }
            NeoForge.EVENT_BUS.register(this);
            helper.onEachTick(this::tick);
            helper.startSequence()
                    .thenWaitUntil(() -> helper.assertTrue(matches.stream().allMatch(Match::isOver),
                            "still fighting: " + rings.values().stream().filter(bout -> bout.result().isEmpty()).map(SparringBout::state).toList()))
                    .thenExecute(() -> {
                        NeoForge.EVENT_BUS.unregister(this);
                        report();
                        judge.run();
                    })
                    .thenSucceed();
        }
    }

    private static String foe(Faction faction, Rank rank) {
        return faction.id() + " " + rank.key();
    }

    private static void between(GameTestHelper helper, Match match, String what, ToDoubleFunction<Result> measure, double least, double most) {
        double value = match.mean(measure);
        helper.assertTrue(value >= least && value <= most,
                String.format(Locale.ROOT, "%s: %s is %.2f, wanted %.2f to %.2f", match.label(), what, value, least, most));
    }

    private static void hitsHard(GameTestHelper helper, FloorSpec spec, List<Match> bosses) {
        double hardest = bosses.stream().mapToDouble(match -> match.worstHit().biggestShare()).max().orElseThrow();
        helper.assertTrue(hardest >= HARDEST_BOSS_HIT_AT_LEAST, String.format(Locale.ROOT,
                "no Boss of Floor %d takes more than %.2f of health with one hit, wanted %.2f",
                spec.floor(), hardest, HARDEST_BOSS_HIT_AT_LEAST));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = MAX_TICKS)
    static void theFirstFloorsAreAsHardAsIntended(GameTestHelper helper) {
        fightThrough(helper, 1, 3);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = MAX_TICKS)
    static void theMiddleFloorsAreAsHardAsIntended(GameTestHelper helper) {
        fightThrough(helper, 4, 6);
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = MAX_TICKS)
    static void theLastFloorsAreAsHardAsIntended(GameTestHelper helper) {
        fightThrough(helper, 7, FloorSpec.ALL.size());
    }

    private static void fightThrough(GameTestHelper helper, int from, int to) {
        Card card = new Card(helper);
        List<Runnable> judges = new ArrayList<>();
        List<FloorSpec> wanted = FloorSpec.ALL.stream().filter(spec -> spec.floor() >= from && spec.floor() <= to)
                .filter(spec -> ONLY_FLOOR == 0 || ONLY_FLOOR == spec.floor()).toList();
        if (wanted.isEmpty()) {
            helper.succeed();
            return;
        }
        for (FloorSpec spec : wanted) {
            SparringGear gear = SparringGear.arriving(spec);
            SparringGear better = SparringGear.later(spec);
            List<Match> bosses = new ArrayList<>();
            for (VerminKind kind : VerminKinds.shipped().forFloor(spec.floor())) {
                String vermin = Allegiance.VERMIN + " " + kind.id();
                Match one = card.match(gear, CAREFUL, vermin);
                Match three = card.match(gear, CAREFUL, vermin, vermin, vermin);
                judges.add(() -> between(helper, one, HEALTH_BARS, Result::healthBars, 0, 0.2));
                judges.add(() -> between(helper, three, HEALTH_BARS, Result::healthBars, 0, 0.5));
                if (spec.floor() == 1) {
                    Match bare = card.match(SparringGear.BARE_HANDS, CAREFUL, vermin);
                    judges.add(() -> between(helper, bare, HEALTH_BARS, Result::healthBars, 0, 0.6));
                }
            }
            for (Faction faction : FactionMobs.factions().forFloor(spec.floor())) {
                String grunt = foe(faction, Rank.GRUNT);
                String elite = foe(faction, Rank.ELITE);
                String shaman = foe(faction, Rank.SHAMAN);
                if (spec.floor() == 1) {
                    Match first = card.match(SparringGear.BARE_HANDS, CAREFUL, grunt);
                    judges.add(() -> between(helper, first, HEALTH_BARS, Result::healthBars, 0, 1));
                    card.match(SparringGear.BARE_HANDS, CAREFUL, grunt, grunt);
                    card.match(SparringGear.BARE_HANDS, CAREFUL, elite);
                }
                card.match(gear, CAREFUL, grunt);
                card.match(gear, CAREFUL, elite);
                card.match(gear, CAREFUL, shaman);
                Match pair = card.match(gear, CAREFUL, grunt, grunt);
                judges.add(() -> between(helper, pair, HEALTH_BARS, Result::healthBars, 0, 0.8));
                for (SparringGear worn : List.of(gear, better)) {
                    Match room = card.match(ROUNDS_PER_ROOM, worn, CAREFUL, grunt, elite, shaman, grunt);
                    judges.add(() -> between(helper, room, HEALTH_BARS, Result::healthBars, 0.05, 2));
                }
                Match boss = card.match(ROUNDS_PER_BOSS, better, CAREFUL, faction.id() + " " + Bosses.RANK_KEY);
                Match tanked = card.match(ROUNDS_PER_CARELESS_BOSS, better, CARELESS, faction.id() + " " + Bosses.RANK_KEY);
                judges.add(() -> between(helper, boss, "seconds", Result::seconds, 35, 150));
                judges.add(() -> between(helper, boss, HEALTH_BARS, Result::healthBars, 0.3, 8));
                judges.add(() -> between(helper, tanked, "the worst hit as a share of health", Result::biggestShare, 0.05, 0.9));
                bosses.add(boss);
                bosses.add(tanked);
            }
            judges.add(() -> hitsHard(helper, spec, bosses));
        }
        card.fight(() -> judges.forEach(Runnable::run));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = MAX_TICKS)
    static void aBossLastsForAGroupAsWell(GameTestHelper helper) {
        Card card = new Card(helper);
        List<Runnable> judges = new ArrayList<>();
        int number = 0;
        for (FloorSpec spec : FloorSpec.ALL) {
            if (ONLY_FLOOR == 0 ? !EVERY_GROUP && !SAMPLED_FLOORS.contains(spec.floor()) : ONLY_FLOOR != spec.floor()) {
                continue;
            }
            List<Faction> factions = FactionMobs.factions().forFloor(spec.floor());
            for (Faction faction : factions.subList(0, 1)) {
                for (int group : EVERY_GROUP ? Stream.concat(Stream.of(1), GROUPS.stream()).toList() : GROUPS) {
                    Match match = card.together(group, SparringGear.later(spec), faction.id() + " " + Bosses.RANK_KEY,
                            FIRST.offset(number % PER_ROW * APART, 0, number / PER_ROW * APART));
                    number++;
                    if (group > 1) {
                        judges.add(() -> between(helper, match, "seconds", Result::seconds, 50, 150));
                    }
                }
            }
        }
        card.fight(() -> judges.forEach(Runnable::run));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = MAX_TICKS)
    static void theLastFloorIsStillAFightForAFullBuild(GameTestHelper helper) {
        FloorSpec last = FloorSpec.last();
        SparringGear full = SparringGear.full(last);
        Card card = new Card(helper);
        List<Runnable> judges = new ArrayList<>();
        for (Faction faction : FactionMobs.factions().forFloor(last.floor())) {
            Match room = card.match(1, full, CAREFUL, foe(faction, Rank.GRUNT), foe(faction, Rank.ELITE), foe(faction, Rank.SHAMAN),
                    foe(faction, Rank.GRUNT));
            Match boss = card.match(1, full, CAREFUL, faction.id() + " " + Bosses.RANK_KEY);
            judges.add(() -> between(helper, room, HEALTH_BARS, Result::healthBars, 0.05, 2));
            judges.add(() -> between(helper, boss, "seconds", Result::seconds, 30, 150));
            judges.add(() -> between(helper, boss, HEALTH_BARS, Result::healthBars, 0.3, 8));
        }
        List<ServerPlayer> crawlers = Stream.generate(() -> MockCrawlers.join(helper)).limit(card.waiting.size()).toList();
        Crawls.apocalypse(helper.getLevel().getServer());
        for (int i = 0; i < crawlers.size(); i++) {
            ServerPlayer crawler = crawlers.get(i);
            Crawls.visitFloor(crawler, last.floor());
            CALLING_AND_IMPROVEMENT.forEach(name -> Crawls.call(crawler, name));
            SparringBout.Ring ring = SparringBout.Ring.build(helper, crawler.level(), crawler,
                    new BlockPos(crawler.blockPosition().getX() + (i + 1) * APART, ABOVE_THE_FLOOR, crawler.blockPosition().getZ()));
            card.rings.put(ring, card.waiting.poll());
            card.rings.get(ring).enter(ring);
            MockCrawlers.arrive(crawler);
        }
        helper.onEachTick(() -> crawlers.forEach(full::train));
        card.fight(() -> judges.forEach(Runnable::run));
    }

    @CrawlGameTest(ownCrawl = true, maxTicks = MAX_TICKS)
    static void aRoomOfFloorOneDoesNotBringTheWholeFloor(GameTestHelper helper) {
        Card card = new Card(helper);
        FloorSpec spec = FloorSpec.forFloor(1).orElseThrow();
        List<Cell> rooms = Crawls.layout(helper.getLevel().getServer(), spec).cells().stream()
                .filter(cell -> cell.area() > 0 && cell.template().role() == FloorTemplate.Role.ROOM
                        && cell.template().stairwellMarker().isEmpty() && !BossAdapter.bossCells(1).contains(cell.pos())).toList();
        List<ServerPlayer> crawlers = new ArrayList<>(List.of(MockCrawlers.join(helper)));
        Crawls.apocalypse(helper.getLevel().getServer());
        Stream.generate(() -> MockCrawlers.join(helper)).limit(11).forEach(crawlers::add);
        for (int i = 0; i < crawlers.size(); i++) {
            CellPos cell = rooms.get(i * 5 % rooms.size()).pos();
            SparringBout bout = new SparringBout(SparringGear.arriving(spec), List.of(), CAREFUL);
            SparringBout.Ring ring = new SparringBout.Ring(helper, crawlers.get(i).level(), crawlers.get(i),
                    new BlockPos(cell.originX(), FloorLayout.FLOOR_Y, cell.originZ()));
            card.rings.put(ring, bout);
            card.matches.add(new Match("arriving in the room at " + ring.corner().toShortString(), List.of(bout)));
            bout.enter(ring);
        }
        card.fight(() -> {
            double lost = card.matches.stream().mapToDouble(match -> match.mean(Result::healthBars)).average().orElseThrow();
            helper.assertTrue(lost > 0.1 && lost < 2.5, "a real room costs " + lost + " health bars");
            card.rings.values().forEach(bout -> helper.assertTrue(bout.mostAtOnce() <= 8, bout.mostAtOnce() + " monsters at once"));
        });
    }
}
