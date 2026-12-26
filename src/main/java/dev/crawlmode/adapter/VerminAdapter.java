package dev.crawlmode.adapter;

import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.creature.CrawlCreature;
import dev.crawlmode.engine.Event;
import dev.crawlmode.engine.floorgen.CellPos;
import dev.crawlmode.engine.vermin.Encounters;
import dev.crawlmode.engine.vermin.Haunts;
import dev.crawlmode.engine.vermin.Lookout;
import dev.crawlmode.engine.vermin.Pack;
import dev.crawlmode.engine.vermin.Walk;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

final class VerminAdapter {
    private static final double A_THRESHOLD = 0.5;
    private static final double A_BLOCK = 1;
    private static final int DEEPEST_STEP = 2;
    private static final int PLACES_TRIED = 16;
    private static final double SIGHT = 64;
    private static final double AT_THE_FEET = 0.2;
    private static final double AT_THE_HEAD = 1.2;
    private static final double WELL_BEHIND = -0.25;
    private static final int STANDS_APART = 3;

    private VerminAdapter() {}

    static void tick(MinecraftServer server, Function<ServerLevel, Optional<Haunts>> floors, Consumer<Event> events) {
        int turn = server.getTickCount() % Encounters.LOOKS_EVERY_TICKS;
        for (ServerLevel level : server.getAllLevels()) {
            floors.apply(level).ifPresent(haunts -> {
                List<ServerPlayer> crawlers = level.players().stream().filter(player -> !player.isSpectator() && player.isAlive()).toList();
                if (turn == 0) {
                    verminOn(level).stream().filter(mob -> isForgotten(mob, crawlers, haunts)).forEach(Entity::discard);
                }
                crawlers.stream().filter(crawler -> Math.floorMod(crawler.getUUID().hashCode(), Encounters.LOOKS_EVERY_TICKS) == turn)
                        .forEach(crawler -> events.accept(new Event.VerminLookedFor(crawler.getUUID(), lookout(crawler, haunts))));
            });
        }
    }

    static List<? extends CrawlCreature> verminOn(ServerLevel level) {
        return level.getEntities(EntityTypeTest.forClass(CrawlCreature.class), mob -> mob.isAlive() && Allegiance.isVermin(mob));
    }

    private static boolean isForgotten(CrawlCreature mob, List<ServerPlayer> crawlers, Haunts haunts) {
        double farthest = mob.getTarget() == null && haunts.isBeforeADoor(mob.getBlockX(), mob.getBlockZ())
                ? Haunts.CLOSEST : Encounters.FORGOTTEN_BEYOND;
        return crawlers.stream().noneMatch(crawler -> crawler.distanceTo(mob) <= farthest);
    }

    private static Lookout lookout(ServerPlayer crawler, Haunts haunts) {
        List<? extends CrawlCreature> vermin = verminOn(crawler.level());
        boolean fighting = !crawler.level().getEntitiesOfClass(Mob.class, crawler.getBoundingBox().inflate(Encounters.NEAR / 2),
                mob -> mob.isAlive() && mob.getTarget() == crawler).isEmpty();
        return new Lookout(crawler.getBlockX(), crawler.getBlockY(), crawler.getBlockZ(), fighting,
                haunts.shelter(crawler.getBlockX(), crawler.getBlockZ()),
                (int) vermin.stream().filter(mob -> mob.distanceTo(crawler) <= Encounters.NEAR).count(), vermin.size());
    }

    static void release(ServerPlayer crawler, Pack pack, Haunts haunts, Consumer<Event> events) {
        Set<CellPos> held = held(crawler);
        List<Mob> released = hidingPlace(crawler, haunts, held).map(place -> settle(crawler, pack, haunts, held, place)).orElse(List.of());
        events.accept(new Event.VerminReleased(crawler.getUUID(), released.size()));
    }

    private static List<Mob> settle(ServerPlayer crawler, Pack pack, Haunts haunts, Set<CellPos> held, Walk.Place hidden) {
        ServerLevel level = crawler.level();
        List<Mob> settled = new ArrayList<>();
        for (Walk.Place place : Walk.from(hidden.x(), hidden.y(), hidden.z(), STANDS_APART, (x, y, z) -> stepOnto(level, x, y, z))) {
            if (settled.size() < pack.number() && mayStandAt(level, haunts, held, place) && isOutOfSight(level, place, true)) {
                FactionMobs.spawnVermin(level, pack.kind(), place.x(), place.y(), place.z()).ifPresent(settled::add);
            }
        }
        settled.forEach(mob -> {
            if (mob instanceof CrawlCreature creature) {
                creature.prowlTowards(crawler);
            }
        });
        return settled;
    }

    private static Optional<Walk.Place> hidingPlace(ServerPlayer crawler, Haunts haunts, Set<CellPos> held) {
        ServerLevel level = crawler.level();
        BlockPos at = crawler.blockPosition();
        List<Walk.Place> places = new ArrayList<>(Walk.from(at.getX(), at.getY(), at.getZ(), Haunts.FARTHEST_WALK,
                (x, y, z) -> stepOnto(level, x, y, z)).stream()
                .filter(Haunts::isInReach).filter(place -> mayStandAt(level, haunts, held, place)).toList());
        Collections.shuffle(places, new Random(level.getRandom().nextLong()));
        List<Walk.Place> tried = places.stream().limit(PLACES_TRIED).toList();
        return tried.stream().filter(place -> isOutOfSight(level, place, false)).findFirst()
                .or(() -> tried.stream().filter(place -> isOutOfSight(level, place, true)).findFirst());
    }

    private static Set<CellPos> held(ServerPlayer crawler) {
        return crawler.level().getEntitiesOfClass(CrawlCreature.class, crawler.getBoundingBox().inflate(Encounters.NEAR),
                mob -> mob.isAlive() && !Allegiance.isVermin(mob)).stream().map(Entity::blockPosition)
                .map(at -> CellPos.containing(at.getX(), at.getZ())).collect(Collectors.toSet());
    }

    private static boolean mayStandAt(ServerLevel level, Haunts haunts, Set<CellPos> held, Walk.Place place) {
        return haunts.allow(place.x(), place.z(), held)
                && level.getFluidState(new BlockPos(place.x(), place.y(), place.z())).isEmpty()
                && level.isPositionEntityTicking(new BlockPos(place.x(), place.y(), place.z()));
    }

    private static boolean isOutOfSight(ServerLevel level, Walk.Place place, boolean behindTheirBacks) {
        Vec3 feet = new Vec3(place.x() + 0.5, place.y() + AT_THE_FEET, place.z() + 0.5);
        Vec3 head = feet.add(0, AT_THE_HEAD - AT_THE_FEET, 0);
        return level.players().stream().filter(player -> !player.isSpectator()).noneMatch(player -> {
            double away = player.position().distanceTo(feet);
            return away < Haunts.CLOSEST || away < SIGHT && !(behindTheirBacks && away >= Haunts.CLOSEST_BEHIND && isBehind(player, feet)) && (sees(level, player, feet) || sees(level, player, head));
        });
    }

    static boolean isBehind(ServerPlayer player, Vec3 at) {
        return Vec3.directionFromRotation(0, player.getYHeadRot()).dot(at.subtract(player.position()).multiply(1, 0, 1).normalize()) < WELL_BEHIND;
    }

    private static boolean sees(ServerLevel level, ServerPlayer player, Vec3 at) {
        return level.clip(new ClipContext(player.getEyePosition(), at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.MISS;
    }

    static OptionalInt stepOnto(ServerLevel level, int x, int fromY, int z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = fromY + 1; y >= fromY - DEEPEST_STEP; y--) {
            if (!isOpen(level, at.set(x, y, z)) || !isOpen(level, at.set(x, y + 1, z))) {
                if (y <= fromY) {
                    return OptionalInt.empty();
                }
                continue;
            }
            VoxelShape below = level.getBlockState(at.set(x, y - 1, z)).getCollisionShape(level, at);
            if (!below.isEmpty() && below.max(Direction.Axis.Y) > A_THRESHOLD
                    && below.max(Direction.Axis.Y) <= A_BLOCK) {
                return OptionalInt.of(y);
            }
        }
        return OptionalInt.empty();
    }

    private static boolean isOpen(ServerLevel level, BlockPos at) {
        VoxelShape shape = level.getBlockState(at).getCollisionShape(level, at);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= A_THRESHOLD;
    }
}
