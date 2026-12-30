package dev.og.api.chaos;

public record ChaosState(long latencyMs, int errorPct, boolean leaking) {

    public static final ChaosState NONE = new ChaosState(0, 0, false);
}
