package peoplecanfly.observerwave.model;

/**
 * A continuous run of active time units. {@code endUnit} is exclusive.
 *
 * <p>For tick-based units the run is a run of ticks. For event-based units every sampled
 * boundary consumes one unit, so a run also means "every boundary from start to end was
 * sampled while the observer was powered".
 */
public final class Pulse {

    private final long startUnit;
    private long endUnit;
    private long lastSampleTick;

    public Pulse(long startUnit, long endUnit, long lastSampleTick) {
        if (endUnit <= startUnit) {
            throw new IllegalArgumentException("endUnit must be greater than startUnit");
        }
        this.startUnit = startUnit;
        this.endUnit = endUnit;
        this.lastSampleTick = lastSampleTick;
    }

    public long startUnit() {
        return this.startUnit;
    }

    public long endUnit() {
        return this.endUnit;
    }

    public long lastSampleTick() {
        return this.lastSampleTick;
    }

    public void extendTo(long endUnit, long sampleTick) {
        if (endUnit > this.endUnit) {
            this.endUnit = endUnit;
        }
        this.lastSampleTick = sampleTick;
    }
}
