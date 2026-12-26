package dev.crawlmode.arms;

import dev.crawlmode.combat.Monsters;
import dev.crawlmode.combat.Show;
import dev.crawlmode.combat.Targets;
import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.engine.Clock;
import dev.crawlmode.engine.arms.LastingAbility;
import dev.crawlmode.engine.arms.Role;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

final class LastingAbilities {
    private static final DustParticleOptions CAUSE = new DustParticleOptions(0xFF4A3D, 1.0F);
    private static final DustParticleOptions EFFECT = new DustParticleOptions(0x3DA8FF, 1.0F);
    private static final double FORGETS_WITHIN = 40;
    private static final double AT_ARMS_LENGTH = 4;
    private static final int THINGS_TO_SAY = 3;

    private LastingAbilities() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((LivingChangeTargetEvent event) -> {
            LivingEntity target = event.getNewAboutToBeSetTarget();
            if (target != null && target.hasEffect(Arms.VANISHED) && !Monsters.isBoss(event.getEntity())) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            if (event.getSource().getEntity() instanceof ServerPlayer crawler && event.getSource().getDirectEntity() == crawler
                    && Monsters.isMonster(event.getEntity()) && !Allegiance.isVermin(event.getEntity())
                    && SignatureWeaponItem.abilityOf(crawler.getMainHandItem()) instanceof LastingAbility.Perform) {
                learn(crawler, crawler.getMainHandItem(), Role.after(Monsters.rank(event.getEntity())));
            }
        });
    }

    static Outcome perform(LastingAbility ability, ServerLevel level, ServerPlayer crawler, ItemStack stack) {
        return Outcome.of(switch (ability) {
            case LastingAbility.Mark mark -> mark(mark, level, crawler);
            case LastingAbility.Settle settle -> settle(settle, level, crawler);
            case LastingAbility.Perform perform -> act(perform, level, crawler, stack.getOrDefault(Arms.ROLE.get(), Role.EXTRA));
            case LastingAbility.Vanish vanish -> vanish(vanish, level, crawler);
            case LastingAbility.Bind bind -> bind(bind, level, crawler);
            case LastingAbility.Postpone postpone -> postpone(postpone, level, crawler);
        });
    }

    static void afterHit(LastingAbility ability, ServerLevel level, LivingEntity victim, ServerPlayer crawler) {
        if (ability instanceof LastingAbility.Mark mark) {
            mark(level, victim, crawler, mark);
        }
        if (ability instanceof LastingAbility.Vanish vanish && crawler.hasEffect(Arms.VANISHED)) {
            crawler.removeEffect(Arms.VANISHED);
            crawler.removeEffect(MobEffects.INVISIBILITY);
            WeaponAbilities.strike(level, victim, crawler, crawler, vanish.power());
            Show.puff(level, ParticleTypes.CRIT, Targets.middle(victim), 25, 0.3, 0.5);
            Show.sound(victim, SoundEvents.PLAYER_ATTACK_CRIT, 1.2F, 0.6F);
        }
    }

    private static void mark(ServerLevel level, LivingEntity monster, ServerPlayer crawler, LastingAbility.Mark mark) {
        int ticks = Clock.ticks(mark.seconds());
        monster.addEffect(new MobEffectInstance(Arms.MARKED, ticks, 0, false, false), crawler);
        monster.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false), crawler);
        Show.puff(level, CAUSE, Targets.middle(monster), 8, 0.35, 0);
    }

    private static boolean mark(LastingAbility.Mark mark, ServerLevel level, ServerPlayer crawler) {
        List<LivingEntity> monsters = Targets.monstersAhead(crawler, level, mark.reach());
        for (LivingEntity monster : monsters) {
            WeaponAbilities.strike(level, monster, crawler, crawler, mark.power());
            mark(level, monster, crawler, mark);
            Show.line(level, CAUSE, WeaponAbilities.muzzle(crawler), Targets.middle(monster));
        }
        Show.sound(crawler, SoundEvents.CROSSBOW_SHOOT, 0.8F, 1.7F);
        return !monsters.isEmpty();
    }

    private static boolean settle(LastingAbility.Settle settle, ServerLevel level, ServerPlayer crawler) {
        List<LivingEntity> marked = Targets.monstersSeen(crawler, level, settle.reach()).stream()
                .filter(monster -> monster.hasEffect(Arms.MARKED)).toList();
        for (LivingEntity monster : marked) {
            monster.removeEffect(Arms.MARKED);
            monster.removeEffect(MobEffects.GLOWING);
            WeaponAbilities.strike(level, monster, crawler, crawler, settle.marked());
            Show.line(level, EFFECT, WeaponAbilities.muzzle(crawler), Targets.middle(monster));
            Show.puff(level, ParticleTypes.EXPLOSION, Targets.middle(monster), 1, 0, 0);
        }
        if (!marked.isEmpty()) {
            Show.sound(crawler, SoundEvents.GENERIC_EXPLODE, 0.5F, 1.9F);
            return true;
        }
        Optional<LivingEntity> close = WeaponAbilities.aimedAt(crawler, level, AT_ARMS_LENGTH);
        close.ifPresent(monster -> {
            WeaponAbilities.strike(level, monster, crawler, crawler, settle.power());
            Show.sound(monster, SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 1.5F);
        });
        return close.isPresent();
    }

    private static boolean act(LastingAbility.Perform perform, ServerLevel level, ServerPlayer crawler, Role role) {
        return switch (role) {
            case EXTRA -> {
                List<LivingEntity> audience = Targets.monstersAhead(crawler, level, perform.reach());
                audience.forEach(monster -> WeaponAbilities.strike(level, monster, crawler, crawler, perform.power()));
                Show.puff(level, ParticleTypes.SWEEP_ATTACK, WeaponAbilities.muzzle(crawler), 3, 0.5, 0);
                Show.sound(crawler, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 1.0F);
                yield !audience.isEmpty();
            }
            case HEAVY -> {
                Optional<LivingEntity> rival = WeaponAbilities.aimedAt(crawler, level, perform.reach());
                rival.ifPresent(monster -> {
                    WeaponAbilities.strike(level, monster, crawler, crawler, perform.heavy());
                    Targets.push(monster, monster.position().subtract(crawler.position()), LastingAbility.Perform.SHOVE);
                    Show.puff(level, ParticleTypes.CRIT, Targets.middle(monster), 25, 0.3, 0.5);
                    Show.sound(monster, SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 0.7F);
                });
                yield rival.isPresent();
            }
            case MEDIC -> heal(perform, level, crawler);
            case LEAD -> {
                List<LivingEntity> supporting = Targets.monstersSeen(crawler, level, perform.reach());
                supporting.forEach(monster -> WeaponAbilities.strike(level, monster, crawler, crawler, perform.leading()));
                Show.ring(level, ParticleTypes.FLAME, crawler.position().add(0, 0.4, 0), perform.reach());
                Show.sound(crawler, SoundEvents.ENDER_DRAGON_GROWL, 0.5F, 1.5F);
                yield !supporting.isEmpty();
            }
        };
    }

    private static boolean heal(LastingAbility.Perform perform, ServerLevel level, ServerPlayer crawler) {
        List<ServerPlayer> hurt = Stream.concat(Stream.of(crawler), level.players().stream().filter(other -> other != crawler
                        && !other.isSpectator() && other.distanceTo(crawler) <= perform.reach() && crawler.hasLineOfSight(other)))
                .filter(patient -> patient.isAlive() && patient.getHealth() < patient.getMaxHealth()).toList();
        hurt.forEach(patient -> {
            patient.heal((float) perform.heal());
            Show.puff(level, ParticleTypes.HEART, Targets.middle(patient), 6, 0.4, 0);
        });
        Show.sound(crawler, SoundEvents.NOTE_BLOCK_CHIME, 1.0F, 1.2F);
        return !hurt.isEmpty();
    }

    private static void learn(ServerPlayer crawler, ItemStack stack, Role role) {
        boolean fresh = stack.get(Arms.ROLE.get()) != role;
        stack.set(Arms.ROLE.get(), role);
        if (fresh) {
            String line = "understudy.crawlmode." + role.key() + "." + (1 + crawler.getRandom().nextInt(THINGS_TO_SAY));
            crawler.sendOverlayMessage(Component.translatable(line).withStyle(ChatFormatting.LIGHT_PURPLE));
            Show.sound(crawler, SoundEvents.VILLAGER_CELEBRATE, 0.7F, 1.6F);
        }
    }

    private static boolean vanish(LastingAbility.Vanish vanish, ServerLevel level, ServerPlayer crawler) {
        int ticks = Clock.ticks(vanish.seconds());
        crawler.addEffect(new MobEffectInstance(Arms.VANISHED, ticks, 0, false, false, true));
        crawler.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, ticks, 0, false, false, false));
        for (LivingEntity monster : Targets.monstersAround(level, crawler.position(), FORGETS_WITHIN)) {
            if (monster instanceof Mob mob && mob.getTarget() == crawler && !Monsters.isBoss(mob)) {
                mob.setTarget(null);
                mob.setLastHurtByMob(null);
                mob.getNavigation().stop();
            }
        }
        Vec3 stage = crawler.position().add(0, 0.2, 0);
        Show.puff(level, ParticleTypes.LARGE_SMOKE, stage, 25, 0.4, 0.01);
        Show.puff(level, ParticleTypes.POOF, stage, 12, 0.4, 0.02);
        Show.sound(crawler, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.0F, 1.2F);
        return true;
    }

    private static boolean bind(LastingAbility.Bind bind, ServerLevel level, ServerPlayer crawler) {
        List<LivingEntity> monsters = Targets.monstersAhead(crawler, level, bind.reach()).stream()
                .sorted((one, other) -> Double.compare(one.distanceToSqr(crawler), other.distanceToSqr(crawler)))
                .limit(bind.most()).toList();
        if (monsters.size() < LastingAbility.Bind.FEWEST) {
            return false;
        }
        Bond.tie(level, monsters, bind);
        Show.sound(crawler, SoundEvents.SLIME_BLOCK_PLACE, 1.0F, 1.6F);
        Show.sound(crawler, SoundEvents.SHEARS_SNIP, 1.0F, 0.8F);
        return true;
    }

    private static boolean postpone(LastingAbility.Postpone postpone, ServerLevel level, ServerPlayer crawler) {
        Loan.take(crawler, postpone);
        Show.ring(level, ParticleTypes.WAX_ON, crawler.position().add(0, 1, 0), 1);
        Show.sound(crawler, SoundEvents.BELL_RESONATE, 1.0F, 1.6F);
        return true;
    }
}
