package dev.crawlmode.adapter;

import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.creature.Muster;
import dev.crawlmode.creature.Territory;
import dev.crawlmode.engine.boss.BossDef;
import dev.crawlmode.engine.boss.Bosses;
import dev.crawlmode.engine.faction.Factions;
import dev.crawlmode.engine.faction.Fallen;
import dev.crawlmode.engine.faction.GearSlot;
import dev.crawlmode.engine.faction.MobDef;
import dev.crawlmode.engine.faction.PlannedSpawn;
import dev.crawlmode.engine.faction.Rank;
import dev.crawlmode.engine.floorgen.ArrivalGuard;
import dev.crawlmode.engine.floorgen.CellPos;
import dev.crawlmode.engine.floorgen.SpawnPoint;
import dev.crawlmode.engine.space.Body;
import dev.crawlmode.engine.vermin.VerminKind;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

final class FactionMobs {
    private static final int MOST_STEPS_UP = 3;

    private static Factions factions;

    private FactionMobs() {}

    static Factions factions() {
        if (factions == null) {
            factions = Factions.shipped();
        }
        return factions;
    }

    static void clear() {
        factions = null;
    }

    static Body bodyOf(String entity) {
        EntityDimensions size = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(entity)).getDimensions();
        return new Body(size.width(), size.height());
    }

    static void spawnAll(ServerLevel level, CellPos cell, List<PlannedSpawn> spawns, Fallen fallen) {
        for (int number = 0; number < spawns.size(); number++) {
            if (!fallen.isEmptied(cell, number)) {
                Mob mob = spawn(level, spawns.get(number));
                if (mob != null) {
                    mob.addTag(Fallen.tag(cell, number));
                }
            }
        }
    }

    static void sendAwayFrom(ServerLevel level, ArrivalGuard guard) {
        for (SpawnPoint arrival : guard.arrivals()) {
            AABB around = new AABB(new BlockPos(arrival.x(), arrival.y(), arrival.z())).inflate(ArrivalGuard.SIGHT);
            level.getEntitiesOfClass(Mob.class, around, mob -> mob.entityTags().stream().anyMatch(tag -> tag.startsWith(Fallen.TAG))
                    && (guard.keepsFree(CellPos.containing(mob.getBlockX(), mob.getBlockZ())) || guard.isSeenFrom(mob.getBlockX(), mob.getBlockZ())))
                    .forEach(Mob::discard);
        }
    }

    static Mob spawn(ServerLevel level, PlannedSpawn spawn) {
        MobDef def = spawn.mob();
        return raise(level, def.entity(), spawn.x(), spawn.y(), spawn.z(), mob -> {
            Muster.outfit(mob, def.name(), def.health(), def.damage());
            def.gear().forEach((slot, itemId) -> equip(mob, slot, itemId));
            Allegiance.enlist(mob, def);
            mob.addTag(def.rank().tag());
        }).orElse(null);
    }

    static Optional<Mob> spawnVermin(ServerLevel level, VerminKind kind, int x, int y, int z) {
        return raise(level, kind.entity(), x, y, z, mob -> {
            Muster.outfit(mob, kind.name(), kind.health(), kind.damage());
            mob.setCustomNameVisible(false);
            Allegiance.enlistVermin(mob);
        });
    }

    static Optional<Mob> spawnBoss(ServerLevel level, BossDef def, int x, int y, int z) {
        return raise(level, def.entity(), x, y, z, mob -> {
            Muster.outfit(mob, def.name(), def.health(), def.damage());
            def.gear().forEach((slot, itemId) -> equip(mob, slot, itemId));
            Allegiance.join(mob, def.factionId());
            mob.addTag(Rank.MOB_TAG + Bosses.RANK_KEY);
            mob.addTag(Bosses.MOB_TAG + def.factionId());
        });
    }

    private static Optional<Mob> raise(ServerLevel level, String entity, int x, int y, int z, Consumer<Mob> outfit) {
        var type = BuiltInRegistries.ENTITY_TYPE.get(Identifier.parse(entity));
        if (type.isEmpty() || !(type.get().value().create(level, EntitySpawnReason.EVENT) instanceof Mob mob)) {
            return Optional.empty();
        }
        float turn = level.getRandom().nextFloat() * 360f;
        mob.snapTo(x + 0.5, y, z + 0.5, turn, 0f);
        for (int i = 0; i < MOST_STEPS_UP && !level.noCollision(mob); i++) {
            mob.snapTo(mob.getX(), mob.getY() + 1, mob.getZ(), turn, 0f);
        }
        if (!level.noCollision(mob)) {
            return Optional.empty();
        }
        outfit.accept(mob);
        Territory.settle(mob, mob.blockPosition());
        level.addFreshEntity(mob);
        return Optional.of(mob);
    }

    private static void equip(Mob mob, GearSlot slot, String itemId) {
        var item = BuiltInRegistries.ITEM.get(Identifier.parse(itemId));
        if (item.isEmpty()) {
            return;
        }
        EquipmentSlot target = switch (slot) {
            case MAINHAND -> EquipmentSlot.MAINHAND;
            case OFFHAND -> EquipmentSlot.OFFHAND;
            case HEAD -> EquipmentSlot.HEAD;
            case CHEST -> EquipmentSlot.CHEST;
            case LEGS -> EquipmentSlot.LEGS;
            case FEET -> EquipmentSlot.FEET;
        };
        mob.setItemSlot(target, new ItemStack(item.get().value()));
        mob.setDropChance(target, 0.05f);
    }
}
