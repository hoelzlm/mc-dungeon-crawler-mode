package dev.crawlmode.engine.faction;

public record Stride(double x, double z) {
    public static Stride towards(double x, double z, double longest) {
        double share = Math.min(1, longest / Math.max(longest, Math.hypot(x, z)));
        return new Stride(x * share, z * share);
    }
}
