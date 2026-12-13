package peoplecanfly.observerwave.model;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import peoplecanfly.observerwave.config.TimeUnit;

/** Pure model: tracks, the client tick counter, the selected unit and pruning. */
public final class SpectrumModel {

    public static final int MAX_PULSES_PER_OBSERVER = 2048;

    private final Map<ObserverKey, ObserverTrack> tracks = new LinkedHashMap<>();
    private long tick;
    private TimeUnit timeUnit = TimeUnit.QUEUE;
    private int historyTicks = 200;
    private long revision;

    public long tick() {
        return this.tick;
    }

    public void setTick(long tick) {
        this.tick = Math.max(0L, tick);
    }

    public long advanceTick() {
        return ++this.tick;
    }

    public TimeUnit timeUnit() {
        return this.timeUnit;
    }

    public void setTimeUnit(TimeUnit timeUnit) {
        if (this.timeUnit != timeUnit) {
            this.timeUnit = timeUnit;
            for (ObserverTrack track : this.tracks.values()) {
                track.resetHistory();
            }
            bumpRevision();
        }
    }

    public int historyTicks() {
        return this.historyTicks;
    }

    public void setHistoryTicks(int historyTicks) {
        this.historyTicks = Math.max(1, historyTicks);
    }

    public long revision() {
        return this.revision;
    }

    public void bumpRevision() {
        this.revision++;
    }

    public ObserverTrack get(ObserverKey key) {
        return this.tracks.get(key);
    }

    public ObserverTrack addTrack(ObserverKey key) {
        ObserverTrack track = this.tracks.get(key);
        if (track == null) {
            track = new ObserverTrack(key);
            this.tracks.put(key, track);
            bumpRevision();
        }
        return track;
    }

    public void putTrack(ObserverTrack track) {
        this.tracks.put(track.key(), track);
        bumpRevision();
    }

    public boolean remove(ObserverKey key) {
        boolean removed = this.tracks.remove(key) != null;
        if (removed) {
            bumpRevision();
        }
        return removed;
    }

    public void clear() {
        this.tracks.clear();
        this.tick = 0L;
        bumpRevision();
    }

    public Collection<ObserverTrack> tracks() {
        return this.tracks.values();
    }

    public int size() {
        return this.tracks.size();
    }

    public void invalidateAll() {
        for (ObserverTrack track : this.tracks.values()) {
            track.invalidate();
        }
        bumpRevision();
    }

    public void pruneAll() {
        boolean changed = false;
        for (ObserverTrack track : this.tracks.values()) {
            if (track.prune(this.tick, this.historyTicks, MAX_PULSES_PER_OBSERVER) > 0) {
                changed = true;
            }
        }
        if (changed) {
            bumpRevision();
        }
    }
}
