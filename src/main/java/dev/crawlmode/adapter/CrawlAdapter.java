package dev.crawlmode.adapter;

import com.mojang.logging.LogUtils;
import dev.crawlmode.CrawlMode;
import dev.crawlmode.arms.Arms;
import dev.crawlmode.arms.CrawlHooks;
import dev.crawlmode.calling.CallingHooks;
import dev.crawlmode.cold.ColdBlocks;
import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.creature.BossStaging;
import dev.crawlmode.creature.CreatureCombat;
import dev.crawlmode.creature.CreatureTypes;
import dev.crawlmode.creature.Grounds;
import dev.crawlmode.engine.Achievements;
import dev.crawlmode.engine.Clock;
import dev.crawlmode.engine.CrawlConfig;
import dev.crawlmode.engine.CrawlEngine;
import dev.crawlmode.engine.DataFileHostLineSource;
import dev.crawlmode.engine.Effect;
import dev.crawlmode.engine.Event;
import dev.crawlmode.engine.LootTables;
import dev.crawlmode.engine.SafeRoomRules;
import dev.crawlmode.engine.arms.Arsenal;
import dev.crawlmode.engine.arms.SetPower;
import dev.crawlmode.engine.audience.AudienceRules;
import dev.crawlmode.engine.boss.BossMoment;
import dev.crawlmode.engine.boss.Bosses;
import dev.crawlmode.engine.calling.CallingRules;
import dev.crawlmode.engine.calling.Passive;
import dev.crawlmode.engine.calling.Punch;
import dev.crawlmode.engine.content.ContentReference;
import dev.crawlmode.engine.content.ContentReferences;
import dev.crawlmode.engine.content.DataFile;
import dev.crawlmode.engine.faction.Factions;
import dev.crawlmode.engine.faction.PlannedSpawn;
import dev.crawlmode.engine.feat.FeatLog;
import dev.crawlmode.engine.floorgen.FloorFile;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.floorgen.TemplateLibrary;
import dev.crawlmode.engine.handbook.Handbook;
import dev.crawlmode.engine.npc.Npc;
import dev.crawlmode.engine.npc.Npcs;
import dev.crawlmode.engine.party.PartyView;
import dev.crawlmode.engine.pet.PetRules;
import dev.crawlmode.engine.progression.CharacterSheet;
import dev.crawlmode.engine.progression.ProgressionRules;
import dev.crawlmode.engine.save.SaveFormat;
import dev.crawlmode.engine.settings.CrawlSettings;
import dev.crawlmode.engine.trade.ShopRules;
import dev.crawlmode.engine.vermin.VerminKinds;
import dev.crawlmode.finale.Spectators;
import dev.crawlmode.hothouse.SpringLeaves;
import dev.crawlmode.mercy.NoHarm;
import dev.crawlmode.network.PartyBoardPayload;
import dev.crawlmode.npc.NpcTypes;
import dev.crawlmode.passage.Passages;
import dev.crawlmode.scenery.Scenery;
import dev.crawlmode.stairwell.StairwellGates;
import dev.crawlmode.train.NightTrain;
import dev.crawlmode.train.Trains;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

public final class CrawlAdapter {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static CrawlEngine engine;
    private static MinecraftServer server;
    private static TimerHud timerHud;
    private static EliminationBridge elimination;
    private static SaveAdapter save;

    private CrawlAdapter() {}

    static void pass(Event event) {
        if (engine != null) {
            apply(engine.handle(event));
        }
    }

    public static void register(IEventBus modBus, ModContainer container) {
        FloorMapAdapter.register(modBus, container);
        SettingsFile.register(container);
        DifficultyAdapter.register(() -> Optional.ofNullable(engine).map(CrawlEngine::difficulty));
        HandbookAdapter.register(modBus, CrawlAdapter::pass);
        WinAdapter.register(modBus);
        CreatureTypes.register(modBus);
        Trains.register(modBus);
        ColdBlocks.register(modBus);
        CreatureCombat.register(modBus, FactionMobs::factions, BossAdapter::loadBosses,
                new Grounds() {
                    @Override
                    public boolean isVillage(Level level, double x, double z) {
                        return TemplateFloorAdapter.layoutFor(level).filter(layout -> layout.isVillage(x, z)).isPresent();
                    }

                    @Override
                    public boolean isLair(Level level, double x, double z) {
                        return TemplateFloorAdapter.isLair(level, x, z);
                    }
                },
                new BossStaging() {
                    @Override
                    public boolean isPlacedByACrawler(ServerLevel level, BlockPos at) {
                        return TemplateFloorAdapter.isPlacedByACrawler(level, at);
                    }

                    @Override
                    public void staged(String factionId, BossMoment moment, int phase, Collection<ServerPlayer> audience) {
                        pass(new Event.BossStaged(factionId, moment, phase,
                                    audience.stream().map(ServerPlayer::getUUID).collect(Collectors.toSet())));
                    }
                });
        HostChat.register(modBus);
        PartyAdapter.register(modBus, container, CrawlAdapter::pass,
                crawler -> engine == null ? PartyView.NONE : engine.partyView(crawler),
                crawler -> Optional.ofNullable(engine)
                        .map(running -> new PartyBoardPayload(running.partyBoard(crawler), running.ranks(crawler))));
        CreativeTab.register(modBus);
        AidAdapter.register(modBus, CrawlAdapter::pass);
        NpcTypes.register(modBus);
        NpcAdapter.register(modBus, CrawlAdapter::pass);
        PetAdapter.register(CrawlAdapter::pass);
        ProgressionAdapter.register(modBus, CrawlAdapter::pass);
        SpellAdapter.register(modBus, CrawlAdapter::pass);
        AudienceAdapter.register(modBus, CrawlAdapter::pass);
        Arms.register(modBus, new CrawlHooks() {
            @Override
            public boolean rescue(UUID crawler, int piecesWorn) {
                return engine != null && engine.rescue(crawler, piecesWorn);
            }

            @Override
            public int mana(UUID crawler) {
                return sheet(crawler).map(CharacterSheet::mana).orElse(0);
            }

            @Override
            public int maxMana(UUID crawler) {
                return sheet(crawler).map(CharacterSheet::maxMana).orElse(0);
            }

            @Override
            public void restoreMana(UUID crawler, double amount) {
                pass(new Event.ManaRestored(crawler, amount));
            }
        });
        TrinketAdapter.register(modBus);
        Spectators.register(modBus);
        CallingAdapter.register(modBus, new CallingHooks() {
            @Override
            public Optional<Passive> passive(UUID crawler) {
                return engine == null ? Optional.empty() : engine.passive(crawler);
            }

            @Override
            public Optional<Punch> punch(UUID crawler) {
                return engine == null ? Optional.empty() : engine.punch(crawler);
            }

            @Override
            public boolean isChoosing(UUID crawler) {
                return engine != null && engine.isChoosingCalling(crawler);
            }

            @Override
            public long viewers(UUID crawler) {
                return engine == null ? 0 : engine.viewers(crawler);
            }
        }, CrawlAdapter::pass);
        LootBoxAdapter.register(modBus, CrawlAdapter::pass);
        Passages.register(modBus);
        NoHarm.register(modBus, (by, victim) -> engine == null || engine.mayHarm(by, victim));
        Scenery.register(modBus);
        StairwellGates.register(modBus);
        EndingAdapter.register(modBus, container);
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> TemplateFloorAdapter.deleteLeftovers(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent event) -> start(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> everyoneLeaves());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> stop());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.SaveToFile event) -> {
            if (save != null) {
                save.playerSaved();
            }
        });
        NeoForge.EVENT_BUS.addListener((ItemEntityPickupEvent.Post event) -> {
            if (save != null && event.getItemEntity().getOwner() instanceof ServerPlayer giver) {
                save.handedOn(giver.getUUID(), event.getPlayer().getUUID());
            }
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Save event) -> {
            if (save != null && event.getLevel() == server.overworld()) {
                save.allPlayersSaved();
            }
        });
        NeoForge.EVENT_BUS.addListener(CrawlAdapter::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(CrawlAdapter::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(CrawlAdapter::onPlayerRespawned);
        NeoForge.EVENT_BUS.addListener(CrawlAdapter::onServerTick);
        NeoForge.EVENT_BUS.addListener(CrawlAdapter::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(CrawlAdapter::onTravel);
        AchievementAdapter.registerSilly(CrawlAdapter::pass);
        BossAdapter.register(CrawlAdapter::pass, (one, other) -> engine != null && engine.areMates(one, other));
        TemplateFloorAdapter.register(CrawlAdapter::pass);
        SafeRoomAdapter.register(modBus, CrawlAdapter::pass);
        SpringLeaves.register(level -> Floors.numberOf(level).isPresent());
        SafeRoomAdapter.registerRules(crawler -> engine != null && engine.isInSafeRoom(crawler));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (engine != null) {
                NpcAdapter.looted(e).ifPresent(ev -> apply(engine.handle(ev)));
                AchievementAdapter.eventFor(e).ifPresent(ev -> apply(engine.handle(ev)));
                AchievementAdapter.sillyEventsFor(e).forEach(ev -> apply(engine.handle(ev)));
            }
            if (elimination != null) {
                elimination.onDeath(e);
            }
        });
    }

    private static Optional<CharacterSheet> sheet(UUID crawler) {
        return engine == null ? Optional.empty() : engine.characterSheet(crawler);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        CrawlCommands.register(event.getDispatcher(), Commands.hasPermission(Commands.LEVEL_GAMEMASTERS),
                new CrawlCommands.Hooks<CommandSourceStack>() {
                    @Override
                    public void apocalypse(CommandSourceStack source, boolean atOnce) {
                        if (engine != null) {
                            LOGGER.info("Apocalypse triggered by command");
                            answer(source, engine.handle(atOnce ? new Event.ApocalypseCommanded() : new Event.ApocalypseCalled()));
                        }
                    }

                    @Override
                    public void end(CommandSourceStack source) {
                        if (engine != null) {
                            answer(source, engine.handle(new Event.EndCommanded()));
                        }
                    }

                    @Override
                    public void spawn(CommandSourceStack source, String faction, String rank) {
                        CrawlAdapter.spawn(source, faction, rank);
                    }

                    @Override
                    public void calling(CommandSourceStack source, String calling) {
                        if (engine != null && source.getEntity() instanceof ServerPlayer player) {
                            List<Effect> effects = engine.handle(new Event.CallingGranted(player.getUUID(), calling));
                            apply(effects);
                            if (effects.isEmpty()) {
                                source.sendFailure(Component.literal("No Calling or improvement " + calling + " for this Crawler"));
                            }
                        }
                    }

                    @Override
                    public void floor(CommandSourceStack source, int floor) {
                        CrawlAdapter.moveToFloor(source, floor);
                    }

                    @Override
                    public void ranks(CommandSourceStack source) {
                        if (engine != null) {
                            UUID viewer = source.getEntity() == null ? new UUID(0, 0) : source.getEntity().getUUID();
                            PartyAdapter.rankLines(engine.ranks(viewer))
                                    .forEach(line -> source.sendSystemMessage(Component.literal(line)));
                        }
                    }

                    @Override
                    public void skip(CommandSourceStack source, OptionalInt minutes) {
                        CrawlAdapter.skip(source, minutes);
                    }

                    @Override
                    public void stairwell(CommandSourceStack source) {
                        if (engine != null && source.getEntity() instanceof ServerPlayer player) {
                            apply(engine.handle(new Event.StairwellUsed(player.getUUID())));
                        }
                    }

                    @Override
                    public void fresh(CommandSourceStack source) {
                        if (elimination != null) {
                            elimination.choose(source, true);
                        }
                    }

                    @Override
                    public void leave(CommandSourceStack source) {
                        if (elimination != null) {
                            elimination.choose(source, false);
                        }
                    }
                });
    }

    private static void spawn(CommandSourceStack source, String factionId, String rankKey) {
        BlockPos at = BlockPos.containing(source.getPosition());
        if (factionId.equals(Allegiance.VERMIN)) {
            if (VerminKinds.shipped().kind(rankKey)
                    .flatMap(kind -> FactionMobs.spawnVermin(source.getLevel(), kind, at.getX(), at.getY(), at.getZ())).isEmpty()) {
                source.sendFailure(Component.literal("No room here, or no Vermin " + rankKey));
            }
            return;
        }
        if (rankKey.equals(Bosses.RANK_KEY) && FactionMobs.factions().faction(factionId) != null) {
            if (FactionMobs.spawnBoss(source.getLevel(), BossAdapter.loadBosses().of(factionId), at.getX(), at.getY(), at.getZ()).isEmpty()) {
                source.sendFailure(Component.literal("No room here for a Boss"));
            }
            return;
        }
        boolean spawned = FactionMobs.factions().mob(factionId, rankKey)
                .map(mob -> FactionMobs.spawn(source.getLevel(), new PlannedSpawn(mob, at.getX(), at.getY(), at.getZ())))
                .isPresent();
        if (!spawned) {
            source.sendFailure(Component.literal("No room here, or no " + rankKey + " in a Faction " + factionId));
        }
    }

    private static void moveToFloor(CommandSourceStack source, int floor) {
        if (engine == null || !(source.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        List<Effect> effects = engine.handle(new Event.FloorChosen(player.getUUID(), floor));
        apply(effects);
        if (effects.contains(new Effect.PullToFloor(player.getUUID(), floor))) {
            source.sendSuccess(() -> Component.literal("Moved to Floor " + floor), true);
        } else {
            source.sendFailure(Component.literal("No Crawl is running for you, or there is no Floor " + floor));
        }
    }

    private static void skip(CommandSourceStack source, OptionalInt minutes) {
        if (engine == null) {
            return;
        }
        answer(source, engine.handle(new Event.FloorSkipped(minutes)));
    }

    private static void answer(CommandSourceStack source, List<Effect> effects) {
        apply(effects);
        for (Effect effect : effects) {
            switch (effect) {
                case Effect.TimerSkipped skipped -> source.sendSuccess(
                        () -> Component.literal("Floor Timer set to " + (skipped.remainingTicks() / Clock.TICKS_PER_SECOND) + " seconds remaining"),
                        true);
                case Effect.SkipRefused ignored -> source.sendFailure(
                        Component.literal("No Crawl or Floor is running, nothing to skip"));
                case Effect.ApocalypseRefused ignored -> source.sendFailure(Component.literal(
                        "A Crawl is running already. /crawl end calls it off for everybody, then /crawl apocalypse starts a new one"));
                case Effect.ConfirmTheEnd confirm -> source.sendSuccess(() -> Component.literal(
                        "This ends the Crawl for everybody: Floors, Levels and Safe Rooms with all they hold are lost. Type /crawl end again within "
                                + confirm.seconds() + " seconds to do it"), false);
                case Effect.EndRefused ignored -> source.sendFailure(
                        Component.literal("No Crawl is running, the countdown to the Apocalypse is on"));
                case Effect.CrawlEnded ignored -> source.sendSuccess(() -> Component.literal(
                        "The Crawl is over and a new countdown has begun. /crawl apocalypse starts the next one at once"), true);
                default -> {}
            }
        }
    }

    private static boolean isOutside(ResourceKey<Level> dimension) {
        return !dimension.identifier().getNamespace().equals(CrawlMode.MOD_ID);
    }

    private static void onTravel(EntityTravelToDimensionEvent event) {
        if (engine != null && !engine.mayTravelOut(event.getEntity().getUUID())
                && isOutside(event.getDimension())) {
            event.setCanceled(true);
        }
    }

    private static void pullToFloor(UUID crawler, int floor) {
        ServerPlayer player = server.getPlayerList().getPlayer(crawler);
        if (player != null) {
            pullToFloor(player, floor);
        }
    }

    private static void pullToFloor(ServerPlayer player, int floor) {
        ServerLevel level = server.getLevel(Floors.key(floor));
        if (level == null) {
            player.sendSystemMessage(Component.literal("Floor " + floor + " dimension is missing"));
            return;
        }
        if (!TemplateFloorAdapter.generates(floor)) {
            player.sendSystemMessage(Component.literal("Floor " + floor + " has no generator"));
            return;
        }
        Vec3 arrival = TemplateFloorAdapter.prepareArrival(level, engine.arrivalSlotOf(player.getUUID()),
                engine.arrivalPlaceOf(player.getUUID()), engine.arrivalSlotsTaken(), engine.monstersPerRoom());
        TemplateFloorAdapter.gateLightOf(player.level()).ifPresent(light -> Passages.arriveOutOf(player, light));
        player.teleport(new TeleportTransition(level, arrival, Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING));
    }

    static void start(MinecraftServer starting) {
        server = starting;
        TemplateFloorAdapter.init(server);
        LootTables lootTables = LootTables.shipped();
        SafeRoomRules safeRoomRules = SafeRoomAdapter.loadRules();
        AudienceRules audienceRules = AudienceAdapter.loadRules();
        requireKnownContent(lootTables, safeRoomRules, audienceRules);
        CrawlSettings settings = SettingsFile.read();
        LOGGER.info("Crawl settings: {}", settings.describe());
        CrawlConfig config = settings.crawlConfig();
        ProgressionRules progressionRules = ProgressionAdapter.loadRules();
        Arsenal arsenal = Arsenal.shipped();
        save = new SaveAdapter(server, new TreeMap<>(SafeRoomAdapter.plannedDoors()).toString(), () -> engine.snapshot(),
                TemplateFloorAdapter::traces, SafeRoomAdapter::saveRooms, SafeRoomAdapter::resting);
        continueOrBegin(() -> planned(new CrawlEngine(save.clock(), config, DataFileHostLineSource.shipped(new Random()::nextInt),
                lootTables, new Random()::nextInt, settings.eliminationConfig(server.isSingleplayer()),
                safeRoomRules)
                .withAchievements(Achievements.shipped())
                .withFloorMap(FloorMapAdapter.config())
                .withProgression(progressionRules)
                .withSpells(SpellAdapter.rules())
                .withAudience(audienceRules)
                .withCallings(CallingAdapter.rules())
                .withRescue(arsenal.power(SetPower.Rescue.class))
                .withFeats(new FeatLog(arsenal))
                .withEndings()
                .withDifficulty(settings.difficulty())
                .withVermin(settings.vermin(), VerminKinds.shipped())
                .withHandbook(Handbook.shipped().write(settings, server.isSingleplayer(), progressionRules, SpellAdapter.rules()))
                .withNpcs(NpcAdapter.loadService())
                .withPets(NpcTypes.PET_RULES)));
        timerHud = new TimerHud(config.floorTimerTicks());
        elimination = new EliminationBridge(() -> server, e -> engine.handle(e), CrawlAdapter::apply);
        SafeRoomAdapter.deleteLeftovers(server, engine.safeRooms());
        engine.safeRooms().forEach(crawler -> SafeRoomAdapter.reopen(server, crawler));
        apply(engine.resume());
        LOGGER.info("Crawl engine ready");
    }

    private static void continueOrBegin(Supplier<CrawlEngine> newEngine) {
        switch (save.read().orElse(null)) {
            case null -> engine = newEngine.get();
            case SaveFormat.Reading.Unusable unusable -> beginAfterALostCrawl(unusable.reason(), newEngine);
            case SaveFormat.Reading.Whole whole -> {
                try {
                    save.continueAt(whole.save().now());
                    engine = newEngine.get();
                    engine.restore(whole.save().crawl());
                    TemplateFloorAdapter.restore(whole.save().floors());
                    LOGGER.info("The saved Crawl goes on");
                } catch (RuntimeException e) {
                    TemplateFloorAdapter.init(server);
                    beginAfterALostCrawl("it does not fit this version of the mod: " + e, newEngine);
                }
            }
        }
    }

    private static void beginAfterALostCrawl(String reason, Supplier<CrawlEngine> newEngine) {
        save.setAside(reason);
        save.continueAt(0);
        engine = newEngine.get().afterALostCrawl();
    }

    private static CrawlEngine planned(CrawlEngine planned) {
        SafeRoomAdapter.plannedDoors().forEach((floor, doors) -> {
            planned.handle(new Event.SafeRoomDoorsPlanned(floor, doors));
            LOGGER.info("Safe Room Doors reached the engine: floor {} count {}", floor, doors.size());
        });
        TemplateFloorAdapter.surveys().forEach((floor, tiles) -> planned.handle(new Event.FloorSurveyed(floor, tiles)));
        return planned;
    }

    private static void requireKnownContent(LootTables lootTables, SafeRoomRules safeRoomRules,
            AudienceRules audienceRules) {
        Factions factions = FactionMobs.factions();
        Bosses bosses = BossAdapter.loadBosses();
        ShopRules shops = ShopRules.shipped(NpcTypes.NPCS);
        ContentCheck.requireKnown(server.registryAccess(), new ContentReferences()
                .loot(lootTables, LootTables.files())
                .safeRoom(safeRoomRules, DataFile.read(SafeRoomAdapter.RULES_RESOURCE))
                .audience(audienceRules, DataFile.read(AudienceAdapter.RULES_RESOURCE))
                .callings(CallingAdapter.rules(), DataFile.read(CallingRules.RESOURCE))
                .factions(factions, FloorFile.FACTIONS.ofEveryFloor())
                .vermin(VerminKinds.shipped(), FloorFile.VERMIN.ofEveryFloor())
                .creatures(CreatureTypes.creatures(), FloorFile.CREATURES.ofEveryFloor())
                .bosses(bosses, FloorFile.BOSSES.ofEveryFloor())
                .dwellers(FloorSpec.ALL.stream().map(TemplateLibrary::shipped).toList(), FloorFile.TEMPLATES.ofEveryFloor())
                .goods(shops.goods(), FloorFile.SHOPS.ofEveryFloor())
                .add(ContentReference.Kind.SOUND, NpcTypes.NPCS.all().stream().map(Npc::voice), List.of(DataFile.read(Npcs.RESOURCE)))
                .add(ContentReference.Kind.SOUND, NpcTypes.PET_RULES.requiredSounds().stream(), List.of(DataFile.read(PetRules.RESOURCE)))
                .all());
        ContentCheck.requireFittingEnchantments(server.registryAccess(), lootTables);
        ContentCheck.requireFittingEnchantments(server.registryAccess(), "the shops", shops.goods());
    }

    static void everyoneLeaves() {
        if (engine != null) {
            List.copyOf(server.getPlayerList().getPlayers())
                    .forEach(player -> apply(engine.handle(new Event.CrawlerLeft(player.getUUID()))));
            save.saveEverything();
        }
    }

    static void stop() {
        if (timerHud != null) {
            timerHud.clear();
        }
        timerHud = null;
        TemplateFloorAdapter.clear();
        SafeRoomAdapter.clear();
        AidAdapter.clear();
        save = null;
        engine = null;
        server = null;
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (engine != null && event.getEntity() instanceof ServerPlayer player) {
            boolean roomIsGone = SafeRoomAdapter.leaveGoneRoom(server, player);
            if (roomIsGone || Floors.numberOf(player.level()).isPresent()) {
                apply(engine.handle(new Event.CrawlerFoundOnFloor(player.getUUID())));
            }
            apply(engine.handle(new Event.CrawlerNamed(player.getUUID(), player.getGameProfile().name())));
            if (server.isSingleplayer() && server.isPublished() && !server.isSingleplayerOwner(player.nameAndId())) {
                apply(engine.handle(new Event.CrawlerIsGuest(player.getUUID())));
            }
            TemplateFloorAdapter.floorWithAKeptPlace(player)
                    .ifPresent(floor -> apply(engine.handle(new Event.PlaceKept(player.getUUID(), floor))));
            apply(engine.handle(new Event.CrawlerJoined(player.getUUID())));
        }
    }

    private static void onPlayerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        if (engine != null && event.getEntity() instanceof ServerPlayer player
                && isOutside(player.level().dimension())) {
            apply(engine.handle(new Event.CrawlerRespawnedOutside(player.getUUID())));
        }
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (engine != null && event.getEntity() instanceof ServerPlayer player) {
            apply(engine.handle(new Event.CrawlerLeft(player.getUUID())));
            PetAdapter.dismiss(server, player.getUUID());
            timerHud.remove(player.getUUID());
            save.saveEverything();
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        if (engine != null) {
            save.allPlayersSaved();
            apply(engine.tick());
            TemplateFloorAdapter.tick(server, e -> apply(engine.handle(e)), engine::stairwellSign, engine.monstersPerRoom());
            SafeRoomAdapter.tick(server);
            PetAdapter.tick(server, engine::pet);
            BossAdapter.tick(server, e -> apply(engine.handle(e)));
            FloorMapAdapter.tick(server, engine::areMates, e -> apply(engine.handle(e)));
            VerminAdapter.tick(server, TemplateFloorAdapter::hauntsOn, e -> apply(engine.handle(e)));
            TemplateFloorAdapter.callTrains(server, NightTrain::depart);
            TemplateFloorAdapter.chill(server);
            save.tick();
        }
    }

    private static void dropCrate(Effect.DropSponsorCrate drop) {
        ServerPlayer player = server.getPlayerList().getPlayer(drop.crawler());
        if (player != null) {
            TemplateFloorAdapter.layoutFor(player.level()).ifPresent(layout -> AudienceAdapter.drop(player, drop, layout,
                    BossAdapter.bossCells(Floors.numberOf(player.level()).orElseThrow()), e -> apply(engine.handle(e))));
        }
    }

    private static void react(Effect.HouseReacts house) {
        ServerPlayer player = server.getPlayerList().getPlayer(house.crawler());
        if (player != null) {
            TemplateFloorAdapter.layoutFor(player.level()).flatMap(layout -> layout.cellAt(player.getX(), player.getZ()))
                    .ifPresent(cell -> Spectators.react(player, cell, house.reaction()));
        }
    }

    private static void apply(List<Effect> effects) {
        save.noticed(effects);
        for (Effect effect : effects) {
            if (elimination != null && elimination.applyEffect(effect)) {
                continue;
            }
            switch (effect) {
                case Effect.HostSays says -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(says.crawler());
                    if (player != null) {
                        HostChat.announce(player, says.line());
                    }
                }
                case Effect.PartyInvitation invitation -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(invitation.crawler());
                    if (player != null) {
                        PartyAdapter.invite(player, invitation);
                    }
                }
                case Effect.ShowParty show -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(show.crawler());
                    if (player != null) {
                        PartyAdapter.show(player, show);
                    }
                }
                case Effect.HintAtParties hint -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(hint.crawler());
                    if (player != null) {
                        PartyAdapter.hint(player);
                    }
                }
                case Effect.PartySays said -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(said.crawler());
                    if (player != null) {
                        PartyAdapter.chat(player, said);
                    }
                }
                case Effect.ReleaseVermin release -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(release.crawler());
                    if (player != null) {
                        TemplateFloorAdapter.hauntsOn(player.level()).ifPresent(haunts ->
                                VerminAdapter.release(player, release.pack(), haunts, e -> apply(engine.handle(e))));
                    }
                }
                case Effect.ShowTimer timer -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(timer.crawler());
                    if (player != null) {
                        timerHud.show(player, timer.remainingTicks());
                    }
                }
                case Effect.HideTimer hide -> timerHud.remove(hide.crawler());
                case Effect.BeginAnew ignored -> apply(engine.handle(new Event.ApocalypseCommanded()));
                case Effect.OpenStairwells open -> TemplateFloorAdapter.openStairwells(server, open.floor());
                case Effect.SealStairwells seal -> TemplateFloorAdapter.sealStairwells(server, seal.floor());
                case Effect.StairwellSealed sealed -> StairwellAdapter.sealed(server, sealed);
                case Effect.ShowEnding ending -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(ending.crawler());
                    if (player != null) {
                        EndingAdapter.show(player, ending.show(), TemplateFloorAdapter.layoutFor(player.level()));
                    }
                }
                case Effect.Collapse collapse -> StairwellAdapter.collapse(server, collapse);
                case Effect.ShowWinScreen win -> WinAdapter.showWinScreen(server, win);
                case Effect.TellOfAWin told -> WinAdapter.tell(server, told);
                case Effect.EndTheSeason end -> WinAdapter.endTheSeason(server, end);
                case Effect.GiveLootBox box -> LootBoxAdapter.give(server, box);
                case Effect.ConsumeLootBox consume -> LootBoxAdapter.consume(server, consume);
                case Effect.LootBoxOpening opening -> LootBoxAdapter.open(server, opening);
                case Effect.RevealPrize reveal -> LootBoxAdapter.reveal(server, reveal);
                case Effect.HandOutPrizes rest -> LootBoxAdapter.handOut(server, rest);
                case Effect.LootBoxBursts bursts -> LootBoxAdapter.burst(server, bursts);
                case Effect.GrantLoot grant -> LootBoxAdapter.grant(server, grant);
                case Effect.EnterSafeRoom enter -> SafeRoomAdapter.enter(server, enter);
                case Effect.OfferSafeRooms offer -> SafeRoomAdapter.offer(server, offer);
                case Effect.HandOverSafeRoomContents handOver -> SafeRoomAdapter.handOver(server, handOver);
                case Effect.DeleteSafeRoom delete -> SafeRoomAdapter.delete(server, delete);
                case Effect.DiscardFloor discard -> TemplateFloorAdapter.discard(server, discard.floor());
                case Effect.ExitSafeRoom exit -> SafeRoomAdapter.exit(server, exit);
                case Effect.StartSafeRoomRegeneration start -> SafeRoomAdapter.startRegeneration(server, start);
                case Effect.StopSafeRoomRegeneration stop -> SafeRoomAdapter.stopRegeneration(server, stop);
                case Effect.RevealMapCells reveal -> FloorMapAdapter.reveal(server, reveal);
                case Effect.ShowMapTerrain show -> FloorMapAdapter.showTerrain(server, show);
                case Effect.PaintMapArea paint -> FloorMapAdapter.paint(server, paint);
                case Effect.ShowMapDoors show -> FloorMapAdapter.showDoors(server, show);
                case Effect.ShowFloorMap show -> FloorMapAdapter.show(server, show);
                case Effect.HideFloorMap hide -> FloorMapAdapter.hide(server, hide);
                case Effect.UpdateMapDots dots -> FloorMapAdapter.showDots(server, dots);
                case Effect.ShowCharacterSheet show -> ProgressionAdapter.show(server, show);
                case Effect.ClearCharacterSheet clear -> ProgressionAdapter.clear(server, clear);
                case Effect.DropCoins drop -> NpcAdapter.dropCoins(server, drop);
                case Effect.GiveCoins give -> NpcAdapter.giveCoins(server, give);
                case Effect.NpcSays says -> NpcAdapter.say(server, says);
                case Effect.ShowShop show -> NpcAdapter.showShop(server, show, goods -> LootBoxAdapter.stackFor(server, goods));
                case Effect.CloseShop close -> NpcAdapter.closeShop(server, close);
                case Effect.TakeCoins take -> NpcAdapter.takeCoins(server, take);
                case Effect.HandGoods goods -> LootBoxAdapter.handItems(server, goods.crawler(), List.of(goods.goods()));
                case Effect.GiveHandbook give -> HandbookAdapter.give(server, give);
                case Effect.ShowHandbook show -> HandbookAdapter.show(server, show);
                case Effect.ConsumePetEgg consume -> PetAdapter.consumeEgg(server, consume);
                case Effect.ShowPet show -> PetAdapter.show(server, show);
                case Effect.DismissPet dismiss -> PetAdapter.dismiss(server, dismiss.crawler());
                case Effect.CastSpell cast -> SpellAdapter.cast(server, cast, e -> apply(engine.handle(e)));
                case Effect.SpellRefused refused -> SpellAdapter.refuse(server, refused);
                case Effect.TomeStudied studied -> SpellAdapter.study(server, studied);
                case Effect.SpellRankedUp up -> SpellAdapter.rankUp(server, up);
                case Effect.ShowSpellbook show -> SpellAdapter.show(server, show);
                case Effect.ClearSpellbook clear -> SpellAdapter.clear(server, clear);
                case Effect.ShowCalling show -> CallingAdapter.show(server, show);
                case Effect.CallingBegins begins -> CallingAdapter.begin(server, begins);
                case Effect.CallingGrows grows -> CallingAdapter.grow(server, grows);
                case Effect.PayInBlood pay -> CallingAdapter.payInBlood(server, pay);
                case Effect.PassiveStrikes strikes -> CallingAdapter.strike(server, strikes);
                case Effect.ShowAudience show -> AudienceAdapter.show(server, show);
                case Effect.ClearAudience clear -> AudienceAdapter.clear(server, clear);
                case Effect.HouseReacts house -> react(house);
                case Effect.DropSponsorCrate drop -> dropCrate(drop);
                case Effect.OpenSponsorCrate open -> AudienceAdapter.open(server, open);
                case Effect.RefuseSponsorCrate refuse -> AudienceAdapter.refuse(server, refuse);
                case Effect.ServeBuffet buffet -> LootBoxAdapter.handItems(server, buffet.crawler(), buffet.items());
                case Effect.PullToFloor pull -> TemplateFloorAdapter.whenRebuilt(server, pull.floor(),
                        () -> pullToFloor(pull.crawler(), pull.floor()));
                default -> {}
            }
        }
    }
}
