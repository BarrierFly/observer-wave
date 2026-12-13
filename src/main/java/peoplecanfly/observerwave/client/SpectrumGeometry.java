package peoplecanfly.observerwave.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import peoplecanfly.observerwave.config.ObserverWaveConfig;
import peoplecanfly.observerwave.model.ObserverTrack;
import peoplecanfly.observerwave.model.Pulse;
import peoplecanfly.observerwave.model.SpectrumModel;

/** Builds renderer-independent geometry from the model and the current configuration. */
public final class SpectrumGeometry {

    public static final int MAX_SLICES_PER_OBSERVER = 4096;
    private static final int SEE_THROUGH_MIN_ALPHA = 26;

    private SpectrumGeometry() {
    }

    public record Geometry(List<Slice> slices, List<Marker> markers) {
    }

    public static Geometry build(SpectrumModel model, ObserverWaveConfig config, String dimension, int maxY) {
        if (dimension == null || config.heightPerUnit <= 0.0D) {
            return new Geometry(Collections.emptyList(), Collections.emptyList());
        }
        List<Slice> slices = new ArrayList<>();
        List<Marker> markers = new ArrayList<>();
        int argb = config.argb();
        if (config.seeThroughBlocks && ((argb >>> 24) & 0xFF) < SEE_THROUGH_MIN_ALPHA) {
            argb = (SEE_THROUGH_MIN_ALPHA << 24) | (argb & 0xFFFFFF);
        }
        float thickness = (float) config.sliceThickness;
        int markerArgb = (230 << 24) | config.rgb();
        long maxAgeUnits = model.timeUnit().isEventBoundary() ? Long.MAX_VALUE : model.historyTicks();

        for (ObserverTrack track : model.tracks()) {
            if (!track.key().dimension().equals(dimension)) {
                continue;
            }
            double blockTop = track.key().y() + 1.0D;
            double baseY = blockTop + config.baseHeight + config.sliceThickness * 0.5D;
            double worldLimit = (maxY + 1.0D) - blockTop - config.baseHeight;
            double heightLimit = Math.min(config.maxSpectrumHeight - config.baseHeight, worldLimit);
            if (heightLimit < 0.0D) {
                heightLimit = 0.0D;
            }
            double centerX = track.key().x() + 0.5D;
            double centerZ = track.key().z() + 0.5D;
            long nowUnit = track.nowUnit();
            if (nowUnit >= 0L) {
                List<Pulse> pulses = track.pulses();
                int added = 0;
                outer:
                for (int i = pulses.size() - 1; i >= 0; i--) {
                    Pulse pulse = pulses.get(i);
                    long endInclusive = Math.min(pulse.endUnit() - 1L, nowUnit);
                    for (long unit = endInclusive; unit >= pulse.startUnit(); unit--) {
                        long age = nowUnit - unit;
                        if (age < 0L) {
                            continue;
                        }
                        if (age >= maxAgeUnits) {
                            break outer;
                        }
                        double offset = age * config.heightPerUnit;
                        if (offset > heightLimit + 1.0E-9D) {
                            break outer;
                        }
                        double y = baseY + offset;
                        if (y > maxY + 1.0D) {
                            break outer;
                        }
                        slices.add(new Slice(centerX, y, centerZ, thickness, argb));
                        added++;
                        if (added >= MAX_SLICES_PER_OBSERVER) {
                            break outer;
                        }
                    }
                }
            }
            if (config.showSelectionMarker) {
                markers.add(new Marker(
                        track.key().x() - 0.02D,
                        track.key().y() - 0.02D,
                        track.key().z() - 0.02D,
                        track.key().x() + 1.02D,
                        track.key().y() + 1.02D,
                        track.key().z() + 1.02D,
                        markerArgb));
            }
        }
        return new Geometry(slices, markers);
    }
}
