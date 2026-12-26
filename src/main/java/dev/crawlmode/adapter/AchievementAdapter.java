package dev.crawlmode.adapter;

import dev.crawlmode.creature.Allegiance;
import dev.crawlmode.engine.Event;
import dev.crawlmode.engine.SillyTriggers;
import dev.crawlmode.engine.Triggers;
import dev.crawlmode.engine.faction.Rank;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

final class AchievementAdapter {
    private AchievementAdapter() {}

    static Optional<Event> eventFor(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim instanceof ServerPlayer player) {
            return event.getSource().is(DamageTypeTags.IS_FALL)
                    ? Optional.of(new Event.Triggered(player.getUUID(), Triggers.DEADLY_FALL)) : Optional.empty();
        }
        ServerPlayer player = KillCredit.of(event).orElse(null);
        if (player == null) {
            return Optional.empty();
        }
        for (String tag : victim.entityTags()) {
            if (tag.startsWith(Rank.MOB_TAG)) {
                for (Rank rank : Rank.values()) {
                    if (rank.key().equals(tag.substring(Rank.MOB_TAG.length()))) {
                        return Optional.of(new Event.MobKilled(player.getUUID(), rank, KillCredit.near(victim)));
                    }
                }
            }
        }
        return Optional.empty();
    }

    static void registerSilly(Consumer<Event> sink) {
        NeoForge.EVENT_BUS.addListener((LivingEvent.LivingJumpEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                sink.accept(new Event.Counted(player.getUUID(), "jump"));
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Finish e) -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                String item = BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).toString();
                if (e.getItem().has(DataComponents.FOOD)) {
                    sink.accept(new Event.Counted(player.getUUID(), Triggers.MEAL));
                }
                SillyTriggers.eat(item).ifPresent(t -> sink.accept(new Event.Triggered(player.getUUID(), t)));
            }
        });
    }

    static List<Event> sillyEventsFor(LivingDeathEvent event) {
        List<Event> out = new ArrayList<>();
        LivingEntity victim = event.getEntity();
        if (victim instanceof ServerPlayer player) {
            String type = event.getSource().typeHolder().getRegisteredName();
            SillyTriggers.death(type).ifPresent(t -> out.add(new Event.Triggered(player.getUUID(), t)));
        } else if (!Allegiance.isVermin(victim) && KillCredit.of(event).orElse(null) instanceof ServerPlayer player) {
            String type = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
            SillyTriggers.kill(type).ifPresent(t -> out.add(new Event.Triggered(player.getUUID(), t)));
            out.add(new Event.Counted(player.getUUID(), "kill.any"));
            if (victim.entityTags().contains(Rank.GRUNT.tag())) {
                out.add(new Event.Counted(player.getUUID(), "kill.grunt"));
            }
        }
        return out;
    }
}
