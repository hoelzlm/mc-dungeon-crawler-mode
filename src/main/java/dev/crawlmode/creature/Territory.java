package dev.crawlmode.creature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.crawlmode.engine.boss.Lair;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class Territory {
    static final MapCodec<Lair> LAIR_CODEC = RecordCodecBuilder.mapCodec(fields -> fields.group(
            Codec.INT.fieldOf("min_x").forGetter(Lair::minX),
            Codec.INT.fieldOf("min_z").forGetter(Lair::minZ),
            Codec.INT.fieldOf("max_x").forGetter(Lair::maxX),
            Codec.INT.fieldOf("max_z").forGetter(Lair::maxZ)).apply(fields, Lair::new));
    private static final int WANDERS_FROM_HOME = 48;

    private Territory() {}

    public static void settle(Mob mob, BlockPos home) {
        mob.setHomeTo(home, WANDERS_FROM_HOME);
    }

    public static void bindTo(Mob mob, Lair lair) {
        mob.setData(CreatureCombat.LAIR, lair);
    }

    static void share(Mob from, Mob with) {
        if (from.hasHome()) {
            settle(with, from.getHomePosition());
        }
        lairOf(from).ifPresent(lair -> bindTo(with, lair));
    }

    static Optional<Lair> lairOf(Mob mob) {
        return mob.getExistingData(CreatureCombat.LAIR);
    }

    static boolean mayChase(Mob mob, Grounds grounds, Vec3 at) {
        return lairOf(mob).map(lair -> lair.contains(at.x, at.z)).orElse(true) && !isClosedTo(mob, grounds, at.x, at.z);
    }

    public static boolean mayBePutAt(Mob mob, Vec3 at) {
        return mob instanceof CrawlCreature creature ? creature.mayChase(at) : lairOf(mob).isEmpty();
    }

    public static boolean mayBeMovedTo(LivingEntity monster, Vec3 at) {
        return !monster.isPassenger() && (!(monster instanceof Mob mob) || mayBePutAt(mob, at));
    }

    static Vec3 hold(Mob mob, Grounds grounds, Vec3 step) {
        Vec3 from = mob.position();
        if (step.horizontalDistanceSqr() == 0 || !mayStand(mob, grounds, from) || mayStand(mob, grounds, from.add(step))) {
            return step;
        }
        for (Vec3 slide : new Vec3[] {new Vec3(step.x, step.y, 0), new Vec3(0, step.y, step.z)}) {
            if (mayStand(mob, grounds, from.add(slide))) {
                return slide;
            }
        }
        return new Vec3(0, step.y, 0);
    }

    private static boolean mayStand(Mob mob, Grounds grounds, Vec3 at) {
        double half = mob.getBbWidth() / 2;
        Optional<Lair> lair = lairOf(mob);
        if (lair.isPresent()) {
            return lair.get().holds(at.x, at.z, half);
        }
        return !isClosedTo(mob, grounds, at.x - half, at.z - half) && !isClosedTo(mob, grounds, at.x + half, at.z - half)
                && !isClosedTo(mob, grounds, at.x - half, at.z + half) && !isClosedTo(mob, grounds, at.x + half, at.z + half);
    }

    private static boolean isClosedTo(Mob mob, Grounds grounds, double x, double z) {
        return grounds.isVillage(mob.level(), x, z) || Allegiance.isVermin(mob) && grounds.isLair(mob.level(), x, z);
    }
}
