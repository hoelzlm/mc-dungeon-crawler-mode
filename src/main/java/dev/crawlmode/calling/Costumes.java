package dev.crawlmode.calling;

import dev.crawlmode.combat.Monsters;
import dev.crawlmode.combat.Show;
import dev.crawlmode.combat.Targets;
import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.engine.Clock;
import dev.crawlmode.engine.calling.Passive;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class Costumes {
    private static final double SEEN_BY = 16;

    private static final class Costume {
        private String faction = "";
        private long until;
        private long againAt;
    }

    private final Crew crew;
    private final Memory<Costume> costumes;

    private Costumes(Crew crew) {
        this.crew = crew;
        this.costumes = crew.memory(Costume::new);
    }

    static void register(Crew crew) {
        Costumes costumes = new Costumes(crew);
        NeoForge.EVENT_BUS.addListener(costumes::onKill);
        NeoForge.EVENT_BUS.addListener(costumes::onHit);
        NeoForge.EVENT_BUS.addListener(costumes::onTarget);
        NeoForge.EVENT_BUS.addListener(costumes::onTick);
    }

    private void onKill(LivingDeathEvent event) {
        Crew.killer(event).filter(crawler -> !Allegiance.isVermin(event.getEntity())).ifPresent(crawler -> crew.passive(crawler, Passive.Costume.class).ifPresent(passive -> {
            Costume costume = costumes.of(crawler);
            long now = crawler.level().getGameTime();
            String faction = Allegiance.factionOf(event.getEntity()).orElse("");
            if (now < costume.againAt || !passive.everyone() && faction.isEmpty()) {
                return;
            }
            costume.faction = faction;
            costume.until = now + Clock.ticks(passive.seconds());
            costume.againAt = costume.until + Clock.ticks(passive.rest());
            for (LivingEntity monster : Targets.monstersAround(crawler.level(), crawler.position(), SEEN_BY)) {
                if (monster instanceof Mob mob && mob.getTarget() == crawler && isFooled(mob, crawler, passive)) {
                    mob.setTarget(null);
                    mob.setLastHurtByMob(null);
                }
            }
            Show.puff(crawler.level(), ParticleTypes.POOF, Targets.middle(crawler), 24, 0.4, 0.04);
            Show.sound(crawler, SoundEvents.ARMOR_EQUIP_LEATHER, 1.4F, 0.7F);
            Passives.tell(crawler, "message.crawlmode.calling.costume", ChatFormatting.LIGHT_PURPLE);
        }));
    }

    private boolean isFooled(Mob monster, Entity crawler, Passive.Costume passive) {
        Costume costume = costumes.of(crawler);
        return crawler.level().getGameTime() < costume.until && !Monsters.isBoss(monster)
                && (passive.everyone() || Allegiance.factionOf(monster).filter(costume.faction::equals).isPresent())
                && !(passive.stays() && monster.getLastHurtByMob() == crawler);
    }

    private void onHit(LivingDamageEvent.Post event) {
        if (Monsters.isMonster(event.getEntity()) && event.getEntity().isAlive()) {
            crew.passive(event.getSource().getEntity(), Passive.Costume.class).filter(passive -> !passive.stays()).ifPresent(passive -> {
                Costume costume = costumes.of(event.getSource().getEntity());
                long now = event.getEntity().level().getGameTime();
                if (now < costume.until) {
                    costume.until = now;
                    costume.againAt = now + Clock.ticks(passive.rest());
                }
            });
        }
    }

    private void onTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (event.getEntity() instanceof Mob monster && Monsters.isMonster(monster)) {
            crew.passive(target, Passive.Costume.class).filter(passive -> isFooled(monster, target, passive))
                    .ifPresent(passive -> event.setCanceled(true));
        }
    }

    private void onTick(PlayerTickEvent.Post event) {
        crew.passive(event.getEntity(), Passive.Costume.class).ifPresent(passive -> {
            ServerPlayer crawler = (ServerPlayer) event.getEntity();
            if (crawler.level().getGameTime() < costumes.of(crawler).until && crawler.tickCount % 5 == 0) {
                Show.puff(crawler.level(), ParticleTypes.WITCH, crawler.getEyePosition().add(0, 0.5, 0), 2, 0.25, 0);
            }
        });
    }
}
