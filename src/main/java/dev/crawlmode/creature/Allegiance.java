package dev.crawlmode.creature;

import dev.crawlmode.engine.faction.Ability;
import dev.crawlmode.engine.faction.MobDef;
import dev.crawlmode.magic.Hexes;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

public final class Allegiance {
    private static final String TAG_FACTION = "crawlmode_faction:";
    private static final String TAG_ABILITY = "crawlmode_ability:";

    private static final String TAG_LEAVES = "crawlmode_leaves:";
    private static final String TAG_USED = "crawlmode_used:";
    public static final String VERMIN = "vermin";
    private static final String TAG_UNPAID = "crawlmode_unpaid";
    private static final List<String> PERSONAL = List.of(TAG_ABILITY, TAG_LEAVES, TAG_USED);

    private Allegiance() {}

    public static void join(Mob mob, String factionId) {
        mob.addTag(TAG_FACTION + factionId);
    }

    public static void enlistVermin(Mob mob) {
        join(mob, VERMIN);
    }

    public static boolean isVermin(Entity entity) {
        return entity.entityTags().contains(TAG_FACTION + VERMIN);
    }

    public static void enlist(Mob mob, MobDef def) {
        join(mob, def.factionId());
        def.abilities().forEach(ability -> teach(mob, ability));
        for (int i = 0; i < def.leaves().size(); i++) {
            mob.addTag(TAG_LEAVES + i + ":" + def.leaves().get(i));
        }
    }

    static void teach(Mob mob, Ability ability) {
        mob.addTag(TAG_ABILITY + ability.id());
    }

    static void adopt(Mob parent, Mob young) {
        factionOf(parent).ifPresent(faction -> young.addTag(TAG_FACTION + faction));
        young.addTag(TAG_UNPAID);
    }

    static void succeed(Mob before, Mob after) {
        before.entityTags().stream().filter(tag -> PERSONAL.stream().noneMatch(tag::startsWith)).toList().forEach(after::addTag);
    }

    public static boolean isUnpaid(Entity entity) {
        return entity.entityTags().contains(TAG_UNPAID);
    }

    static Map<String, Long> leavesOf(Entity entity) {
        return tagged(entity, TAG_LEAVES).stream().collect(Collectors.groupingBy(left -> left.substring(left.indexOf(':') + 1),
                Collectors.counting()));
    }

    static int timesUsed(Entity entity, Ability ability) {
        return tagged(entity, TAG_USED + ability.id() + ":").size();
    }

    static void countUse(Mob mob, Ability ability) {
        if (ability.specials().uses() > 0) {
            mob.addTag(TAG_USED + ability.id() + ":" + timesUsed(mob, ability));
        }
    }

    public static Optional<String> factionOf(Entity entity) {
        return tagged(entity, TAG_FACTION).stream().findFirst();
    }

    public static boolean sameFaction(Entity one, Entity other) {
        return factionOf(one).isPresent() && factionOf(one).equals(factionOf(other)) && !Hexes.isTurned(one) && !Hexes.isTurned(other);
    }

    static List<String> abilitiesOf(Entity entity) {
        return tagged(entity, TAG_ABILITY);
    }

    private static List<String> tagged(Entity entity, String prefix) {
        return entity.entityTags().stream().filter(tag -> tag.startsWith(prefix)).map(tag -> tag.substring(prefix.length())).toList();
    }
}
