package dev.crawlmode.gametest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

record FloorArena(GameTestHelper helper, ServerPlayer crawler, ServerLevel level, BlockPos origin) {
    private static final int HEIGHT = 150;
    private static final int SIZE = 14;
    private static final int TALL = 7;
    private static final int LOADED_AROUND = 4;
    private static final Vec3 START = new Vec3(2.5, 1, 6.5);
    private static final float EAST = -90;

    static FloorArena enter(GameTestHelper helper) {
        ServerPlayer crawler = MockCrawlers.join(helper);
        Crawls.apocalypse(helper.getLevel().getServer());
        FloorArena arena = new FloorArena(helper, crawler, crawler.level(), crawler.blockPosition().atY(HEIGHT));
        ChunkPos.rangeClosed(ChunkPos.containing(arena.origin), LOADED_AROUND)
                .forEach(chunk -> arena.level.getChunk(chunk.x(), chunk.z()));
        arena.level.getEntities((Entity) null, arena.space(), entity -> !(entity instanceof Player)).forEach(Entity::discard);
        for (BlockPos at : arena.box()) {
            arena.level.setBlock(at, (at.getY() == HEIGHT ? Blocks.STONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_ALL);
        }
        arena.place(crawler, START);
        return arena;
    }

    private Iterable<BlockPos> box() {
        return BlockPos.betweenClosed(origin, origin.offset(SIZE, TALL, SIZE));
    }

    boolean isAwake() {
        return Awake.at(helper, level, origin, origin.offset(SIZE, 0, SIZE));
    }

    private boolean ticks() {
        return Awake.ticks(level, origin, origin.offset(SIZE, 0, SIZE));
    }

    void requireAwake() {
        helper.assertTrue(isAwake(), "the Floor does not tick yet");
    }

    private AABB space() {
        return AABB.encapsulatingFullBlocks(origin, origin.offset(SIZE, TALL, SIZE)).inflate(SIZE);
    }

    ServerPlayer companion(double x, double z) {
        ServerPlayer companion = MockCrawlers.join(helper);
        place(companion, new Vec3(x, 1, z));
        return companion;
    }

    ServerPlayer caster(String spell) {
        ServerPlayer caster = companion(START.x, START.z);
        SpellGameTests.read(caster, spell);
        return caster;
    }

    void look(ServerPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setYHeadRot(yaw);
        player.setXRot(pitch);
    }

    private void place(ServerPlayer player, Vec3 at) {
        Vec3 spot = Vec3.atLowerCornerOf(origin).add(at);
        player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), EAST, 0, false);
        MockCrawlers.arrive(player);
        player.setYHeadRot(EAST);
    }

    Vec3 where(Entity entity) {
        return entity.position().subtract(Vec3.atLowerCornerOf(origin));
    }

    void set(int x, int y, int z, Block block) {
        level.setBlock(origin.offset(x, y, z), block.defaultBlockState(), Block.UPDATE_ALL);
    }

    Map<BlockPos, BlockState> blocks() {
        Map<BlockPos, BlockState> found = new HashMap<>();
        box().forEach(at -> found.put(at.immutable(), level.getBlockState(at)));
        return found;
    }

    <T extends Mob> T place(T mob, double x, double z) {
        mob.setPos(Vec3.atLowerCornerOf(origin).add(x, 1, z));
        level.addFreshEntity(mob);
        return mob;
    }

    Mob boss(double x, double z) {
        Mob boss = dummy(x, z);
        boss.addTag(SpellGameTests.ANY_BOSS);
        return boss;
    }

    Mob monster(double x, double z) {
        Mob monster = spawn(EntityTypes.HUSK, x, z);
        if (!ticks()) {
            monster.setNoAi(true);
            AtomicBoolean waiting = new AtomicBoolean(true);
            helper.onEachTick(() -> {
                if (waiting.get() && ticks()) {
                    waiting.set(false);
                    monster.setNoAi(false);
                }
            });
        }
        return monster;
    }

    Mob broadDummy(double x, double z) {
        Mob monster = spawn(EntityTypes.RAVAGER, x, z);
        monster.setNoAi(true);
        return monster;
    }

    Wolf pet(double x, double z) {
        Wolf wolf = spawn(EntityTypes.WOLF, x, z);
        wolf.setNoAi(true);
        wolf.tame(crawler);
        return wolf;
    }

    private <T extends Mob> T spawn(EntityType<T> type, double x, double z) {
        return place(type.create(level, EntitySpawnReason.COMMAND), x, z);
    }

    Mob dummy(double x, double z) {
        Mob monster = spawn(EntityTypes.HUSK, x, z);
        monster.setNoAi(true);
        return monster;
    }

    <T extends Entity> List<? extends T> all(EntityType<T> type) {
        return level.getEntities(type, entity -> true);
    }
}
