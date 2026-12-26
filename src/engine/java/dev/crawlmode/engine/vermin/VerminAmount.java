package dev.crawlmode.engine.vermin;

import java.util.Locale;

public enum VerminAmount {
    NONE(0, 0, "no Vermin at all"),
    FEW(0.5, 0.75, "half as often"),
    NORMAL(1, 1, "a small group about twice a minute while you move"),
    MANY(2, 1.5, "twice as often, and more at once");

    private final double pace;
    private final double room;
    private final String text;

    VerminAmount(double pace, double room, String text) {
        this.pace = pace;
        this.room = room;
        this.text = text;
    }

    double pace() {
        return pace;
    }

    int capped(int most) {
        return (int) Math.ceil(most * room);
    }

    public String describe() {
        return name().toLowerCase(Locale.ROOT) + ": " + text;
    }
}
