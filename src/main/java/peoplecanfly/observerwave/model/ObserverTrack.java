package peoplecanfly.observerwave.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * History for one observer. Unit counters are per track: event-based units advance only when
 * that observer produces a boundary, so two observers do not need to share an axis.
 */
public final class ObserverTrack {

    private final ObserverKey key;
    private final List<Pulse> pulses = new ArrayList<>();
    private long unitCounter;
    private boolean initialized;
    private boolean available;
    private boolean queueBoundary;
    private boolean lastPowered;
    private boolean sampledPowered;
    private boolean breakPulse;

    public ObserverTrack(ObserverKey key) {
        this.key = key;
    }

    public ObserverKey key() {
        return this.key;
    }

    public List<Pulse> pulses() {
        return Collections.unmodifiableList(this.pulses);
    }

    public long unitCounter() {
        return this.unitCounter;
    }

    public void setUnitCounter(long unitCounter) {
        this.unitCounter = Math.max(0L, unitCounter);
    }

    /** The unit index of the most recent sample, or {@code -1} when nothing was sampled yet. */
    public long nowUnit() {
        return this.unitCounter - 1L;
    }

    public boolean initialized() {
        return this.initialized;
    }

    public boolean available() {
        return this.available;
    }

    public boolean lastPowered() {
        return this.lastPowered;
    }

    public void markAvailable() {
        this.available = true;
    }

    /** Establish the current state without fabricating a pulse for a signal that was already on. */
    public void baseline(boolean powered) {
        this.initialized = true;
        this.lastPowered = powered;
        this.sampledPowered = powered;
        this.queueBoundary = false;
    }

    /** Called on unload, dimension change, block removal or re-selection. History is kept. */
    public void invalidate() {
        this.initialized = false;
        this.available = false;
        this.queueBoundary = false;
        this.lastPowered = false;
        this.sampledPowered = false;
        // Event-unit counters do not advance while the block is unavailable, so the next unit
        // can equal the old pulse's exclusive end. Never merge across that gap.
        this.breakPulse = true;
    }

    public void requestQueueBoundary() {
        this.queueBoundary = true;
    }

    public boolean consumeQueueBoundary() {
        boolean value = this.queueBoundary;
        this.queueBoundary = false;
        return value;
    }

    /** Consume one unit. The caller decides whether this unit is a sample boundary. */
    public long nextUnit() {
        return this.unitCounter++;
    }

    /**
     * Sample the output at an already-consumed unit.
     *
     * <p>Only powered samples create or extend a pulse. A not-powered sample closes the run
     * implicitly because the run's exclusive end already points after the last active unit.
     */
    public boolean sampleAt(long unit, boolean powered, long tick) {
        if (!this.initialized) {
            baseline(powered);
            return false;
        }
        if (powered) {
            if (!this.breakPulse && this.sampledPowered && !this.pulses.isEmpty()) {
                Pulse last = this.pulses.get(this.pulses.size() - 1);
                if (last.endUnit() == unit) {
                    last.extendTo(unit + 1L, tick);
                    this.lastPowered = true;
                    this.sampledPowered = true;
                    this.breakPulse = false;
                    return true;
                }
            }
            this.pulses.add(new Pulse(unit, unit + 1L, tick));
        }
        this.lastPowered = powered;
        this.sampledPowered = powered;
        this.breakPulse = false;
        return true;
    }

    /** Sample a step boundary: only a changed powered state consumes a unit. */
    public boolean stepAt(boolean powered, long tick) {
        if (!this.initialized) {
            baseline(powered);
            return false;
        }
        if (powered == this.lastPowered) {
            return false;
        }
        long unit = nextUnit();
        return sampleAt(unit, powered, tick);
    }

    public int prune(long nowTick, int historyTicks, int maxPulses) {
        int removed = 0;
        while (!this.pulses.isEmpty()) {
            Pulse first = this.pulses.get(0);
            if (nowTick - first.lastSampleTick() >= historyTicks) {
                this.pulses.remove(0);
                removed++;
            } else {
                break;
            }
        }
        while (this.pulses.size() > maxPulses) {
            this.pulses.remove(0);
            removed++;
        }
        return removed;
    }

    public void resetHistory() {
        this.pulses.clear();
        this.unitCounter = 0L;
        this.breakPulse = false;
        invalidate();
        this.breakPulse = false;
    }

    public void restorePulse(long startUnit, long endUnit, long lastSampleTick) {
        if (startUnit < 0L || endUnit <= startUnit) {
            return;
        }
        this.pulses.add(new Pulse(startUnit, endUnit, Math.max(0L, lastSampleTick)));
    }

    /** Keeps the geometry's newest-to-oldest walk valid after loading an external file. */
    public void sortPulses() {
        this.pulses.sort((a, b) -> Long.compare(a.startUnit(), b.startUnit()));
    }
}
