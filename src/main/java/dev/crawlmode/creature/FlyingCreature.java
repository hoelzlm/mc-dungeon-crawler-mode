package dev.crawlmode.creature;

import dev.crawlmode.engine.faction.Flight;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class FlyingCreature extends CrawlCreature {
    static final double SPEED_SHARE = 0.55;
    private static final double LOOKS_FOR_A_CEILING = 8;
    private static final double RISE_SHARE = 0.03;
    private static final double FASTEST_RISE = 0.04;

    private int groundedFor;

    public FlyingCreature(EntityType<? extends CrawlCreature> type, Level level) {
        super(type, level);
        moveControl = new FlyingMoveControl<>(this, 20, true);
        setNoGravity(true);
    }

    static double altitude(Mob mob, Flight flight, Vec3 over) {
        Vec3 start = over.add(0, 0.5, 0);
        double ground = clip(mob, start, start.add(0, -LOOKS_FOR_A_CEILING, 0));
        double ceiling = clip(mob, start, start.add(0, LOOKS_FOR_A_CEILING, 0));
        return flight.altitude(ground, ceiling, mob.getBbHeight());
    }

    private static double clip(Mob mob, Vec3 from, Vec3 to) {
        HitResult hit = mob.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, mob));
        return hit.getLocation().y;
    }

    @Override
    protected Goal fightingGoal() {
        return traits().keepsDistance() ? new CircleGoal(this, traits().keepDistance(), traits().flight())
                : new BitingGoal(this);
    }

    @Override
    protected Goal wanderingGoal() {
        return new WaterAvoidingRandomFlyingGoal(this, 0.6);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation flying = new FlyingPathNavigation(this, level) {
            @Override
            public boolean isStableDestination(BlockPos pos) {
                return this.level.getBlockState(pos).isAir();
            }
        };
        flying.setCanFloat(false);
        return flying;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (groundedFor > 0) {
            groundedFor--;
            getNavigation().stop();
            getMoveControl().setWait();
        }
        setNoGravity(groundedFor == 0);
        if (groundedFor == 0 && getNavigation().isDone()) {
            double off = altitude(this, traits().flight(), position()) - getY();
            setDeltaMovement(getDeltaMovement().add(0, Math.clamp(off * RISE_SHARE, -FASTEST_RISE, FASTEST_RISE), 0));
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && source.is(DamageTypeTags.IS_PROJECTILE)) {
            groundedFor = traits().flight().groundedTicks();
        }
        return hurt;
    }

    void ground(int ticks) {
        groundedFor = ticks;
        setNoGravity(false);
    }

    @Override
    public boolean isHelpless() {
        return groundedFor > 0;
    }

    @Override
    public void travel(Vec3 input) {
        if (isNoGravity()) {
            travelFlying(input, getSpeed());
        } else {
            super.travel(input);
        }
    }

    @Override
    protected void checkFallDamage(double fallen, boolean onGround, BlockState state, BlockPos pos) {}

    @Override
    protected SoundEvent getAmbientSound() {
        return Allegiance.isVermin(this) ? super.getAmbientSound() : isNoGravity() ? SoundEvents.BEE_LOOP : null;
    }
}
