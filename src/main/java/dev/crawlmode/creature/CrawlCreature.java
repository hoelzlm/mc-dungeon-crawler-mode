package dev.crawlmode.creature;

import dev.crawlmode.engine.cold.IceBlock;
import dev.crawlmode.engine.faction.AbilityKind;
import dev.crawlmode.engine.faction.Creature;
import dev.crawlmode.engine.rail.CarriageDoor;
import java.util.Optional;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

public class CrawlCreature extends Monster {
    private static final float LONGEST_PROWL = 64;
    private static final int NO_ACT = 0;
    private static final double IN_THE_BELLY = 0.4;
    private static final EntityDataAccessor<Integer> ACT =
            SynchedEntityData.defineId(CrawlCreature.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACT_TICKS =
            SynchedEntityData.defineId(CrawlCreature.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Integer> LOOK =
            SynchedEntityData.defineId(CrawlCreature.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Integer> ICE =
            SynchedEntityData.defineId(CrawlCreature.class, EntityDataSerializers.INT);
    private static final int NO_ICE = 0;
    private static final int CLEAR_ICE = 1;
    private static final int THICK_ICE = 2;
    private static final int WAKES_UP_WITHIN = 20;

    private IceBlock ice;
    private int actStarted;
    private int moodStarted;
    private BossLook look = BossLook.NONE;
    private Grounds grounds = Grounds.OPEN;
    private boolean held;
    private boolean busy;

    public CrawlCreature(EntityType<? extends CrawlCreature> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    protected final Creature traits() {
        return CreatureTypes.traits(getType());
    }

    @Override
    protected void registerGoals() {
        if (traits().wades()) {
            setPathfindingMalus(PathType.WATER, 0);
            setPathfindingMalus(PathType.WATER_BORDER, 0);
        } else {
            goalSelector.addGoal(0, new FloatGoal(this));
        }
        goalSelector.addGoal(2, fightingGoal());
        goalSelector.addGoal(6, new GoHomeGoal(this));
        goalSelector.addGoal(7, wanderingGoal());
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, noticingGoal());
    }

    protected Goal fightingGoal() {
        return traits().keepsDistance()
                ? new HoldDistanceGoal(this, traits().keepDistance())
                : new BitingGoal(this);
    }

    protected Goal noticingGoal() {
        return new NearestAttackableTargetGoal<>(this, Player.class, true);
    }

    protected Goal wanderingGoal() {
        return traits().wades() ? new RandomStrollGoal(this, 0.7) : new WaterAvoidingRandomStrollGoal(this, 0.7);
    }

    public boolean isHelpless() {
        return false;
    }

    public void prowlTowards(ServerPlayer crawler) {
        getNavigation().setRequiredPathLength(LONGEST_PROWL);
        goalSelector.addGoal(5, new ProwlGoal(this, crawler));
    }

    @Override
    public boolean shouldBeSaved() {
        return !Allegiance.isVermin(this) && super.shouldBeSaved();
    }

    @Override
    protected int getBaseExperienceReward(ServerLevel level) {
        return Allegiance.isUnpaid(this) ? 0 : Allegiance.isVermin(this) ? 1 : super.getBaseExperienceReward(level);
    }

    @Override
    protected boolean shouldDropLoot(ServerLevel level) {
        return !Allegiance.isUnpaid(this) && super.shouldDropLoot(level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACT_TICKS, 0);
        builder.define(ACT, NO_ACT);
        builder.define(LOOK, BossLook.NONE.packed());
        builder.define(ICE, NO_ICE);
    }

    public void freeze(int ticks) {
        if (!isBoss() && ice().filter(IceBlock::isKeepingFresh).isEmpty()) {
            encase(IceBlock.bare(level().getGameTime(), ticks));
            playSound(SoundEvents.GLASS_PLACE, 1, 0.6F);
        }
    }

    void encase(IceBlock block) {
        ice = block;
        getEntityData().set(ICE, block.isKeepingFresh() ? THICK_ICE : CLEAR_ICE);
        setDeltaMovement(Vec3.ZERO);
        getNavigation().stop();
        CreatureCombat.hush(this, WAKES_UP_WITHIN);
    }

    Optional<IceBlock> ice() {
        return Optional.ofNullable(ice);
    }

    public boolean isInIce() {
        return getEntityData().get(ICE) != NO_ICE;
    }

    public boolean isInThickIce() {
        return getEntityData().get(ICE) == THICK_ICE;
    }

    void waitInTheIce() {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (ice != null && ice.lasts(level.getGameTime())) {
            heal((float) ice.healsPerTick());
            return;
        }
        ice = null;
        getEntityData().set(ICE, NO_ICE);
        setDeltaMovement(Vec3.ZERO);
        level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(0.5), getZ(), 14, getBbWidth() / 2, getBbHeight() / 3, getBbWidth() / 2, 0.05);
        playSound(SoundEvents.GLASS_BREAK, 1, 1.1F);
    }

    void standOn(Grounds grounds) {
        this.grounds = grounds;
    }

    boolean mayChase(Vec3 at) {
        return Territory.mayChase(this, grounds, at);
    }

    @Override
    public void move(MoverType mover, Vec3 step) {
        super.move(mover, level().isClientSide() ? step : Territory.hold(this, grounds, step));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (getTarget() != null && !mayChase(getTarget().position())) {
            setTarget(null);
            getNavigation().stop();
        }
    }

    void keepBusy(boolean busy) {
        this.busy = busy;
    }

    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        return !busy && super.isWithinMeleeAttackRange(target);
    }

    @Override
    public boolean canRiderInteract() {
        return true;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return new Vec3(0, dimensions.height() * IN_THE_BELLY, 0);
    }

    void hold(boolean held) {
        this.held = held;
        if (held) {
            getNavigation().stop();
        }
        updateControlFlags();
    }

    @Override
    protected void updateControlFlags() {
        super.updateControlFlags();
        if (held) {
            goalSelector.setControlFlag(Goal.Flag.MOVE, false);
            goalSelector.setControlFlag(Goal.Flag.LOOK, false);
            goalSelector.setControlFlag(Goal.Flag.JUMP, false);
        }
    }

    void show(BossLook shown) {
        getEntityData().set(LOOK, shown.packed());
    }

    public BossLook bossLook() {
        return look;
    }

    public float moodTicks(float partialTicks) {
        return tickCount - moodStarted + partialTicks;
    }

    public boolean isBoss() {
        return traits().keepsToItsLair();
    }

    @Override
    protected void tickDeath() {
        if (!isBoss()) {
            super.tickDeath();
            return;
        }
        deathTime++;
        if (level() instanceof ServerLevel level) {
            SendOff.tick(level, this);
        }
    }

    void showWindup(AbilityKind kind, int ticks) {
        getEntityData().set(ACT_TICKS, ticks);
        getEntityData().set(ACT, kind.ordinal() * 2 + 1);
    }

    void showStrike(AbilityKind kind, int ticks) {
        getEntityData().set(ACT_TICKS, ticks);
        getEntityData().set(ACT, kind.ordinal() * 2 + 2);
    }

    void showRest() {
        getEntityData().set(ACT, NO_ACT);
    }

    private boolean clings() {
        return !isWindingUp() && act().filter(AbilityKind.HOTHOUSE_LATCH::equals).isPresent();
    }

    @Override
    public boolean isPushable() {
        return !clings() && super.isPushable();
    }

    @Override
    protected void doPush(Entity entity) {
        if (!clings()) {
            super.doPush(entity);
        }
    }

    public Optional<AbilityKind> act() {
        int act = getEntityData().get(ACT);
        return act == NO_ACT ? Optional.empty() : Optional.of(AbilityKind.values()[(act - 1) / 2]);
    }

    public boolean isWindingUp() {
        return getEntityData().get(ACT) % 2 == 1;
    }

    public float actProgress(float partialTicks) {
        int ticks = getEntityData().get(ACT_TICKS);
        return ticks == 0 ? 0 : Math.clamp((tickCount - actStarted + partialTicks) / ticks, 0F, 1F);
    }

    boolean stopsWithItsDoor(DamageSource source) {
        Vec3 from = source.getSourcePosition();
        return from != null && !isWindingUp() && act().filter(AbilityKind.RAIL_GUARD::equals).isPresent()
                && CarriageDoor.stops(yBodyRot, from.x - getX(), from.z - getZ());
    }

    public float depth(float partialTicks) {
        return 0;
    }

    public float lying(float partialTicks) {
        return 0;
    }

    public float closed(float partialTicks) {
        return 0;
    }

    public float opacity(float partialTicks) {
        return 1;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (ACT.equals(accessor)) {
            actStarted = tickCount;
        }
        if (LOOK.equals(accessor)) {
            BossLook before = look;
            look = BossLook.unpack(getEntityData().get(LOOK));
            if (look.mood() != before.mood()) {
                moodStarted = tickCount;
            }
        }
    }

    @Override
    protected boolean considersEntityAsAlly(Entity other) {
        return super.considersEntityAsAlly(other) || Allegiance.sameFaction(this, other);
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * traits().pitch();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return voice("ambient").orElse(null);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return voice(Creature.HURT).orElseGet(() -> super.getHurtSound(source));
    }

    @Override
    protected SoundEvent getDeathSound() {
        return voice(Creature.DEATH).orElseGet(super::getDeathSound);
    }

    private Optional<SoundEvent> voice(String mood) {
        return BuiltInRegistries.SOUND_EVENT.getOptional(Identifier.parse(traits().sound(mood)));
    }
}
