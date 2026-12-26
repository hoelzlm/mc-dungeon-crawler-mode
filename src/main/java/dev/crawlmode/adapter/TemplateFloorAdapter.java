package dev.crawlmode.adapter;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import dev.crawlmode.backlot.SetChanges;
import dev.crawlmode.cold.BlastFreezer;
import dev.crawlmode.engine.Event;
import dev.crawlmode.engine.boss.Bosses;
import dev.crawlmode.engine.faction.FactionAreas;
import dev.crawlmode.engine.faction.Fallen;
import dev.crawlmode.engine.faction.SpawnPlanner;
import dev.crawlmode.engine.floorgen.ArrivalGuard;
import dev.crawlmode.engine.floorgen.ArrivalPlanner;
import dev.crawlmode.engine.floorgen.Cell;
import dev.crawlmode.engine.floorgen.CellPos;
import dev.crawlmode.engine.floorgen.Entrance;
import dev.crawlmode.engine.floorgen.FloorLayout;
import dev.crawlmode.engine.floorgen.FloorSpec;
import dev.crawlmode.engine.floorgen.FloorStyle;
import dev.crawlmode.engine.floorgen.FloorTemplate;
import dev.crawlmode.engine.floorgen.GateLook;
import dev.crawlmode.engine.floorgen.GenerationPlanner;
import dev.crawlmode.engine.floorgen.PlayerBlock;
import dev.crawlmode.engine.floorgen.SafeRoomDoorPlanner;
import dev.crawlmode.engine.floorgen.SpawnPoint;
import dev.crawlmode.engine.floorgen.TemplateLibrary;
import dev.crawlmode.engine.floorgen.TraderPlanner;
import dev.crawlmode.engine.floorgen.TraderSpot;
import dev.crawlmode.engine.map.MapSurvey;
import dev.crawlmode.engine.map.MapTile;
import dev.crawlmode.engine.map.Material;
import dev.crawlmode.engine.npc.Npc;
import dev.crawlmode.engine.save.FloorTraces;
import dev.crawlmode.engine.stairwell.StairwellSign;
import dev.crawlmode.engine.train.Timetable;
import dev.crawlmode.engine.train.TrainLine;
import dev.crawlmode.engine.train.TrainLines;
import dev.crawlmode.engine.train.TrainRun;
import dev.crawlmode.engine.vermin.Haunts;
import dev.crawlmode.finale.FootlightRows;
import dev.crawlmode.finale.Spectators;
import dev.crawlmode.npc.NpcTypes;
import dev.crawlmode.stairwell.Stairwells;
import dev.crawlmode.template.TemplateBlocks;
import dev.crawlmode.water.Aquarium;
import dev.crawlmode.water.Tides;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import org.slf4j.Logger;

final class TemplateFloorAdapter {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int RADIUS_CELLS = 3;
    static final int CELLS_PER_TICK = 2;
    private static final int SPAWN_RADIUS_CELLS = 1;
    private static final int DEEPEST_DROP = 4;


    private static final class FloorState {
        private final FloorSpec spec;
        private final FloorLayout layout;
        private final FactionAreas areas;
        private final long seed;
        private final List<TraderSpot> traders;
        private final Set<BlockPos> placed = new HashSet<>();
        private final Tides tides;
        private SetChanges setChanges;
        private List<TrainLine> trainLines = List.of();
        private FootlightRows footlights;
        private List<Cell> heated = List.of();
        private final Fallen fallen = new Fallen();
        private final Stairwells stairwells;
        private final List<SpawnPoint> arrivals;
        private final Set<Integer> quiet = new HashSet<>();
        private final Haunts haunts;
        private List<Integer> told = List.of();

        FloorState(FloorSpec spec, FloorLayout layout, FactionAreas areas, long seed, GateLook gate, List<SpawnPoint> arrivals, Haunts haunts) {
            this.haunts = haunts;
            this.arrivals = arrivals;
            this.stairwells = new Stairwells(layout, gate, TemplateFloorAdapter::state);
            this.spec = spec;
            this.layout = layout;
            this.areas = areas;
            this.seed = seed;
            this.tides = new Tides(layout);
            this.traders = TraderPlanner.plan(layout, NpcTypes.NPCS.villageTraders().stream().map(Npc::id).toList());
        }

        FloorSpec spec() {
            return spec;
        }

        FloorLayout layout() {
            return layout;
        }

        FactionAreas areas() {
            return areas;
        }

        long seed() {
            return seed;
        }

        List<TraderSpot> traders() {
            return traders;
        }

        SetChanges setChanges() {
            return setChanges;
        }

        void setSetChanges(SetChanges changes) {
            setChanges = changes;
        }

        Tides tides() {
            return tides;
        }

        Set<BlockPos> placed() {
            return placed;
        }

        List<TrainLine> trainLines() {
            return trainLines;
        }

        void setTrainLines(List<TrainLine> lines) {
            trainLines = lines;
        }

        Optional<FootlightRows> footlights() {
            return Optional.ofNullable(footlights);
        }

        void setFootlights(FootlightRows rows) {
            footlights = rows;
        }

        List<Cell> heated() {
            return heated;
        }

        void setHeated(List<Cell> cells) {
            heated = cells;
        }

        Fallen fallen() {
            return fallen;
        }

        Stairwells stairwells() {
            return stairwells;
        }

        SpawnPoint arrival(int slot) {
            return arrivals.get(slot % arrivals.size());
        }

        List<SpawnPoint> keepQuiet(Set<Integer> slots) {
            return slots.stream().filter(quiet::add).map(this::arrival).toList();
        }

        Optional<Double> stocked(Set<CellPos> lairs, int perRoom) {
            List<Integer> now = List.of(quiet.size(), perRoom);
            if (now.equals(told)) {
                return Optional.empty();
            }
            told = now;
            return Optional.of(SpawnPlanner.abundance(lairs, guard(), perRoom));
        }

        Haunts haunts() {
            return haunts.awayFrom(quiet.stream().map(this::arrival).map(SpawnPoint::cell).toList());
        }

        ArrivalGuard guard() {
            return new ArrivalGuard(layout, quiet.stream().map(this::arrival).toList());
        }
    }

    private static final Map<Integer, FloorState> FLOORS = new HashMap<>();
    private static final Map<String, BlockState> STATES = new HashMap<>();

    private TemplateFloorAdapter() {}

    private static Optional<FloorState> stateOf(Level level) {
        return Floors.lookup(level, FLOORS);
    }

    static boolean generates(int floor) {
        return FLOORS.containsKey(floor);
    }

    static void whenRebuilt(MinecraftServer server, int floor, Runnable arrival) {
        if (generates(floor)) {
            arrival.run();
        } else {
            server.schedule(new TickTask(server.getTickCount(), arrival));
        }
    }

    static boolean isPlacedByACrawler(Level level, BlockPos at) {
        return stateOf(level).filter(floor -> floor.placed().contains(at)).isPresent();
    }

    private static void remember(BlockEvent.EntityPlaceEvent event) {
        List<BlockSnapshot> replaced = event instanceof BlockEvent.EntityMultiPlaceEvent several
                ? several.getReplacedBlockSnapshots() : List.of(event.getBlockSnapshot());
        if (event.getEntity() instanceof ServerPlayer crawler) {
            stateOf(crawler.level()).ifPresent(floor -> replaced.stream().filter(before -> before.getState().canBeReplaced())
                    .forEach(before -> floor.placed().add(before.getPos().immutable())));
        }
    }

    static void register(Consumer<Event> events) {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, TemplateFloorAdapter::remember);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDeathEvent event) ->
                stateOf(event.getEntity().level()).ifPresent(floor -> floor.fallen().died(event.getEntity().entityTags())));
        NeoForge.EVENT_BUS.addListener((BreakBlockEvent event) -> {
            BlockPos p = event.getPos();
            Level level = event.getPlayer().level();
            if (stateOf(level).filter(f -> isStructure(level, f, p)
                    || BossAdapter.isClosedGateBlock(f.spec().floor(), p.getX(), p.getY(), p.getZ())).isPresent()) {
                event.setCanceled(true);
                event.setNotifyClient(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate event) -> {
            stateOf(event.getLevel()).ifPresent(f -> event.getAffectedBlocks().removeIf(p -> isStructure(event.getLevel(), f, p)
                    || BossAdapter.isClosedGateBlock(f.spec().floor(), p.getX(), p.getY(), p.getZ())));
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            BlockPos p = event.getPos();
            if (stateOf(event.getLevel()).filter(f -> f.layout().isStairwellGate(p.getX(), p.getY(), p.getZ())).isPresent()) {
                event.setCanceled(true);
                if (!event.getLevel().isClientSide() && event.getHand() == InteractionHand.MAIN_HAND
                        && stateOf(event.getLevel()).filter(f -> f.stairwells().areSealed()).isPresent()) {
                    events.accept(new Event.StairwellUsed(event.getEntity().getUUID()));
                }
            }
        });
    }

    private static boolean isStructure(Level level, FloorState floor, BlockPos at) {
        return floor.layout().isProtected(at.getX(), at.getY(), at.getZ())
                && !(level instanceof ServerLevel server && !floor.setChanges().isScenery(server, at));
    }

    static void deleteLeftovers(MinecraftServer server) {
        for (FloorSpec spec : FloorSpec.ALL) {
            try {
                DynamicLevels.deleteFolder(server, Floors.key(spec.floor()));
            } catch (ReflectiveOperationException | IOException | RuntimeException e) {
                LOGGER.error("Could not delete leftover Floor {} folder", spec.floor(), e);
            }
        }
    }

    static void init(MinecraftServer server) {
        for (FloorSpec spec : FloorSpec.ALL) {
            initFloor(server, spec);
        }
    }

    static Map<Integer, FloorTraces> traces() {
        Map<Integer, FloorTraces> traces = new TreeMap<>();
        FLOORS.forEach((floor, state) -> traces.put(floor, new FloorTraces(BossAdapter.snapshot(floor), state.fallen().snapshot())));
        return traces;
    }

    static void restore(Map<Integer, FloorTraces> traces) {
        traces.forEach((floor, saved) -> {
            FLOORS.get(floor).fallen().restore(saved.monsters());
            BossAdapter.restore(floor, saved.bosses());
        });
    }

    static Optional<Integer> gateLightOf(Level level) {
        return stateOf(level).map(floor -> floor.stairwells().light());
    }

    static void openStairwells(MinecraftServer server, int floor) {
        withStairwells(server, floor, Stairwells::open);
    }

    static void sealStairwells(MinecraftServer server, int floor) {
        withStairwells(server, floor, Stairwells::seal);
    }

    private interface StairwellChange {
        void apply(Stairwells stairwells, Optional<ServerLevel> level, Predicate<CellPos> isBuilt);
    }

    private static void withStairwells(MinecraftServer server, int floor, StairwellChange change) {
        FloorState state = FLOORS.get(floor);
        ServerLevel level = server.getLevel(Floors.key(floor));
        if (state != null) {
            change.apply(state.stairwells(), Optional.ofNullable(level), cell -> built(level, cell));
        }
    }

    static void discard(MinecraftServer server, int floor) {
        FloorSpec.forFloor(floor).ifPresent(spec -> {
            FloorState state = FLOORS.remove(floor);
            BossAdapter.discard(floor);
            ServerLevel old = server.getLevel(Floors.key(floor));
            if (old == null) {
                initFloor(server, spec);
                return;
            }
            DynamicLevels.evacuate(server, old);
            if (state == null || !built(old, spawnCell(state))) {
                initFloor(server, spec);
                return;
            }
            server.schedule(new TickTask(server.getTickCount(), () -> rebuild(server, spec, old)));
        });
    }

    private static void rebuild(MinecraftServer server, FloorSpec spec, ServerLevel old) {
        try {
            DynamicLevels.remove(server, old);
            DynamicLevels.create(server, old.dimension(), old, old.getSeed());
        } catch (ReflectiveOperationException | IOException | RuntimeException e) {
            LOGGER.error("Could not rebuild Floor {}", spec.floor(), e);
        }
        initFloor(server, spec);
    }

    private static CellPos spawnCell(FloorState state) {
        return state.layout().spawn().cell();
    }

    private static void initFloor(MinecraftServer server, FloorSpec spec) {
        TemplateLibrary library = TemplateLibrary.shipped(spec);
        for (var templates : List.of(library.rooms(), library.corridors(), library.villages(), library.stairwellRooms())) {
            templates.forEach(t -> t.paletteBlocks().forEach(TemplateFloorAdapter::state));
        }
        long seed = spec.seedFor(server.overworld().getSeed());
        FloorLayout layout = FloorLayout.generate(seed, library, spec);
        FactionAreas areas = FactionAreas.assign(FactionMobs.factions().forFloor(spec.floor()), layout.areaCount());
        BossAdapter.init(spec.floor(), layout, areas, seed);
        List<Entrance> entrances = SafeRoomDoorPlanner.plan(spec.floor(), layout, BossAdapter.bossCells(spec.floor()));
        Set<CellPos> taken = new HashSet<>(BossAdapter.bossCells(spec.floor()));
        entrances.forEach(entrance -> taken.add(entrance.door().cell()));
        FloorStyle style = FloorStyle.shipped(spec);
        FloorLayout built = layout.with(entrances, style);
        FloorState state = new FloorState(spec, built, areas, seed, style.gate(), ArrivalPlanner.plan(layout, taken),
                new Haunts(built, BossAdapter.bossCells(spec.floor()), Set.of(), entrances.stream().map(Entrance::door).toList()));
        state.layout().cells().forEach(cell -> cell.template().paletteBlocks().forEach(TemplateFloorAdapter::state));
        FLOORS.put(spec.floor(), state);
        state.setSetChanges(new SetChanges(state.layout().cells(), BossAdapter.bossCells(spec.floor()), TemplateFloorAdapter::state));
        state.setTrainLines(TrainLines.through(layout.cells(), BossAdapter.bossCells(spec.floor())));
        state.setFootlights(new FootlightRows(layout, BossAdapter.bossCells(spec.floor())));
        state.setHeated(state.layout().cells().stream().filter(cell -> !cell.template().heaters().isEmpty()
                && !BossAdapter.bossCells(spec.floor()).contains(cell.pos())).toList());
        SafeRoomAdapter.plan(spec.floor(), entrances.stream().map(Entrance::door).toList());
    }

    static void clear() {
        FLOORS.clear();
        BossAdapter.clear();
        FactionMobs.clear();
        STATES.clear();
    }

    static Optional<Haunts> hauntsOn(Level level) {
        return stateOf(level).map(FloorState::haunts);
    }

    static boolean isLair(Level level, double x, double z) {
        return Floors.numberOf(level).stream().anyMatch(floor ->
                BossAdapter.bossCells(floor).contains(CellPos.containing((int) Math.floor(x), (int) Math.floor(z))));
    }

    static Optional<FloorLayout> layoutFor(Level level) {
        return stateOf(level).map(FloorState::layout);
    }

    static Map<Integer, List<MapTile>> surveys() {
        Map<Integer, List<MapTile>> surveys = new HashMap<>();
        FLOORS.forEach((floor, state) -> surveys.put(floor, state.layout().cells().stream()
                .map(cell -> MapSurvey.of(cell, id -> materialOf(state(id)))).toList()));
        return surveys;
    }

    private static Material materialOf(BlockState state) {
        if (state.getFluidState().is(FluidTags.WATER)) {
            return Material.WATER;
        }
        if (state.is(BlockTags.STAIRS) || state.is(BlockTags.SLABS)) {
            return Material.STEP;
        }
        if (state.is(Blocks.GRASS_BLOCK)) {
            return Material.TURF;
        }
        return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? Material.OPEN : Material.SOLID;
    }

    static Optional<Integer> floorWithAKeptPlace(ServerPlayer crawler) {
        ServerLevel level = crawler.level();
        BlockPos at = crawler.blockPosition();
        CellPos cell = CellPos.containing(at.getX(), at.getZ());
        return stateOf(level).filter(floor -> crawler.isAlive() && floor.layout().cell(cell).isPresent() && built(level, cell)
                && level.noCollision(crawler) && hasGroundBelow(level, at) && !othersFightIn(level, cell, crawler))
                .map(floor -> floor.spec().floor());
    }

    private static boolean hasGroundBelow(ServerLevel level, BlockPos at) {
        return IntStream.rangeClosed(1, DEEPEST_DROP).mapToObj(at::below)
                .anyMatch(below -> !level.getBlockState(below).getCollisionShape(level, below).isEmpty());
    }

    private static boolean othersFightIn(ServerLevel level, CellPos cell, ServerPlayer crawler) {
        AABB room = new AABB(cell.originX(), level.getMinY(), cell.originZ(),
                cell.originX() + FloorTemplate.SIZE, level.getMaxY(), cell.originZ() + FloorTemplate.SIZE);
        return !level.getEntitiesOfClass(Mob.class, room, mob -> mob.isAlive()
                        && mob.entityTags().stream().anyMatch(tag -> tag.startsWith(Bosses.MOB_TAG))).isEmpty()
                && !level.getEntitiesOfClass(ServerPlayer.class, room, other -> other != crawler && other.isAlive() && !other.isSpectator()).isEmpty();
    }

    static Vec3 arrivalOn(ServerLevel level, int slot, int place) {
        FloorState floor = stateOf(level).orElseThrow();
        List<SpawnPoint> places = ArrivalPlanner.placesAround(floor.layout(), floor.arrival(slot));
        SpawnPoint spawn = places.get(place % places.size());
        return Vec3.atBottomCenterOf(new BlockPos(spawn.x(), spawn.y(), spawn.z()));
    }

    static Vec3 prepareArrival(ServerLevel level, int slot, int place, Set<Integer> taken, int perRoom) {
        FloorState floor = stateOf(level).orElseThrow();
        SpawnPoint spawn = floor.arrival(slot);
        FactionMobs.sendAwayFrom(level, new ArrivalGuard(floor.layout(), floor.keepQuiet(taken)));
        for (CellPos pos : GenerationPlanner.cellsToBuild(floor.layout(), List.of(new PlayerBlock(spawn.x(), spawn.z())),
                SPAWN_RADIUS_CELLS, p -> built(level, p), Integer.MAX_VALUE)) {
            build(level, floor, pos, perRoom);
        }
        return arrivalOn(level, slot, place);
    }

    static void tick(MinecraftServer server, Consumer<Event> events, IntFunction<Optional<StairwellSign>> signs, int perRoom) {
        Set<UUID> standing = new HashSet<>();
        for (FloorState floor : FLOORS.values()) {
            ServerLevel level = server.getLevel(Floors.key(floor.spec().floor()));
            if (level == null || level.players().isEmpty()) {
                continue;
            }
            for (ServerPlayer p : level.players()) {
                if (floor.layout().isStairwell(p.getBlockX(), p.getBlockY(), p.getBlockZ())) {
                    standing.add(p.getUUID());
                }
            }
            List<PlayerBlock> players = level.players().stream()
                    .map((ServerPlayer p) -> new PlayerBlock(p.getBlockX(), p.getBlockZ())).toList();
            for (CellPos pos : GenerationPlanner.cellsToBuild(floor.layout(), players, RADIUS_CELLS, p -> built(level, p), CELLS_PER_TICK)) {
                build(level, floor, pos, perRoom);
            }
            floor.stocked(BossAdapter.bossCells(floor.spec().floor()), perRoom)
                    .ifPresent(share -> events.accept(new Event.FloorStocked(floor.spec().floor(), share)));
            floor.stairwells().tick(level, cell -> built(level, cell), signs.apply(floor.spec().floor()));
            floor.tides().tick(level);
            floor.footlights().ifPresent(rows -> rows.tick(level));
            floor.setChanges().tick(level);
        }
        events.accept(new Event.LandingsScanned(standing));
    }

    static void callTrains(MinecraftServer server, BiConsumer<ServerLevel, TrainRun> departure) {
        FLOORS.forEach((floor, state) -> {
            ServerLevel level = server.getLevel(Floors.key(floor));
            if (level != null && !level.players().isEmpty()) {
                state.trainLines().stream()
                        .filter(line -> Timetable.isCalledAt(line, level.getGameTime()) && isFree(floor, line))
                        .forEach(line -> departure.accept(level, Timetable.next(line, level.getGameTime())));
            }
        });
    }

    static void chill(MinecraftServer server) {
        FLOORS.forEach((floor, state) -> {
            ServerLevel level = server.getLevel(Floors.key(floor));
            if (level != null && !level.players().isEmpty()) {
                state.heated().forEach(cell -> BlastFreezer.tick(level, cell.pos(), cell.template().heaters()));
            }
        });
    }

    private static boolean isFree(int floor, TrainLine line) {
        int middle = FloorTemplate.SIZE / 2;
        return line.cells().stream().noneMatch(cell -> BossAdapter.isClosedGateBlock(floor,
                cell.originX() + middle, FloorLayout.FLOOR_Y + 1, cell.originZ() + middle));
    }

    private static boolean built(ServerLevel level, CellPos pos) {
        return !level.getBlockState(new BlockPos(pos.x() * 16, FloorLayout.FLOOR_Y, pos.z() * 16)).isAir();
    }

    private static void build(ServerLevel level, FloorState floor, CellPos pos, int perRoom) {
        Cell cell = floor.layout().cell(pos).orElseThrow();
        FloorTemplate template = cell.template();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = -template.depth(); y < template.height(); y++) {
            for (int z = 0; z < FloorTemplate.SIZE; z++) {
                for (int x = 0; x < FloorTemplate.SIZE; x++) {
                    var block = template.blockAt(x, y, z, cell.open());
                    if (block.isPresent()) {
                        at.set(pos.x() * 16 + x, FloorLayout.FLOOR_Y + y, pos.z() * 16 + z);
                        TemplateBlocks.write(level, at, state(block.get().blockId()));
                    }
                }
            }
        }
        floor.tides().onCellBuilt(pos);
        floor.setChanges().onCellBuilt(pos);
        Aquarium.stock(level, cell);
        Spectators.seat(level, cell);
        FactionMobs.spawnAll(level, pos, SpawnPlanner.forCell(cell, floor.areas(), BossAdapter.bossCells(floor.spec().floor()),
                floor.guard(), perRoom, FactionMobs::bodyOf, floor.seed()), floor.fallen());
        BossAdapter.onCellBuilt(level, floor.spec().floor(), cell);
        floor.stairwells().onCellBuilt(level, pos);
        for (TraderSpot spot : floor.traders()) {
            if (spot.cell().equals(pos)) {
                NpcAdapter.spawn(level, spot.trader(), new BlockPos(spot.x(), spot.y(), spot.z()), 0F);
            }
        }
    }

    private static BlockState state(String id) {
        return STATES.computeIfAbsent(id, k -> {
            try {
                return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, k, false).blockState();
            } catch (CommandSyntaxException e) {
                throw new IllegalStateException("Bad block in a Floor template: " + k, e);
            }
        });
    }
}
