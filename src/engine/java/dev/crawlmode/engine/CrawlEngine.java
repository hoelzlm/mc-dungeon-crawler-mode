package dev.crawlmode.engine;

import dev.crawlmode.engine.aids.Area;
import dev.crawlmode.engine.aids.Compass;
import dev.crawlmode.engine.aids.StairwellAids;
import dev.crawlmode.engine.arms.Rescues;
import dev.crawlmode.engine.arms.SetPower;
import dev.crawlmode.engine.arrival.Arrivals;
import dev.crawlmode.engine.audience.Audience;
import dev.crawlmode.engine.audience.AudienceRules;
import dev.crawlmode.engine.audience.AudienceView;
import dev.crawlmode.engine.audience.Stage;
import dev.crawlmode.engine.boss.BossMoment;
import dev.crawlmode.engine.boss.Bosses;
import dev.crawlmode.engine.calling.CallingRules;
import dev.crawlmode.engine.calling.Callings;
import dev.crawlmode.engine.calling.Passive;
import dev.crawlmode.engine.calling.Punch;
import dev.crawlmode.engine.ending.Endings;
import dev.crawlmode.engine.ending.Scene;
import dev.crawlmode.engine.ending.Show;
import dev.crawlmode.engine.feat.Credits;
import dev.crawlmode.engine.feat.FeatLog;
import dev.crawlmode.engine.floorgen.CellPos;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.handbook.HandbookPage;
import dev.crawlmode.engine.magic.Circumstances;
import dev.crawlmode.engine.magic.Donation;
import dev.crawlmode.engine.magic.SpellRules;
import dev.crawlmode.engine.magic.Spellcasting;
import dev.crawlmode.engine.map.DotKind;
import dev.crawlmode.engine.map.FloorMap;
import dev.crawlmode.engine.map.FloorMapConfig;
import dev.crawlmode.engine.map.MapCell;
import dev.crawlmode.engine.map.MapDot;
import dev.crawlmode.engine.map.MapRect;
import dev.crawlmode.engine.map.MapSpan;
import dev.crawlmode.engine.map.MapTile;
import dev.crawlmode.engine.map.Sighting;
import dev.crawlmode.engine.npc.NpcService;
import dev.crawlmode.engine.npc.Situation;
import dev.crawlmode.engine.party.Parties;
import dev.crawlmode.engine.party.Party;
import dev.crawlmode.engine.party.PartyBoard;
import dev.crawlmode.engine.party.PartyView;
import dev.crawlmode.engine.party.Purse;
import dev.crawlmode.engine.pet.PetRules;
import dev.crawlmode.engine.pet.PetState;
import dev.crawlmode.engine.pet.Pets;
import dev.crawlmode.engine.progression.Bonus;
import dev.crawlmode.engine.progression.CharacterSheet;
import dev.crawlmode.engine.progression.Progression;
import dev.crawlmode.engine.progression.ProgressionRules;
import dev.crawlmode.engine.ranking.Ranking;
import dev.crawlmode.engine.ranking.Ranks;
import dev.crawlmode.engine.save.Saved;
import dev.crawlmode.engine.scale.CrawlSize;
import dev.crawlmode.engine.settings.Difficulty;
import dev.crawlmode.engine.stairwell.StairwellSign;
import dev.crawlmode.engine.unboxing.Unboxings;
import dev.crawlmode.engine.vermin.Encounters;
import dev.crawlmode.engine.vermin.VerminAmount;
import dev.crawlmode.engine.vermin.VerminKinds;
import dev.crawlmode.engine.visit.Visits;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class CrawlEngine implements Saved<CrawlEngine.Snapshot> {
    private enum Phase { WAITING, RUNNING, OVER }

    public record Snapshot(Phase phase, long startedAt, boolean finalWarningGiven, FloorTimer.Snapshot floorTimer, int timerFloor,
            boolean windowAnnounced, Set<UUID> eliminated, Set<UUID> winners, Map<UUID, Integer> floorOf,
            Map<UUID, DoorPos> safeRoomOrigin, Set<UUID> safeRoomsCreated, Map<UUID, Long> buffetServedAt, Set<UUID> toldBoxRule,
            Set<UUID> haveHandbook, Map<UUID, FloorMap.Snapshot> floorMaps, Unboxings.Snapshot unboxings,
            SillyTriggers.Tally.Snapshot tally, Achievements.Snapshot achievements, Rescues.Snapshot rescues,
            Progression.Snapshot progression, Spellcasting.Snapshot spellcasting, Callings.Snapshot callings,
            Audience.Snapshot audience, FeatLog.Snapshot feats, NpcService.Snapshot npcs, Pets.Snapshot pets,
            Parties.Snapshot parties, Arrivals.Snapshot arrivals, Visits.Snapshot visits, CrawlSize.Snapshot size,
            Ranking.Snapshot ranking) {
        public Snapshot {
            eliminated = Set.copyOf(eliminated);
            winners = Set.copyOf(winners);
            floorOf = Map.copyOf(floorOf);
            safeRoomOrigin = Map.copyOf(safeRoomOrigin);
            safeRoomsCreated = Set.copyOf(safeRoomsCreated);
            buffetServedAt = Map.copyOf(buffetServedAt);
            toldBoxRule = Set.copyOf(toldBoxRule);
            haveHandbook = Set.copyOf(haveHandbook);
            floorMaps = Map.copyOf(floorMaps);
        }
    }

    private static final int STANDINGS_EVERY_TICKS = 100;
    private static final int CONFIRM_THE_END_SECONDS = 10;

    private final Clock clock;
    private final CrawlConfig config;
    private final HostLineSource host;
    private final EliminationConfig elimination;
    private final Set<UUID> eliminated = new LinkedHashSet<>();
    private long startedAt;
    private final Set<UUID> crawlers = new LinkedHashSet<>();
    private final LootTables loot;
    private final IntUnaryOperator lootPick;
    private final Unboxings unboxings = new Unboxings();
    private Endings endings;
    private final Parties parties;
    private final Set<UUID> awayFromTheirPlace = new LinkedHashSet<>();
    private final Set<UUID> placeKept = new LinkedHashSet<>();
    private final Arrivals arrivals = new Arrivals(new ArrivingParties());
    private final Set<UUID> guests = new LinkedHashSet<>();
    private final CrawlSize size = new CrawlSize();
    private final Ranking ranking = new Ranking(new RankedCrawl());
    private final Map<Integer, Double> abundance = new HashMap<>();
    private Phase phase = Phase.WAITING;
    private boolean finalWarningGiven;
    private FloorTimer floorTimer;
    private int timerFloor = 1;
    private boolean windowAnnounced;
    private final Set<UUID> onLanding = new LinkedHashSet<>();
    private final Set<UUID> seeTheTimer = new LinkedHashSet<>();
    private final Set<UUID> winners = new LinkedHashSet<>();
    private final Map<UUID, Integer> floorOf = new HashMap<>();
    private final Map<UUID, DoorPos> safeRoomOrigin = new HashMap<>();
    private final Set<UUID> safeRoomsCreated = new LinkedHashSet<>();
    private final Set<UUID> toldBoxRule = new LinkedHashSet<>();
    private final Map<UUID, Long> buffetServedAt = new HashMap<>();
    private final SafeRoomRules safeRoomRules;
    private final Visits visits = new Visits(new Visits.Crawl() {
        @Override
        public List<UUID> online() {
            return List.copyOf(crawlers);
        }

        @Override
        public boolean mates(UUID one, UUID other) {
            return parties.mates(one, other);
        }

        @Override
        public Optional<DoorPos> enteredThrough(UUID crawler) {
            return Optional.ofNullable(safeRoomOrigin.get(crawler));
        }
    });
    private final Map<UUID, FloorMap> floorMaps = new HashMap<>();
    private final Map<UUID, Set<UUID>> inStep = new HashMap<>();
    private final Map<UUID, MapCell> standing = new HashMap<>();
    private final Map<Integer, List<MapCell>> safeRoomDoorCells = new HashMap<>();
    private final Map<Integer, Map<CellPos, MapTile>> mapTiles = new HashMap<>();
    private final Map<Integer, List<MapCell>> bossPlaces = new HashMap<>();
    private Rescues rescues;
    private FloorMapConfig floorMapConfig = FloorMapConfig.DEFAULT;
    private Progression progression;
    private NpcService npcs;
    private Pets pets;
    private Spellcasting spellcasting;
    private Audience audience;
    private Callings callings;
    private FeatLog feats;
    private List<HandbookPage> handbook = List.of();
    private final Set<UUID> haveHandbook = new LinkedHashSet<>();
    private Difficulty difficulty = Difficulty.NORMAL;
    private Encounters vermin;
    private boolean lostACrawl;
    private Long endAskedAt;
    private final Set<UUID> toldOfTheLoss = new LinkedHashSet<>();

    public CrawlEngine(Clock clock, CrawlConfig config) {
        this(clock, config, HostLineSource.SILENT);
    }

    public CrawlEngine(Clock clock, CrawlConfig config, HostLineSource host) {
        this(clock, config, host, null, bound -> 0);
    }

    public CrawlEngine(Clock clock, CrawlConfig config, HostLineSource host, EliminationConfig elimination) {
        this(clock, config, host, null, bound -> 0, elimination);
    }

    public CrawlEngine(
            Clock clock, CrawlConfig config, HostLineSource host, LootTables loot, IntUnaryOperator lootPick) {
        this(clock, config, host, loot, lootPick, EliminationConfig.DEFAULT);
    }

    public CrawlEngine(Clock clock, CrawlConfig config, HostLineSource host, SafeRoomRules safeRoomRules) {
        this(clock, config, host, null, bound -> 0, EliminationConfig.DEFAULT, safeRoomRules);
    }

    public CrawlEngine(
            Clock clock, CrawlConfig config, HostLineSource host, LootTables loot, IntUnaryOperator lootPick,
            EliminationConfig elimination) {
        this(clock, config, host, loot, lootPick, elimination, SafeRoomRules.NONE);
    }

    public CrawlEngine(
            Clock clock, CrawlConfig config, HostLineSource host, LootTables loot, IntUnaryOperator lootPick,
            EliminationConfig elimination, SafeRoomRules safeRoomRules) {
        this.safeRoomRules = safeRoomRules;
        this.loot = loot;
        this.lootPick = lootPick;
        this.elimination = elimination;
        this.clock = clock;
        this.config = config;
        this.host = host;
        this.startedAt = clock.nowTicks();
        this.floorTimer = new FloorTimer(config.floorTimerTicks());
        this.parties = new Parties(clock, host, new PartyGround());
    }

    public Optional<Party> partyOf(UUID crawler) {
        return parties.of(crawler);
    }

    public boolean areMates(UUID one, UUID other) {
        return parties.mates(one, other);
    }

    public List<Party> parties() {
        return parties.all();
    }

    public int monstersPerRoom() {
        return size.monstersPerRoom();
    }

    public Ranks ranks(UUID crawler) {
        noteStandings();
        return ranking.ranks(crawler);
    }

    public PartyBoard partyBoard(UUID crawler) {
        return parties.board(crawler);
    }

    public PartyView partyView(UUID crawler) {
        return parties.view(crawler);
    }

    public List<UUID> matesOnFloor(UUID crawler) {
        int floor = floorOf.getOrDefault(crawler, 0);
        return parties.of(crawler).map(party -> party.members().stream()
                .filter(mate -> mate.equals(crawler) || floor > 0 && crawlers.contains(mate) && !eliminated.contains(mate)
                        && floorOf.getOrDefault(mate, 0) == floor)
                .toList()).orElse(List.of(crawler));
    }

    public int arrivalSlotOf(UUID crawler) {
        return arrivals.slotOf(crawler);
    }

    public int arrivalPlaceOf(UUID crawler) {
        return parties.of(crawler).map(party -> party.members().indexOf(crawler)).orElse(0);
    }

    public Set<Integer> arrivalSlotsTaken() {
        return arrivals.taken();
    }

    private final class ArrivingParties implements Arrivals.Crawl {
        @Override
        public List<Party> parties() {
            return parties.all();
        }

        @Override
        public Optional<Party> partyOf(UUID crawler) {
            return parties.of(crawler);
        }

        @Override
        public boolean isOut(UUID crawler) {
            return eliminated.contains(crawler) || winners.contains(crawler);
        }
    }

    private final class RankedCrawl implements Ranking.Crawl {
        @Override
        public List<Party> parties() {
            return parties.all();
        }

        @Override
        public String nameOf(UUID crawler) {
            return parties.nameOf(crawler);
        }

        @Override
        public boolean isOut(UUID crawler) {
            return eliminated.contains(crawler);
        }
    }

    private final class PartyGround implements Parties.Crawl {
        @Override
        public Set<UUID> online() {
            return crawlers;
        }

        @Override
        public boolean singlePlayer() {
            return elimination.singlePlayer();
        }

        @Override
        public boolean begun() {
            return phase != Phase.WAITING;
        }

        @Override
        public boolean fallen(UUID crawler) {
            return eliminated.contains(crawler);
        }

        @Override
        public int floor(UUID crawler) {
            return floorOf.getOrDefault(crawler, 0);
        }
    }

    private Optional<Progression> progression() {
        return Optional.ofNullable(progression);
    }

    private Optional<NpcService> npcs() {
        return Optional.ofNullable(npcs);
    }

    private Optional<Pets> pets() {
        return Optional.ofNullable(pets);
    }

    private Optional<Spellcasting> spellcasting() {
        return Optional.ofNullable(spellcasting);
    }

    private Optional<Audience> audience() {
        return Optional.ofNullable(audience);
    }

    private Optional<Callings> callings() {
        return Optional.ofNullable(callings);
    }

    private Optional<FeatLog> feats() {
        return Optional.ofNullable(feats);
    }

    private Optional<Encounters> vermin() {
        return Optional.ofNullable(vermin);
    }

    public List<Effect> handle(Event event) {
        callings().ifPresent(c -> c.film(event));
        return withUpdates(respond(event));
    }

    private List<Effect> withUpdates(List<Effect> effects) {
        callings().ifPresent(c -> c.film(effects));
        List<Effect> all = new ArrayList<>(updated(effects));
        List<Effect> rewards = rewardsFor(all);
        while (!rewards.isEmpty()) {
            all.addAll(rewards);
            rewards = rewardsFor(rewards);
        }
        List<Effect> answered = all.stream().filter(e -> e instanceof Effect.CastSpell || e instanceof Effect.BeginAnew).toList();
        all.removeAll(answered);
        all.addAll(answered);
        return all;
    }

    private List<Effect> rewardsFor(List<Effect> effects) {
        List<Effect> rewards = feats().stream().flatMap(log -> log.seenIn(effects).stream())
                .flatMap(reached -> reward(reached).stream()).toList();
        return rewards.isEmpty() ? rewards : updated(rewards);
    }

    private List<Effect> updated(List<Effect> effects) {
        List<Effect> all = new ArrayList<>(effects);
        List<UUID> pulled = effects.stream().flatMap(effect -> effect instanceof Effect.PullToFloor pull ? Stream.of(pull.crawler()) : Stream.empty()).toList();
        if (!pulled.isEmpty()) {
            arrivals.arrive(pulled);
        }
        callings().ifPresent(c -> all.addAll(c.updates()));
        spellcasting().ifPresent(s -> all.addAll(s.updates(host, clock.nowTicks())));
        progression().ifPresent(p -> all.addAll(p.updates(host)));
        pets().ifPresent(p -> {
            for (Effect effect : effects) {
                if (effect instanceof Effect.PullToFloor pull) {
                    p.showAgain(pull.crawler());
                }
            }
            all.addAll(p.updates(crawlers, this::levelOf));
        });
        audience().ifPresent(a -> all.addAll(a.updates(host, List.copyOf(all))));
        all.addAll(parties.updates());
        return all;
    }

    private List<Effect> respond(Event event) {
        return switch (event) {
            case Event.CrawlerLeft left -> {
                floorTimer.advance(clock.nowTicks(), !crawlers.isEmpty());
                if (phase == Phase.RUNNING && plays(left.crawler()) && !isInSafeRoom(left.crawler())) {
                    awayFromTheirPlace.add(left.crawler());
                }
                crawlers.remove(left.crawler());
                parties.left(left.crawler());
                guests.remove(left.crawler());
                onLanding.remove(left.crawler());
                seeTheTimer.remove(left.crawler());
                inStep.remove(left.crawler());
                standing.remove(left.crawler());
                endings().ifPresent(e -> e.forget(left.crawler()));
                vermin().ifPresent(v -> v.forget(left.crawler()));
                callings().ifPresent(c -> c.left(left.crawler()));
                List<Effect> effects = new ArrayList<>(unboxings.finish(left.crawler()));
                effects.addAll(leaveShop(left.crawler()));
                yield effects;
            }
            case Event.CrawlerJoined joined -> {
                floorTimer.advance(clock.nowTicks(), !crawlers.isEmpty());
                crawlers.add(joined.crawler());
                parties.showAgain(joined.crawler());
                progression().ifPresent(p -> p.showAgain(joined.crawler()));
                spellcasting().ifPresent(s -> s.showAgain(joined.crawler()));
                audience().ifPresent(a -> a.showAgain(joined.crawler()));
                callings().ifPresent(c -> c.joined(joined.crawler()));
                if (winners.contains(joined.crawler())) {
                    yield offerAnotherCrawl(joined.crawler(), "encore");
                }
                if (eliminated.contains(joined.crawler())) {
                    List<Effect> effects = new ArrayList<>(List.of(new Effect.Spectate(joined.crawler())));
                    effects.addAll(offerAnotherCrawl(joined.crawler(), "game-over"));
                    yield effects;
                }
                yield switch (phase) {
                    case WAITING -> {
                        List<Effect> effects = new ArrayList<>(lostACrawl ? tellOfTheLoss(joined.crawler()) : List.of());
                        effects.addAll(said("apocalypse-start", joined.crawler()));
                        if (parties.of(joined.crawler()).isEmpty()) {
                            effects.add(new Effect.HintAtParties(joined.crawler()));
                        }
                        yield effects;
                    }
                    case RUNNING -> isKnown(joined.crawler()) ? arrive(joined.crawler()) : takeIn(joined.crawler());
                    case OVER -> hasFallen(joined.crawler()) ? fall(joined.crawler()) : said("crawl-over", joined.crawler());
                };
            }
            case Event.CrawlerNamed named -> {
                parties.named(named.crawler(), named.name());
                yield List.of();
            }
            case Event.CrawlerIsGuest guest -> {
                guests.add(guest.crawler());
                yield List.of();
            }
            case Event.PartyOrdered ordered -> parties.order(ordered.crawler(), ordered.order());
            case Event.PlaceKept kept -> {
                if (awayFromTheirPlace.contains(kept.crawler()) && floorOf.getOrDefault(kept.crawler(), 0) == kept.floor()) {
                    placeKept.add(kept.crawler());
                }
                yield List.of();
            }
            case Event.CrawlerFoundOnFloor found -> {
                if (isKnown(found.crawler())) {
                    yield List.of();
                }
                List<Effect> effects = new ArrayList<>(List.of(new Effect.RestoreWorld(found.crawler())));
                effects.addAll(tellOfTheLoss(found.crawler()));
                yield effects;
            }
            case Event.CrawlerRespawnedOutside respawned ->
                    plays(respawned.crawler()) ? takeBack(respawned.crawler()) : List.of();
            case Event.ApocalypseCommanded ignored -> switch (phase) {
                case WAITING -> apocalypse();
                case RUNNING -> List.of(new Effect.ApocalypseRefused());
                case OVER -> beginAnew();
            };
            case Event.ApocalypseCalled ignored -> call();
            case Event.EndCommanded ignored -> endOnConfirmation();
            case Event.CrawlerDied died -> died(died.crawler());
            case Event.FreshCrawlChosen chosen -> freshCrawl(chosen.crawler());
            case Event.LeaveChosen chosen -> canChoose(chosen.crawler())
                    ? List.of(new Effect.Leave(chosen.crawler())) : List.of();
            case Event.SafeRoomDoorUsed used -> useSafeRoomDoor(used.crawler(), used.door());
            case Event.SafeRoomChosen chosen -> chooseSafeRoom(chosen);
            case Event.SafeRoomExited exited -> leaveSafeRoom(exited.crawler());
            case Event.BuffetUsed used -> useBuffet(used.crawler());
            case Event.SafeRoomDoorsPlanned planned -> {
                safeRoomDoorCells.put(planned.floor(),
                        planned.doors().stream().map(d -> new MapCell(d.x(), d.z())).toList());
                yield List.of();
            }
            case Event.FloorSurveyed surveyed -> {
                mapTiles.put(surveyed.floor(),
                        surveyed.tiles().stream().collect(Collectors.toMap(MapTile::pos, Function.identity())));
                yield List.of();
            }
            case Event.BossesLocated located -> {
                bossPlaces.put(located.floor(), List.copyOf(located.places()));
                yield List.of();
            }
            case Event.CrawlerMoved moved -> reveal(moved);
            case Event.EntitiesScanned scanned -> showDots(scanned);
            case Event.StairwellAidUsed used -> paintAid(used, true);
            case Event.BossKilled killed -> {
                audience().ifPresent(a -> a.bossKilled(killed.crawler()));
                List<Effect> effects = new ArrayList<>();
                for (UUID sharer : sharers(killed.crawler(), killed.near())) {
                    progression().ifPresent(p -> p.bossKilled(sharer, killed.tier(), currentFloor(sharer)));
                    effects.addAll(revealBossArea(sharer, killed));
                    effects.addAll(feat(sharer, log -> log.bossKilled(sharer)));
                    ranking.tookABoss(sharer);
                }
                effects.addAll(tellRivals(killed.crawler(), "rival.boss", 0));
                yield effects;
            }
            case Event.BossStaged staged -> staged.crawlers().stream().filter(this::plays)
                    .flatMap(crawler -> staged(staged, crawler).stream()).toList();
            case Event.StairwellRevealed revealed -> revealed.crawlers().entrySet().stream().filter(entry -> plays(entry.getKey()))
                    .flatMap(entry -> pointToStairwell(entry.getKey(), entry.getValue(), revealed).stream()).toList();
            case Event.LootBoxGranted granted -> sharers(granted.crawler(), granted.near()).stream()
                    .filter(sharer -> !eliminated.contains(sharer))
                    .flatMap(sharer -> giveLootBox(new Event.LootBoxGranted(sharer, granted.tier(), granted.source())).stream())
                    .toList();
            case Event.LootBoxOpened opened -> openLootBox(opened);
            case Event.TrophyWon won -> eliminated.contains(won.crawler()) ? List.of() : handOverTrophy(won);
            case Event.StairwellUsed used -> descend(used.crawler());
            case Event.LandingsScanned scanned -> scanLandings(scanned.standing());
            case Event.FloorSkipped skipped -> skipFloor(skipped);
            case Event.FloorChosen chosen -> moveToFloor(chosen);
            case Event.FloorStocked stocked -> {
                abundance.put(stocked.floor(), stocked.abundance());
                yield List.of();
            }
            case Event.MobKilled killed -> {
                List<UUID> sharing = sharers(killed.crawler(), killed.near());
                for (UUID sharer : sharing) {
                    double worth = size.killWorth(eliminated, sharing.size(),
                            abundance.getOrDefault(currentFloor(sharer), 1.0));
                    progression().ifPresent(p -> p.mobKilled(sharer, killed.rank(), currentFloor(sharer), worth));
                }
                yield unlock(killed.crawler(), Triggers.killOf(killed.rank()));
            }
            case Event.VerminLookedFor looked -> {
                if (!plays(looked.crawler()) || eliminated.contains(looked.crawler())) {
                    yield List.of();
                }
                if (isChoosingCalling(looked.crawler())) {
                    vermin().ifPresent(v -> v.disturbed(looked.crawler()));
                    yield List.of();
                }
                yield vermin().flatMap(v -> v.look(looked.crawler(), currentFloor(looked.crawler()), looked.seen()))
                        .<List<Effect>>map(pack -> List.of(new Effect.ReleaseVermin(looked.crawler(), pack))).orElse(List.of());
            }
            case Event.VerminReleased released -> {
                vermin().ifPresent(v -> v.released(released.crawler(), released.number()));
                yield List.of();
            }
            case Event.VerminKilled killed -> {
                List<UUID> sharing = sharers(killed.crawler(), killed.near());
                for (UUID sharer : sharing) {
                    progression().ifPresent(p -> p.verminKilled(sharer, currentFloor(sharer), 1 / Encounters.crowd(sharing.size())));
                    vermin().ifPresent(v -> v.disturbed(sharer));
                }
                yield callings().map(c -> c.killed(killed.crawler(), killed.style())).orElse(List.of());
            }
            case Event.StatPointsSpent spent -> {
                progression().ifPresent(p -> p.spendPoints(spent.crawler(), spent.stat(), spent.points()));
                yield List.of();
            }
            case Event.SpellTomeRead read -> spellcasting().map(s -> s.readTome(read.crawler(), read.spell())).orElse(List.of());
            case Event.SpellCastAsked asked -> spellcasting()
                    .map(s -> s.cast(asked.crawler(), circumstancesOf(asked), clock.nowTicks())).orElse(List.of());
            case Event.SpellsCycled cycled -> {
                spellcasting().ifPresent(s -> s.cycle(cycled.crawler(), cycled.steps()));
                yield List.of();
            }
            case Event.SpellChosen chosen -> {
                spellcasting().ifPresent(s -> s.choose(chosen.crawler(), chosen.spell()));
                yield List.of();
            }
            case Event.SpellResolved resolved -> spellcasting()
                    .map(s -> s.resolve(resolved.crawler(), resolved.spell(), resolved.tookHold())).orElse(List.of());
            case Event.ManaRestored restored -> {
                progression().ifPresent(p -> p.restoreMana(restored.crawler(), restored.amount()));
                yield List.of();
            }
            case Event.KillSeen seen -> {
                watch(a -> a.killed(seen.crawler(), seen.style(), seen.healthShare()));
                List<Effect> effects = new ArrayList<>(feat(seen.crawler(), log -> log.killed(seen.crawler(), seen.style())));
                callings().ifPresent(c -> effects.addAll(c.killed(seen.crawler(), seen.style())));
                yield effects;
            }
            case Event.Filmed ignored -> List.of();
            case Event.CallingGranted granted -> callings()
                    .map(c -> c.grant(granted.crawler(), granted.calling(), host)).orElse(List.of());
            case Event.CallingChosen chosen -> callings()
                    .map(c -> c.choose(chosen.crawler(), chosen.calling(), host)).orElse(List.of());
            case Event.KilledWith with -> {
                watch(a -> a.killedWith(with.crawler(), with.weapon()));
                yield feat(with.crawler(), log -> log.killedWith(with.crawler(), with.weapon()));
            }
            case Event.CrawlerHurt hurt -> {
                vermin().ifPresent(v -> v.disturbed(hurt.crawler()));
                watch(a -> a.hurt(hurt.crawler(), hurt.healthShare(), hurt.byOwnBlast()));
                yield feat(hurt.crawler(), log -> log.hurt(hurt.crawler(), hurt.healthShare(), hurt.byOwnBlast()));
            }
            case Event.SponsorCrateDropped dropped -> watch(a -> a.crateDropped(dropped.crawler(), dropped.crate()));
            case Event.SponsorCrateOpened opened -> openSponsorCrate(opened.crawler(), opened.crate());
            case Event.Triggered triggered -> sharers(triggered.crawler(), triggered.near()).stream()
                    .flatMap(sharer -> unlock(sharer, triggered.trigger()).stream()).toList();
            case Event.CrawlerArrived arrived -> {
                pets().ifPresent(p -> p.showAgain(arrived.crawler()));
                yield giveHandbook(arrived.crawler());
            }
            case Event.HandbookOpened opened -> List.of(new Effect.ShowHandbook(opened.crawler(), handbook));
            case Event.MonsterLooted looted -> dropCoins(looted);
            case Event.NpcTalkedTo talked -> npcs().filter(n -> plays(talked.crawler()))
                    .map(n -> n.talk(talked.crawler(), talked.npc(), situationOf(talked), discount(talked.crawler())))
                    .orElse(List.of());
            case Event.OfferChosen chosen -> npcs().filter(n -> plays(chosen.crawler()))
                    .map(n -> n.trading().buy(chosen.crawler(), chosen.offer(), chosen.coins(), chosen.nearby(),
                            currentFloor(chosen.crawler()), discount(chosen.crawler())))
                    .orElse(List.of());
            case Event.ShopLeft left -> leaveShop(left.crawler());
            case Event.PetEggUsed used -> {
                if (!plays(used.crawler())) {
                    yield said("pet.not-yet", used.crawler());
                }
                pets().ifPresent(p -> p.hatch(used.crawler(), host));
                yield List.of();
            }
            case Event.PetDowned downed -> {
                pets().ifPresent(p -> p.downed(downed.crawler(), clock.nowTicks(), host));
                yield List.of();
            }
            case Event.Counted counted -> plays(counted.crawler())
                    ? tally.count(counted.crawler(), counted.kind()).stream()
                            .flatMap(trigger -> unlock(counted.crawler(), trigger).stream()).toList()
                    : List.of();
        };
    }

    private List<Effect> takeIn(UUID latecomer) {
        int floor = floorTimer.windowOpen() ? timerFloor + 1 : timerFloor;
        if (floor > FloorSpec.last().floor()) {
            return said("crawl-closing", latecomer);
        }
        floorOf.put(latecomer, floor);
        List<Effect> effects = new ArrayList<>(parties.latecomer(latecomer));
        effects.addAll(arrive(latecomer));
        return effects;
    }

    private List<Effect> arrive(UUID crawler) {
        awayFromTheirPlace.remove(crawler);
        boolean stays = placeKept.remove(crawler);
        if (hasFallen(crawler)) {
            return fall(crawler);
        }
        if (visits.isUnwelcome(crawler)) {
            pets().ifPresent(p -> p.showAgain(crawler));
            return showOut(crawler);
        }
        if (isInSafeRoom(crawler)) {
            return stayInSafeRoom(crawler);
        }
        int floor = currentFloor(crawler);
        begin(crawler, floor);
        List<Effect> effects = new ArrayList<>();
        if (stays) {
            pets().ifPresent(p -> p.showAgain(crawler));
        } else {
            effects.add(new Effect.PullToFloor(crawler, floor));
        }
        effects.addAll(resendMap(crawler));
        callings().ifPresent(c -> effects.addAll(c.arrive(crawler, floor, host)));
        return effects;
    }

    private List<Effect> takeBack(UUID crawler) {
        return isInSafeRoom(crawler) ? stayInSafeRoom(crawler)
                : List.of(new Effect.PullToFloor(crawler, currentFloor(crawler)));
    }

    private void begin(UUID crawler, int floor) {
        floorOf.put(crawler, floor);
        progression().ifPresent(p -> p.begin(crawler));
        spellcasting().ifPresent(s -> s.begin(crawler));
        audience().ifPresent(a -> a.begin(crawler));
        callings().ifPresent(c -> c.begin(crawler));
    }

    private boolean hasFallen(UUID crawler) {
        return currentFloor(crawler) < timerFloor;
    }

    private List<Effect> fall(UUID crawler) {
        List<Effect> effects = new ArrayList<>();
        effects.add(new Effect.Collapse(crawler, currentFloor(crawler)));
        effects.addAll(eliminate(crawler));
        return effects;
    }

    private boolean isKnown(UUID crawler) {
        return floorOf.containsKey(crawler) || eliminated.contains(crawler) || winners.contains(crawler);
    }

    private void endIfNobodyIsLeft() {
        if (stillInside() == 0) {
            phase = Phase.OVER;
            floorTimer.reset();
        }
    }

    public CrawlEngine withEndings() {
        this.endings = new Endings();
        return this;
    }

    public CrawlEngine withHandbook(List<HandbookPage> pages) {
        this.handbook = List.copyOf(pages);
        return this;
    }

    private List<Effect> giveHandbook(UUID crawler) {
        return !handbook.isEmpty() && floorOf.containsKey(crawler) && haveHandbook.add(crawler)
                ? List.of(new Effect.GiveHandbook(crawler)) : List.of();
    }

    public CrawlEngine withDifficulty(Difficulty difficulty) {
        this.difficulty = difficulty;
        return this;
    }

    public Difficulty difficulty() {
        return difficulty;
    }

    public CrawlEngine withVermin(VerminAmount amount, VerminKinds kinds) {
        this.vermin = new Encounters(clock, amount, kinds, lootPick);
        return this;
    }

    public CrawlEngine withFeats(FeatLog log) {
        this.feats = log;
        return this;
    }

    public CrawlEngine withNpcs(NpcService service) {
        this.npcs = service;
        return this;
    }

    public CrawlEngine withPets(PetRules rules) {
        this.pets = new Pets(rules);
        return this;
    }

    public Optional<PetState> pet(UUID crawler) {
        return pets().flatMap(p -> p.of(crawler, levelOf(crawler)));
    }

    private boolean plays(UUID crawler) {
        return phase == Phase.RUNNING && crawlers.contains(crawler) && floorOf.containsKey(crawler) && !winners.contains(crawler);
    }

    private int levelOf(UUID crawler) {
        return characterSheet(crawler).map(CharacterSheet::level).orElse(1);
    }

    private double discount(UUID crawler) {
        return progression().map(p -> p.bonus(crawler, Bonus.PRICE_DISCOUNT)).orElse(0.0);
    }

    private Situation situationOf(Event.NpcTalkedTo talked) {
        UUID crawler = talked.crawler();
        floorTimer.advance(clock.nowTicks(), !crawlers.isEmpty());
        int floor = currentFloor(crawler);
        Situation.Companion companion = pet(crawler)
                .map(pet -> pet.resting() ? Situation.Companion.RESTING : Situation.Companion.WELL)
                .orElse(Situation.Companion.NONE);
        return new Situation(floor, untilCollapseOf(floor), untilWindowOf(floor),
                characterSheet(crawler).map(CharacterSheet::unspentPoints).orElse(0), talked.belongings(), companion);
    }

    private List<Effect> dropCoins(Event.MonsterLooted looted) {
        if (!plays(looted.crawler())) {
            return List.of();
        }
        int times = looted.rank().equals(Bosses.RANK_KEY) ? 1 : looted.times();
        return npcs().map(n -> times * n.trading().rules().coins(looted.rank(), currentFloor(looted.crawler()), lootPick))
                .map(coins -> handOutCoins(looted, coins)).orElse(List.of());
    }

    private List<Effect> handOutCoins(Event.MonsterLooted looted, int coins) {
        List<UUID> sharers = sharers(looted.crawler(), looted.near());
        if (sharers.size() == 1) {
            return List.of(new Effect.DropCoins(looted.crawler(), looted.monster(), coins));
        }
        List<Integer> shares = Purse.shares(coins, sharers.size(), lootPick.applyAsInt(sharers.size()));
        return IntStream.range(0, sharers.size()).filter(i -> shares.get(i) > 0)
                .<Effect>mapToObj(i -> new Effect.GiveCoins(sharers.get(i), shares.get(i))).toList();
    }

    private void note(UUID crawler) {
        if (plays(crawler)) {
            ranking.reached(crawler, floorOf.get(crawler),
                    progression().flatMap(p -> p.sheet(crawler)).map(sheet -> sheet.level()).orElse(1),
                    audience().flatMap(a -> a.view(crawler)).map(view -> view.viewers()).orElse(0L));
        }
    }

    private void noteStandings() {
        crawlers.forEach(this::note);
    }

    private List<Effect> tellRivals(UUID subject, String topic, int floor) {
        List<UUID> hearers = crawlers.stream().filter(other -> !other.equals(subject) && !parties.mates(subject, other))
                .toList();
        if (hearers.isEmpty()) {
            return List.of();
        }
        return host.lineFor(topic).map(line -> {
            HostLine told = new HostLine(line.topic(),
                    line.text().replace("{name}", ranking.actOf(subject)).replace("{floor}", Integer.toString(floor)));
            return hearers.stream().filter(hearer -> ranking.mayTell(hearer, clock.nowTicks()))
                    .<Effect>map(hearer -> new Effect.HostSays(hearer, told)).toList();
        }).orElse(List.of());
    }

    private List<UUID> sharers(UUID crawler, Set<UUID> near) {
        if (near.isEmpty()) {
            return List.of(crawler);
        }
        return matesOnFloor(crawler).stream()
                .filter(mate -> mate.equals(crawler) || near.contains(mate) && plays(mate) && !isInSafeRoom(mate))
                .toList();
    }

    private List<Effect> endCompany(UUID crawler) {
        pets().ifPresent(p -> p.end(crawler));
        return npcs().map(n -> n.end(crawler)).orElse(List.of());
    }

    public CrawlEngine withProgression(ProgressionRules rules) {
        this.progression = new Progression(rules);
        return this;
    }

    public CrawlEngine withSpells(SpellRules rules) {
        this.spellcasting = new Spellcasting(rules, progression);
        return this;
    }

    public CrawlEngine withCallings(CallingRules rules) {
        this.callings = new Callings(rules, clock, lootPick, progression, spellcasting);
        return this;
    }

    public Optional<Passive> passive(UUID crawler) {
        return callings().flatMap(c -> c.passive(crawler));
    }

    public Optional<Punch> punch(UUID crawler) {
        return callings().flatMap(c -> c.punch(crawler));
    }

    public boolean isChoosingCalling(UUID crawler) {
        return callings().map(c -> c.isChoosing(crawler)).orElse(false);
    }

    private Circumstances circumstancesOf(Event.SpellCastAsked asked) {
        UUID crawler = asked.crawler();
        Donation donation = passive(crawler).orElse(null) instanceof Passive.Donor donor
                ? new Donation(donor.per(), asked.health() - donor.least(), donor.stronger(), donor.over()) : Donation.NONE;
        return new Circumstances(isInSafeRoom(crawler), isChoosingCalling(crawler),
                viewers(crawler), donation);
    }

    public long viewers(UUID crawler) {
        return audience().flatMap(a -> a.view(crawler)).map(AudienceView::viewers).orElse(0L);
    }

    public Map<String, Integer> spellCasts(UUID crawler) {
        return spellcasting().map(s -> s.casts(crawler)).orElse(Map.of());
    }

    public CrawlEngine withAudience(AudienceRules rules) {
        this.audience = new Audience(rules, clock, new Stage() {
            @Override
            public int floor(UUID crawler) {
                return currentFloor(crawler);
            }

            @Override
            public double growth(UUID crawler) {
                return progression().map(p -> p.bonus(crawler, Bonus.AUDIENCE_GROWTH)).orElse(0.0);
            }

            @Override
            public boolean canReceiveCrate(UUID crawler) {
                return floorOf.containsKey(crawler) && !isInSafeRoom(crawler);
            }

            @Override
            public boolean playsToAHouse(UUID crawler) {
                return canReceiveCrate(crawler) && FloorSpec.nearest(currentFloor(crawler)).house();
            }
        });
        return this;
    }

    private List<Effect> watch(Consumer<Audience> deed) {
        audience().ifPresent(deed);
        return List.of();
    }

    private List<Effect> openSponsorCrate(UUID crawler, UUID crate) {
        return audience().flatMap(a -> a.open(crawler, crate)).map(gift -> {
            List<Effect> effects = new ArrayList<>();
            effects.add(new Effect.OpenSponsorCrate(crawler, crate));
            effects.addAll(said(gift.sponsor().topic(), crawler));
            effects.addAll(giveLootBox(new Event.LootBoxGranted(crawler, boxFor(crawler, gift.tier()), LootSource.SPONSOR)));
            effects.add(new Effect.GrantLoot(crawler, gift.tier(), List.of(gift.sponsor().extra())));
            return effects;
        }).orElseGet(() -> List.of(new Effect.RefuseSponsorCrate(crawler)));
    }

    public Optional<CharacterSheet> characterSheet(UUID crawler) {
        return progression().flatMap(p -> p.sheet(crawler));
    }

    private int currentFloor(UUID crawler) {
        return floorOf.getOrDefault(crawler, timerFloor);
    }

    public CrawlEngine withFloorMap(FloorMapConfig floorMapConfig) {
        this.floorMapConfig = floorMapConfig;
        return this;
    }

    public CrawlEngine withRescue(SetPower.Rescue rescue) {
        this.rescues = new Rescues(rescue);
        return this;
    }

    public boolean rescue(UUID crawler, int piecesWorn) {
        boolean rescued = rescues != null && rescues.rescue(crawler, piecesWorn, clock.nowTicks());
        if (rescued) {
            callings().ifPresent(c -> c.filmRescue(crawler));
        }
        return rescued;
    }

    public Set<MapCell> revealedCells(UUID crawler) {
        FloorMap map = floorMaps.get(crawler);
        return map == null ? Set.of() : map.revealed();
    }

    private List<Effect> deleteMap(UUID crawler) {
        inStep.remove(crawler);
        standing.remove(crawler);
        return floorMaps.remove(crawler) == null ? List.of() : List.of(new Effect.HideFloorMap(crawler));
    }

    private List<Effect> resendMap(UUID crawler) {
        FloorMap map = floorMaps.get(crawler);
        if (map == null || safeRoomOrigin.containsKey(crawler)) {
            return List.of();
        }
        List<Effect> effects = new ArrayList<>();
        effects.add(new Effect.ShowFloorMap(crawler, map.floor(), map.spans()));
        List<MapTile> tiles = map.shownTiles(tilesOf(map.floor()));
        if (!tiles.isEmpty()) {
            effects.add(new Effect.ShowMapTerrain(crawler, map.floor(), tiles));
        }
        List<MapCell> doors = map.shownDoors();
        if (!doors.isEmpty()) {
            effects.add(new Effect.ShowMapDoors(crawler, map.floor(), doors));
        }
        for (Area area : map.painted()) {
            effects.add(new Effect.PaintMapArea(crawler, map.floor(), area));
        }
        map.forgetDots();
        return effects;
    }

    private Map<CellPos, MapTile> tilesOf(int floor) {
        return mapTiles.getOrDefault(floor, Map.of());
    }

    private List<Effect> showDots(Event.EntitiesScanned scanned) {
        UUID crawler = scanned.crawler();
        Integer floor = floorOf.get(crawler);
        FloorMap map = floorMaps.get(crawler);
        if (floor == null || map == null || map.floor() != floor || safeRoomOrigin.containsKey(crawler)) {
            return List.of();
        }
        long reach = (long) floorMapConfig.dotRadius() * floorMapConfig.dotRadius();
        List<MapDot> dots = new ArrayList<>();
        for (Sighting sighting : scanned.sightings()) {
            long dx = (long) sighting.x() - scanned.x();
            long dz = (long) sighting.z() - scanned.z();
            if (dx * dx + dz * dz <= reach && map.isRevealed(sighting.x(), sighting.z())) {
                dots.add(new MapDot(sighting.kind(), sighting.x(), sighting.z()));
            }
        }
        for (UUID mate : mappingMates(crawler)) {
            MapCell at = standing.get(mate);
            if (at != null) {
                dots.add(new MapDot(DotKind.MATE, at.x(), at.z()));
            }
        }
        for (MapCell boss : bossPlaces.getOrDefault(floor, List.of())) {
            if (map.isRevealed(boss.x(), boss.z())) {
                dots.add(new MapDot(DotKind.BOSS, boss.x(), boss.z()));
            }
        }
        return map.showDots(dots) ? List.of(new Effect.UpdateMapDots(crawler, floor, dots)) : List.of();
    }

    private boolean canMap(UUID crawler, Integer floor) {
        return floor != null && crawlers.contains(crawler) && !safeRoomOrigin.containsKey(crawler);
    }

    private List<Effect> reveal(Event.CrawlerMoved moved) {
        UUID crawler = moved.crawler();
        Integer floor = floorOf.get(crawler);
        if (!canMap(crawler, floor)) {
            inStep.remove(crawler);
            standing.remove(crawler);
            return List.of();
        }
        callings().ifPresent(c -> c.filmRoom(crawler, floor, CellPos.containing(moved.x(), moved.z())));
        standing.put(crawler, new MapCell(moved.x(), moved.z()));
        FloorMap map = mapFor(crawler, floor);
        List<Effect> effects = new ArrayList<>(catchUp(crawler, floor, map));
        List<MapSpan> spans = map.revealAround(moved.x(), moved.z(), floorMapConfig.revealRadius());
        effects.addAll(mapEffects(crawler, floor, map, spans));
        effects.addAll(passOn(crawler, floor, spans));
        return effects;
    }

    private List<Effect> catchUp(UUID crawler, int floor, FloorMap map) {
        Set<UUID> known = parties.of(crawler).map(party -> party.members().stream()
                .filter(mate -> !mate.equals(crawler) && floorMaps.containsKey(mate) && floorMaps.get(mate).floor() == floor)
                .collect(Collectors.toSet())).orElse(Set.of());
        Set<UUID> before = inStep.put(crawler, known);
        List<Effect> effects = new ArrayList<>();
        for (UUID mate : known) {
            if (before == null || !before.contains(mate)) {
                FloorMap theirs = floorMaps.get(mate);
                effects.addAll(mapEffects(crawler, floor, map, map.learnFrom(theirs)));
                effects.addAll(paintOn(crawler, floor, map, theirs.painted()));
            }
        }
        return effects;
    }

    private List<UUID> mappingMates(UUID crawler) {
        return matesOnFloor(crawler).stream()
                .filter(mate -> !mate.equals(crawler) && canMap(mate, floorOf.get(mate))).toList();
    }

    private List<Effect> passOn(UUID crawler, int floor, List<MapSpan> spans) {
        if (spans.isEmpty()) {
            return List.of();
        }
        List<Effect> effects = new ArrayList<>();
        for (UUID mate : mappingMates(crawler)) {
            FloorMap map = mapFor(mate, floor);
            effects.addAll(mapEffects(mate, floor, map, map.learn(spans)));
        }
        return effects;
    }

    private List<Effect> paintOn(UUID crawler, int floor, FloorMap map, List<Area> areas) {
        return map.unpainted(areas).stream().<Effect>map(area -> {
            map.paint(area);
            return new Effect.PaintMapArea(crawler, floor, area);
        }).toList();
    }

    private List<Effect> revealBossArea(UUID crawler, Event.BossKilled killed) {
        Integer floor = floorOf.get(crawler);
        if (!canMap(crawler, floor)) {
            return List.of();
        }
        FloorMap map = mapFor(crawler, floor);
        List<MapSpan> spans = new ArrayList<>(map.revealDisc(killed.x(), killed.z(), floorMapConfig.bossRevealRadius()));
        for (MapRect rect : killed.area()) {
            spans.addAll(map.revealRect(rect));
        }
        List<Effect> effects = new ArrayList<>(mapEffects(crawler, floor, map, spans));
        effects.addAll(passOn(crawler, floor, spans));
        return effects;
    }

    private List<Effect> mapEffects(UUID crawler, int floor, FloorMap map, List<MapSpan> spans) {
        List<Effect> effects = new ArrayList<>();
        if (!spans.isEmpty()) {
            effects.add(new Effect.RevealMapCells(crawler, floor, spans));
        }
        List<MapTile> tiles = map.newlyVisibleTiles(spans, tilesOf(floor));
        if (!tiles.isEmpty()) {
            effects.add(new Effect.ShowMapTerrain(crawler, floor, tiles));
        }
        List<MapCell> doors = map.newlyVisibleDoors(safeRoomDoorCells.getOrDefault(floor, List.of()));
        if (!doors.isEmpty()) {
            effects.add(new Effect.ShowMapDoors(crawler, floor, doors));
        }
        return effects;
    }

    public List<Area> paintedAreas(UUID crawler) {
        FloorMap map = floorMaps.get(crawler);
        return map == null ? List.of() : map.painted();
    }

    private FloorMap mapFor(UUID crawler, int floor) {
        FloorMap map = floorMaps.get(crawler);
        if (map == null || map.floor() != floor) {
            map = new FloorMap(floor);
            floorMaps.put(crawler, map);
        }
        return map;
    }

    private List<Effect> pointToStairwell(UUID crawler, MapCell from, Event.StairwellRevealed revealed) {
        List<Effect> effects = new ArrayList<>();
        host.lineFor("boss.stairwell").ifPresent(line -> effects.add(new Effect.HostSays(crawler, new HostLine(line.topic(),
                line.text().replace("{direction}", Compass.of(revealed.stairwell().x() - from.x(), revealed.stairwell().z() - from.z()).spoken())))));
        effects.addAll(paintAid(new Event.StairwellAidUsed(crawler, StairwellAids.FRAGMENT_MAP, from.x(), from.z(),
                List.of(revealed.stairwell()), revealed.salt()), false));
        return effects;
    }

    private List<Effect> paintAid(Event.StairwellAidUsed used, boolean shared) {
        UUID crawler = used.crawler();
        Integer floor = floorOf.get(crawler);
        if (!canMap(crawler, floor)) {
            return List.of();
        }
        return StairwellAids.paintedArea(used.aid(), used.x(), used.z(), used.stairwells(), used.salt())
                .map(area -> {
                    mapFor(crawler, floor).paint(area);
                    List<Effect> effects = new ArrayList<>(List.of(new Effect.PaintMapArea(crawler, floor, area)));
                    if (shared) {
                        mappingMates(crawler).forEach(mate ->
                                effects.addAll(paintOn(mate, floor, mapFor(mate, floor), List.of(area))));
                    }
                    return effects;
                })
                .orElse(List.of());
    }

    private Achievements achievements;
    private SillyTriggers.Tally tally = new SillyTriggers.Tally();

    public CrawlEngine withAchievements(Achievements achievements) {
        this.achievements = achievements;
        return this;
    }

    private List<Effect> unlock(UUID crawler, String trigger) {
        return unlock(crawler, trigger::equals);
    }

    private List<Effect> feat(UUID crawler, Function<FeatLog, List<FeatLog.Reached>> deed) {
        return feats().filter(log -> plays(crawler)).map(deed).orElse(List.of()).stream().flatMap(reached -> reward(reached).stream()).toList();
    }

    private List<Effect> reward(FeatLog.Reached reached) {
        return unlock(reached.crawler(), trigger -> reached.feat().reaches(trigger, reached.amount()));
    }

    private List<Effect> unlock(UUID crawler, Predicate<String> triggered) {
        if (achievements == null || !plays(crawler)) {
            return List.of();
        }
        List<Effect> effects = new ArrayList<>();
        for (Achievement a : achievements.unlock(crawler, triggered)) {
            effects.add(new Effect.HostSays(crawler, a.line()));
            progression().ifPresent(p -> p.achieved(crawler, a.reward()));
            if (SillyTriggers.isSilly(a.trigger())) {
                audience().ifPresent(watching -> watching.silly(crawler));
                callings().ifPresent(c -> c.filmSilly(crawler));
            }
            effects.addAll(giveLootBox(new Event.LootBoxGranted(crawler, boxFor(crawler, a.reward()), LootSource.ACHIEVEMENT)));
        }
        return effects;
    }

    public boolean isEliminated(UUID crawler) {
        return eliminated.contains(crawler);
    }

    private boolean hosts(UUID crawler) {
        return elimination.singlePlayer() && !guests.contains(crawler);
    }

    private boolean canChoose(UUID crawler) {
        return hosts(crawler)
                && (eliminated.contains(crawler) || phase == Phase.OVER && winners.contains(crawler));
    }

    private List<Effect> offerAnotherCrawl(UUID crawler, String topic) {
        if (!canChoose(crawler)) {
            return List.of();
        }
        List<Effect> effects = new ArrayList<>(said(topic, crawler));
        effects.add(new Effect.OfferGameOverChoice(crawler));
        return effects;
    }

    private List<Effect> tellOfTheLoss(UUID crawler) {
        return toldOfTheLoss.add(crawler) ? said("crawl-lost", crawler) : List.of();
    }

    public CrawlEngine afterALostCrawl() {
        this.lostACrawl = true;
        return this;
    }

    public Set<UUID> safeRooms() {
        return Set.copyOf(safeRoomsCreated);
    }

    public List<Effect> resume() {
        return phase == Phase.RUNNING && windowAnnounced ? List.of(new Effect.OpenStairwells(timerFloor)) : List.of();
    }

    private List<Effect> died(UUID crawler) {
        if (!plays(crawler)) {
            return List.of();
        }
        if (elimination.mode() == EliminationConfig.Mode.RESPAWN) {
            progression().ifPresent(p -> p.showAgain(crawler));
            spellcasting().ifPresent(s -> s.showAgain(crawler));
            callings().ifPresent(c -> c.showAgain(crawler));
            List<Effect> effects = new ArrayList<>(leaveSafeRoom(crawler));
            effects.add(new Effect.PullToFloor(crawler, currentFloor(crawler)));
            return effects;
        }
        List<Effect> effects = eliminate(crawler);
        endIfNobodyIsLeft();
        return effects;
    }

    private List<Effect> scanLandings(Set<UUID> standing) {
        onLanding.retainAll(standing);
        List<Effect> effects = new ArrayList<>();
        for (UUID crawler : standing) {
            if (floorOf.containsKey(crawler) && !eliminated.contains(crawler) && onLanding.add(crawler)) {
                effects.addAll(descend(crawler));
            }
        }
        return effects;
    }

    private List<Effect> eliminate(UUID crawler) {
        note(crawler);
        List<Effect> told = tellRivals(crawler, "rival.fall", 0);
        eliminated.add(crawler);
        progression().ifPresent(p -> p.end(crawler));
        spellcasting().ifPresent(s -> s.end(crawler));
        audience().ifPresent(a -> a.end(crawler));
        callings().ifPresent(c -> c.end(crawler));
        onLanding.remove(crawler);
        floorOf.remove(crawler);
        List<Effect> effects = new ArrayList<>(deleteMap(crawler));
        effects.addAll(endCompany(crawler));
        effects.addAll(leaveSafeRoom(crawler));
        effects.add(new Effect.Spectate(crawler));
        effects.addAll(showOutTheUnwelcome());
        if (safeRoomsCreated.remove(crawler)) {
            effects.add(new Effect.DeleteSafeRoom(crawler));
        }
        buffetServedAt.remove(crawler);
        if (hosts(crawler)) {
            effects.addAll(said("game-over", crawler));
            effects.add(new Effect.OfferGameOverChoice(crawler));
        } else {
            effects.addAll(said("elimination", crawler));
        }
        effects.addAll(told);
        return effects;
    }

    private List<Effect> useSafeRoomDoor(UUID crawler, DoorPos door) {
        if (!plays(crawler) || safeRoomOrigin.containsKey(crawler)) {
            return List.of();
        }
        List<Effect.SafeRoomHost> hosts = visits.openThrough(crawler, door).stream()
                .map(host -> new Effect.SafeRoomHost(host, parties.nameOf(host))).toList();
        return hosts.isEmpty() ? enterSafeRoom(crawler, door) : List.of(new Effect.OfferSafeRooms(crawler, door, hosts));
    }

    private List<Effect> chooseSafeRoom(Event.SafeRoomChosen chosen) {
        UUID crawler = chosen.crawler();
        if (!plays(crawler) || safeRoomOrigin.containsKey(crawler)) {
            return List.of();
        }
        if (chosen.owner().equals(crawler)) {
            return enterSafeRoom(crawler, chosen.door());
        }
        return visits.openThrough(crawler, chosen.door()).contains(chosen.owner())
                ? visit(crawler, chosen.door(), chosen.owner()) : said("saferoom.visit-gone", crawler);
    }

    private List<Effect> visit(UUID crawler, DoorPos door, UUID host) {
        safeRoomOrigin.put(crawler, door);
        visits.begin(crawler, host);
        List<Effect> effects = new ArrayList<>();
        effects.add(new Effect.EnterSafeRoom(crawler, false, List.of(), host));
        if (floorMaps.containsKey(crawler)) {
            effects.add(new Effect.HideFloorMap(crawler));
        }
        if (safeRoomRules.regenerates()) {
            effects.add(new Effect.StartSafeRoomRegeneration(crawler, safeRoomRules.regenerationAmplifier()));
        }
        this.host.lineFor("saferoom.visit")
                .map(line -> new HostLine(line.topic(), line.text().replace("{name}", parties.nameOf(host))))
                .ifPresent(line -> effects.add(new Effect.HostSays(crawler, line)));
        return effects;
    }

    private List<Effect> showOut(UUID visitor) {
        List<Effect> effects = new ArrayList<>(leaveSafeRoom(visitor));
        effects.addAll(said("saferoom.visit-over", visitor));
        return effects;
    }

    private List<Effect> showOutTheUnwelcome() {
        return visits.unwelcome().stream().flatMap(visitor -> showOut(visitor).stream()).toList();
    }

    private List<Effect> enterSafeRoom(UUID crawler, DoorPos door) {
        if (!plays(crawler) || safeRoomOrigin.containsKey(crawler)) {
            return List.of();
        }
        safeRoomOrigin.put(crawler, door);
        boolean first = safeRoomsCreated.add(crawler);
        List<Effect> effects = new ArrayList<>();
        effects.add(new Effect.EnterSafeRoom(crawler, first, first ? safeRoomRules.pantry() : List.of()));
        if (floorMaps.containsKey(crawler)) {
            effects.add(new Effect.HideFloorMap(crawler));
        }
        if (safeRoomRules.regenerates()) {
            effects.add(new Effect.StartSafeRoomRegeneration(crawler, safeRoomRules.regenerationAmplifier()));
        }
        if (first) {
            effects.addAll(said("saferoom.welcome", crawler));
        }
        return effects;
    }

    private List<Effect> stayInSafeRoom(UUID crawler) {
        List<Effect> effects = new ArrayList<>();
        effects.add(new Effect.EnterSafeRoom(crawler, false, List.of(), visits.hostOf(crawler).orElse(crawler)));
        if (safeRoomRules.regenerates()) {
            effects.add(new Effect.StartSafeRoomRegeneration(crawler, safeRoomRules.regenerationAmplifier()));
        }
        pets().ifPresent(p -> p.showAgain(crawler));
        effects.addAll(unboxings.finish(crawler));
        return effects;
    }

    private List<Effect> leaveSafeRoom(UUID crawler) {
        DoorPos door = safeRoomOrigin.remove(crawler);
        if (door == null) {
            return List.of();
        }
        visits.end(crawler);
        List<Effect> effects = new ArrayList<>();
        effects.add(new Effect.ExitSafeRoom(crawler, door));
        effects.addAll(unboxings.finish(crawler));
        effects.addAll(leaveShop(crawler));
        effects.addAll(resendMap(crawler));
        if (safeRoomRules.regenerates()) {
            effects.add(new Effect.StopSafeRoomRegeneration(crawler));
        }
        return effects;
    }

    private List<Effect> leaveShop(UUID crawler) {
        return npcs().map(n -> n.trading().leave(crawler)).orElse(List.of());
    }

    public boolean isInSafeRoom(UUID crawler) {
        return safeRoomOrigin.containsKey(crawler);
    }

    private List<Effect> useBuffet(UUID crawler) {
        if (safeRoomRules.food().isEmpty() || !isInSafeRoom(crawler)) {
            return List.of();
        }
        Long last = buffetServedAt.get(crawler);
        long now = clock.nowTicks();
        if (last != null && now - last < safeRoomRules.buffetCooldownTicks()) {
            return said("saferoom.buffet-cooldown", crawler);
        }
        buffetServedAt.put(crawler, now);
        return List.of(new Effect.ServeBuffet(crawler, safeRoomRules.food()));
    }

    private List<Effect> freshCrawl(UUID crawler) {
        return canChoose(crawler) ? clearTheCrawl() : List.of();
    }

    private List<Effect> beginAnew() {
        List<Effect> effects = clearTheCrawl();
        effects.add(new Effect.BeginAnew());
        return effects;
    }

    private List<Effect> endOnConfirmation() {
        if (phase == Phase.WAITING) {
            return List.of(new Effect.EndRefused());
        }
        long now = clock.nowTicks();
        if (endAskedAt == null || now - endAskedAt > CONFIRM_THE_END_SECONDS * Clock.TICKS_PER_SECOND) {
            endAskedAt = now;
            return List.of(new Effect.ConfirmTheEnd(CONFIRM_THE_END_SECONDS));
        }
        List<Effect> effects = clearTheCrawl();
        crawlers.forEach(crawler -> effects.addAll(said("crawl-called-off", crawler)));
        effects.add(new Effect.CrawlEnded());
        return effects;
    }

    private List<Effect> clearTheCrawl() {
        List<Effect> effects = new ArrayList<>();
        for (UUID inside : List.copyOf(safeRoomOrigin.keySet())) {
            effects.addAll(leaveSafeRoom(inside));
        }
        for (UUID room : safeRoomsCreated) {
            effects.add(new Effect.DeleteSafeRoom(room));
        }
        FloorSpec.ALL.forEach(spec -> effects.add(new Effect.DiscardFloor(spec.floor())));
        progression().ifPresent(Progression::endAll);
        for (UUID known : Set.copyOf(floorOf.keySet())) {
            effects.addAll(endCompany(known));
        }
        spellcasting().ifPresent(Spellcasting::endAll);
        audience().ifPresent(Audience::endAll);
        callings().ifPresent(Callings::endAll);
        tally = new SillyTriggers.Tally();
        size.begin(Set.of());
        ranking.clear();
        abundance.clear();
        vermin().ifPresent(Encounters::forgetAll);
        feats().ifPresent(FeatLog::forget);
        haveHandbook.clear();
        if (achievements != null) {
            achievements.reset();
        }
        if (rescues != null) {
            rescues.forgetAll();
        }
        List<UUID> spectators = crawlers.stream().filter(eliminated::contains).toList();
        eliminated.clear();
        winners.clear();
        phase = Phase.WAITING;
        finalWarningGiven = false;
        floorTimer = new FloorTimer(config.floorTimerTicks());
        timerFloor = 1;
        floorOf.clear();
        for (UUID mapped : List.copyOf(floorMaps.keySet())) {
            effects.addAll(deleteMap(mapped));
        }
        safeRoomOrigin.clear();
        safeRoomsCreated.clear();
        toldBoxRule.clear();
        buffetServedAt.clear();
        windowAnnounced = false;
        onLanding.clear();
        startedAt = clock.nowTicks();
        endAskedAt = null;
        spectators.forEach(crawler -> effects.add(new Effect.RestoreWorld(crawler)));
        return effects;
    }

    private List<Effect> giveLootBox(Event.LootBoxGranted granted) {
        List<Effect> effects = new ArrayList<>();
        LootTier tier = loot == null ? granted.tier() : loot.mostOn(currentFloor(granted.crawler()), granted.tier());
        effects.add(new Effect.GiveLootBox(granted.crawler(), tier));
        host.lineFor(toldBoxRule.add(granted.crawler()) ? "lootbox.first" : "lootbox.granted")
                .map(line -> new HostLine(line.topic(), line.text().replace("{box}", tier.boxName())))
                .ifPresent(line -> effects.add(new Effect.HostSays(granted.crawler(), line)));
        return effects;
    }

    private LootTier boxFor(UUID crawler, LootTier earned) {
        LootTier least = FloorSpec.nearest(currentFloor(crawler)).leastBox();
        return earned.compareTo(least) < 0 ? least : earned;
    }

    private List<Effect> handOverTrophy(Event.TrophyWon won) {
        List<Effect> effects = new ArrayList<>();
        effects.add(new Effect.GrantLoot(won.crawler(), won.tier(),
                won.items().stream().map(id -> new LootItem(LootItem.Kind.GEAR, id, 1, Map.of())).toList()));
        effects.addAll(said("boss.trophy", won.crawler()));
        return effects;
    }

    private List<Effect> poofLootBox(UUID crawler, LootTier tier) {
        List<Effect> effects = new ArrayList<>();
        effects.add(new Effect.ConsumeLootBox(crawler, tier));
        effects.add(new Effect.LootBoxBursts(crawler, tier));
        effects.addAll(said("lootbox.poof", crawler));
        effects.addAll(unlock(crawler, SillyTriggers.WASTED_BOX));
        return effects;
    }

    private List<Effect> openLootBox(Event.LootBoxOpened opened) {
        if (unboxings.isRunning(opened.crawler())) {
            return unboxings.hurry(opened.crawler(), clock.nowTicks());
        }
        boolean home = winners.contains(opened.crawler());
        if (!home && !safeRoomOrigin.containsKey(opened.crawler())) {
            return poofLootBox(opened.crawler(), opened.tier());
        }
        if (loot == null) {
            return List.of();
        }
        List<Effect> effects = new ArrayList<>();
        effects.add(new Effect.ConsumeLootBox(opened.crawler(), opened.tier()));
        effects.add(unboxings.begin(opened.crawler(), opened.tier(), loot.open(opened.tier(), home ? FloorSpec.last().floor() : currentFloor(opened.crawler()), lootPick),
                clock.nowTicks()));
        host.lineFor("lootbox." + opened.tier().key())
                .ifPresent(line -> effects.add(new Effect.HostSays(opened.crawler(), line)));
        return effects;
    }

    public boolean apocalypseHappened() {
        return phase != Phase.WAITING;
    }

    public boolean mayHarm(UUID by, UUID victim) {
        return by.equals(victim) || !apocalypseHappened();
    }

    public boolean mayTravelOut(UUID traveller) {
        return phase != Phase.RUNNING || winners.contains(traveller) || crawlers.contains(traveller) && !isKnown(traveller);
    }

    public List<Effect> tick() {
        progression().ifPresent(p -> p.tick(clock.nowTicks(), crawlers));
        pets().ifPresent(p -> p.tick(clock.nowTicks(), host));
        List<Effect> effects = new ArrayList<>(apocalypseTick());
        effects.addAll(parties.tick());
        if (clock.nowTicks() % STANDINGS_EVERY_TICKS == 0) {
            noteStandings();
        }
        if (parties.startIsDue()) {
            effects.addAll(apocalypse());
        }
        effects.addAll(floorTick());
        endings().ifPresent(e -> effects.addAll(showEndings(e)));
        effects.addAll(unboxings.tick(clock.nowTicks(), crawlers));
        audience().ifPresent(a -> effects.addAll(a.tick(crawlers)));
        callings().ifPresent(c -> effects.addAll(c.tick(host)));
        effects.addAll(showOutTheUnwelcome());
        return withUpdates(effects);
    }

    private List<Effect> floorTick() {
        List<Effect> effects = new ArrayList<>();
        floorTimer.advance(clock.nowTicks(), !crawlers.isEmpty());
        List<UUID> onTimerFloor = crawlersOn(timerFloor);
        for (String topic : floorTimer.newWarnings()) {
            for (UUID crawler : onTimerFloor) {
                effects.addAll(said(topic, crawler));
            }
        }
        if (floorTimer.windowOpen() && !windowAnnounced) {
            windowAnnounced = true;
            effects.add(new Effect.OpenStairwells(timerFloor));
            for (UUID crawler : onTimerFloor) {
                effects.addAll(said("descent-window", crawler));
                effects.addAll(unlock(crawler, Triggers.DESCENT_WINDOW_REACHED));
            }
            for (UUID crawler : onTimerFloor) {
                if (onLanding.contains(crawler)) {
                    effects.addAll(descend(crawler));
                }
            }
        }
        if (floorTimer.displayChanged()) {
            for (UUID crawler : crawlers) {
                int floor = floorOf.getOrDefault(crawler, 0);
                if (floor >= timerFloor) {
                    seeTheTimer.add(crawler);
                    effects.add(new Effect.ShowTimer(crawler, untilCollapseOf(floor)));
                }
            }
        }
        for (UUID crawler : List.copyOf(seeTheTimer)) {
            if (!floorOf.containsKey(crawler)) {
                seeTheTimer.remove(crawler);
                effects.add(new Effect.HideTimer(crawler));
            }
        }
        if (floorTimer.expired()) {
            effects.addAll(collapse(onTimerFloor));
        }
        return effects;
    }

    private List<Effect> collapse(List<UUID> left) {
        List<Effect> effects = new ArrayList<>();
        for (UUID crawler : left) {
            effects.add(new Effect.Collapse(crawler, timerFloor));
            if (!isInSafeRoom(crawler)) {
                endings().ifPresent(e -> effects.add(new Effect.ShowEnding(crawler, e.fall(crawler, timerFloor))));
            }
            effects.addAll(eliminate(crawler));
        }
        floorMaps.values().removeIf(map -> map.floor() == timerFloor);
        timerFloor++;
        endIfNobodyIsLeft();
        if (phase == Phase.OVER) {
            return effects;
        }
        long collapsedAt = clock.nowTicks() - floorTimer.overshoot();
        effects.addAll(startFloorTimer(collapsedAt));
        return effects;
    }

    private List<Effect> skipFloor(Event.FloorSkipped skipped) {
        if (phase != Phase.RUNNING) {
            return List.of(new Effect.SkipRefused());
        }
        floorTimer.advance(clock.nowTicks(), !crawlers.isEmpty());
        List<Effect> effects = new ArrayList<>();
        while (isDeserted(timerFloor)) {
            floorTimer.setRemaining(0);
            effects.addAll(collapse(List.of()));
        }
        floorTimer.setRemaining(skipped.minutesRemaining().isPresent()
                ? FloorTimer.minutesToTicks(skipped.minutesRemaining().getAsInt())
                : FloorTimer.DESCENT_WINDOW_TICKS);
        effects.add(new Effect.TimerSkipped(floorTimer.remaining()));
        if (!floorTimer.windowOpen()) {
            if (windowAnnounced) {
                effects.add(new Effect.SealStairwells(timerFloor));
            }
            windowAnnounced = false;
        }
        return effects;
    }

    private boolean isDeserted(int floor) {
        return crawlers.stream().anyMatch(floorOf::containsKey) ? crawlersOn(floor).isEmpty()
                : stillInside() > 0 && !floorOf.containsValue(floor);
    }

    private long untilCollapseOf(int floor) {
        return floorTimer.remaining() + (floor - timerFloor) * config.floorTimerTicks();
    }

    public Optional<StairwellSign> stairwellSign(int floor) {
        if (phase != Phase.RUNNING || floor < timerFloor) {
            return Optional.empty();
        }
        boolean open = floor == timerFloor && floorTimer.windowOpen();
        return Optional.of(new StairwellSign(open, open ? floorTimer.remaining() : untilWindowOf(floor)));
    }

    private long untilWindowOf(int floor) {
        return Math.max(0, untilCollapseOf(floor) - FloorTimer.DESCENT_WINDOW_TICKS);
    }

    private List<Effect> descend(UUID crawler) {
        boolean onTimerFloor = Integer.valueOf(timerFloor).equals(floorOf.get(crawler));
        List<Effect> reached = onTimerFloor ? unlock(crawler, Triggers.STAIRWELL_REACHED) : List.of();
        List<Effect> effects = new ArrayList<>(useStairwell(crawler));
        effects.addAll(reached);
        return effects;
    }

    private List<UUID> crawlersOn(int floor) {
        return crawlers.stream().filter(c -> floorOf.getOrDefault(c, 0) == floor).toList();
    }

    private List<Effect> win(UUID crawler) {
        note(crawler);
        ranking.reached(crawler, FloorSpec.last().floor() + 1, 1, 0);
        List<Effect> earned = unlock(crawler, Triggers.CRAWL_WON).stream()
                .filter(effect -> !(effect instanceof Effect.HostSays says && says.line().topic().startsWith("lootbox."))).toList();
        winners.add(crawler);
        floorOf.remove(crawler);
        Credits credits = credits(crawler);
        progression().ifPresent(p -> p.end(crawler));
        spellcasting().ifPresent(s -> s.end(crawler));
        audience().ifPresent(a -> a.end(crawler));
        callings().ifPresent(c -> c.end(crawler));
        List<Effect> effects = new ArrayList<>(deleteMap(crawler));
        effects.addAll(endCompany(crawler));
        effects.addAll(leaveSafeRoom(crawler));
        effects.add(new Effect.RestoreWorld(crawler));
        effects.addAll(earned);
        effects.add(new Effect.ShowWinScreen(crawler, credits));
        effects.addAll(said(credits.hostTopic(), crawler));
        effects.addAll(showOutTheUnwelcome());
        if (safeRoomsCreated.remove(crawler)) {
            effects.add(new Effect.HandOverSafeRoomContents(crawler));
            effects.add(new Effect.DeleteSafeRoom(crawler));
        }
        List<UUID> hearers = crawlers.stream().filter(other -> !other.equals(crawler)).toList();
        if (!hearers.isEmpty()) {
            host.lineFor("win.others").ifPresent(line -> effects.add(new Effect.TellOfAWin(crawler, hearers, line)));
        }
        if (credits.endsTheSeason()) {
            effects.add(new Effect.EndTheSeason(crawlers.stream().filter(winners::contains).toList()));
        }
        endIfNobodyIsLeft();
        return effects;
    }

    private Credits credits(UUID crawler) {
        Credits plain = Credits.of(winners.size(), (int) stillInside(), levelOf(crawler), callings().flatMap(c -> c.name(crawler)));
        return feats().map(log -> log.complete(crawler, plain)).orElse(plain);
    }

    private long stillInside() {
        return floorOf.values().stream().filter(floor -> floor >= timerFloor).count();
    }

    private List<Effect> useStairwell(UUID crawler) {
        Integer floor = floorOf.get(crawler);
        if (floor == null || floor != timerFloor) {
            return List.of();
        }
        floorTimer.advance(clock.nowTicks(), !crawlers.isEmpty());
        if (!floorTimer.windowOpen()) {
            return List.of(new Effect.StairwellSealed(crawler, floorTimer.untilWindow()));
        }
        onLanding.remove(crawler);
        if (floor == FloorSpec.last().floor()) {
            return win(crawler);
        }
        progression().ifPresent(p -> p.descended(crawler, floor));
        return enterFloor(crawler, floor + 1);
    }

    private List<Effect> enterFloor(UUID crawler, int floor) {
        floorOf.put(crawler, floor);
        List<Effect> effects = new ArrayList<>(deleteMap(crawler));
        effects.addAll(leaveShop(crawler));
        effects.add(new Effect.PullToFloor(crawler, floor));
        effects.addAll(said(DataFileHostLineSource.arrivalOn(floor), crawler));
        callings().ifPresent(c -> effects.addAll(c.arrive(crawler, floor, host)));
        effects.addAll(unlock(crawler, Triggers.arrivalOn(floor)));
        note(crawler);
        if (ranking.isFirstOfItsActOn(crawler, floor)) {
            effects.addAll(tellRivals(crawler, "rival.floor", floor));
        }
        return effects;
    }

    private List<Effect> moveToFloor(Event.FloorChosen chosen) {
        UUID crawler = chosen.crawler();
        Optional<FloorSpec> spec = FloorSpec.forFloor(chosen.floor());
        if (!plays(crawler) || spec.isEmpty()) {
            return List.of();
        }
        onLanding.remove(crawler);
        List<Effect> effects = new ArrayList<>(leaveSafeRoom(crawler));
        progression().ifPresent(p -> p.raiseTo(crawler, spec.get().fromLevel()));
        effects.addAll(enterFloor(crawler, chosen.floor()));
        int lowest = crawlers.stream().filter(floorOf::containsKey).mapToInt(floorOf::get).min().orElse(chosen.floor());
        if (lowest != timerFloor) {
            timerFloor = lowest;
            effects.addAll(startFloorTimer(clock.nowTicks()));
        }
        return effects;
    }

    private List<Effect> startFloorTimer(long since) {
        floorTimer = new FloorTimer(config.floorTimerTicks());
        floorTimer.start(since);
        floorTimer.advance(clock.nowTicks(), !crawlers.isEmpty());
        windowAnnounced = false;
        return List.of(new Effect.SealStairwells(timerFloor));
    }

    private List<Effect> apocalypseTick() {
        if (phase != Phase.WAITING) {
            return List.of();
        }
        long elapsed = clock.nowTicks() - startedAt;
        if (!finalWarningGiven && config.warningLeadTicks() > 0
                && elapsed >= config.apocalypseDelayTicks() - config.warningLeadTicks()
                && elapsed < config.apocalypseDelayTicks()) {
            finalWarningGiven = true;
            List<Effect> effects = new ArrayList<>();
            for (UUID crawler : crawlers) {
                effects.addAll(said("apocalypse-soon", crawler));
            }
            return effects;
        }
        return elapsed >= config.apocalypseDelayTicks() ? apocalypse() : List.of();
    }

    private List<Effect> call() {
        if (phase == Phase.RUNNING) {
            return List.of(new Effect.ApocalypseRefused());
        }
        if (endings == null) {
            return phase == Phase.OVER ? beginAnew() : apocalypse();
        }
        List<Effect> effects = phase == Phase.OVER ? clearTheCrawl() : List.of();
        long left = Math.min(untilTheApocalypse(), Endings.SHORT_UPHEAVAL_TICKS);
        startedAt = clock.nowTicks() + left - config.apocalypseDelayTicks();
        finalWarningGiven = true;
        endings.upheavalLasts(Endings.SHORT_UPHEAVAL_TICKS);
        return effects;
    }

    private long untilTheApocalypse() {
        return Math.min(startedAt + config.apocalypseDelayTicks() - clock.nowTicks(), parties.ticksToTheStart());
    }

    private Optional<Endings> endings() {
        return Optional.ofNullable(endings);
    }

    private List<Effect> showEndings(Endings shown) {
        List<Effect> effects = new ArrayList<>();
        for (UUID crawler : crawlers) {
            boolean isNew = !shown.sees(crawler);
            shown.news(crawler, showFor(shown, crawler), clock.nowTicks()).ifPresent(show -> {
                effects.add(new Effect.ShowEnding(crawler, show));
                if (isNew && show.scene() == Scene.UPHEAVAL && !parties.isAboutToStart()) {
                    effects.addAll(said("apocalypse-now", crawler));
                }
            });
        }
        return effects;
    }

    private Show showFor(Endings shown, UUID crawler) {
        return switch (phase) {
            case WAITING -> shown.upheaval(untilTheApocalypse());
            case RUNNING -> floorOf.containsKey(crawler)
                    ? shown.crumbling(floorOf.get(crawler), untilCollapseOf(floorOf.get(crawler)), isInSafeRoom(crawler)) : Show.QUIET;
            case OVER -> Show.QUIET;
        };
    }

    private List<Effect> staged(Event.BossStaged staged, UUID crawler) {
        String topic = staged.moment().topic(staged.factionId());
        Optional<HostLine> line = staged.moment() == BossMoment.PHASE ? host.lineFor(topic, staged.phase() - 1) : host.lineFor(topic);
        return line.map(said -> List.<Effect>of(new Effect.HostSays(crawler, said))).orElse(List.of());
    }

    private List<Effect> said(String topic, UUID crawler) {
        return host.lineFor(topic).map(line -> List.<Effect>of(new Effect.HostSays(crawler, line))).orElse(List.of());
    }

    private List<Effect> apocalypse() {
        if (phase != Phase.WAITING) {
            return List.of();
        }
        phase = Phase.RUNNING;
        endings().ifPresent(e -> e.upheavalLasts(Endings.UPHEAVAL_TICKS));
        size.begin(crawlers);
        ranking.clear();
        parties.apocalypseBegins();
        arrivals.begin();
        awayFromTheirPlace.clear();
        floorTimer.start(clock.nowTicks());
        List<Effect> effects = new ArrayList<>();
        for (UUID crawler : crawlers) {
            effects.add(new Effect.PullToFloor(crawler, 1));
            begin(crawler, 1);
            ranking.reached(crawler, 1, 1, 0);
            host.lineFor("apocalypse").ifPresent(line -> effects.add(new Effect.HostSays(crawler, line)));
        }
        return effects;
    }

    @Override
    public Snapshot snapshot() {
        floorTimer.advance(clock.nowTicks(), !crawlers.isEmpty());
        Map<UUID, FloorMap.Snapshot> maps = new HashMap<>();
        floorMaps.forEach((crawler, map) -> maps.put(crawler, map.snapshot()));
        return new Snapshot(phase, startedAt, finalWarningGiven, floorTimer.snapshot(), timerFloor, windowAnnounced, eliminated,
                winners, floorOf, safeRoomOrigin, safeRoomsCreated, buffetServedAt, toldBoxRule, haveHandbook, maps,
                unboxings.snapshot(), tally.snapshot(),
                achievements == null ? Achievements.Snapshot.NONE : achievements.snapshot(),
                rescues == null ? Rescues.Snapshot.NONE : rescues.snapshot(),
                progression().map(Progression::snapshot).orElse(Progression.Snapshot.NONE),
                spellcasting().map(Spellcasting::snapshot).orElse(Spellcasting.Snapshot.NONE),
                callings().map(Callings::snapshot).orElse(Callings.Snapshot.NONE),
                audience().map(Audience::snapshot).orElse(Audience.Snapshot.NONE),
                feats().map(FeatLog::snapshot).orElse(FeatLog.Snapshot.NONE),
                npcs().map(NpcService::snapshot).orElse(NpcService.Snapshot.NONE),
                pets().map(Pets::snapshot).orElse(Pets.Snapshot.NONE), parties.snapshot(), arrivals.snapshot(),
                visits.snapshot(), size.snapshot(), ranking.snapshot());
    }

    @Override
    public void restore(Snapshot snapshot) {
        if (!crawlers.isEmpty()) {
            throw new IllegalStateException("A Crawl is restored before anybody joins");
        }
        phase = snapshot.phase();
        startedAt = snapshot.startedAt();
        finalWarningGiven = snapshot.finalWarningGiven();
        floorTimer.restore(snapshot.floorTimer());
        timerFloor = snapshot.timerFloor();
        windowAnnounced = snapshot.windowAnnounced();
        replace(eliminated, snapshot.eliminated());
        replace(winners, snapshot.winners());
        replace(floorOf, snapshot.floorOf());
        replace(safeRoomOrigin, snapshot.safeRoomOrigin());
        replace(safeRoomsCreated, snapshot.safeRoomsCreated());
        replace(buffetServedAt, snapshot.buffetServedAt());
        replace(toldBoxRule, snapshot.toldBoxRule());
        replace(haveHandbook, snapshot.haveHandbook());
        floorMaps.clear();
        snapshot.floorMaps().forEach((crawler, saved) -> {
            FloorMap map = new FloorMap(saved.floor());
            map.restore(saved);
            floorMaps.put(crawler, map);
        });
        unboxings.restore(snapshot.unboxings());
        tally.restore(snapshot.tally());
        if (achievements != null) {
            achievements.restore(snapshot.achievements());
        }
        if (rescues != null) {
            rescues.restore(snapshot.rescues());
        }
        progression().ifPresent(p -> p.restore(snapshot.progression()));
        spellcasting().ifPresent(s -> s.restore(snapshot.spellcasting()));
        callings().ifPresent(c -> c.restore(snapshot.callings()));
        audience().ifPresent(a -> a.restore(snapshot.audience()));
        feats().ifPresent(f -> f.restore(snapshot.feats()));
        npcs().ifPresent(n -> n.restore(snapshot.npcs()));
        pets().ifPresent(p -> p.restore(snapshot.pets()));
        parties.restore(snapshot.parties());
        arrivals.restore(snapshot.arrivals());
        visits.restore(snapshot.visits());
        size.restore(snapshot.size());
        ranking.restore(snapshot.ranking());
    }

    private static <T> void replace(Set<T> state, Set<T> saved) {
        state.clear();
        state.addAll(saved);
    }

    private static <T> void replace(Map<UUID, T> state, Map<UUID, T> saved) {
        state.clear();
        state.putAll(saved);
    }
}
