package peoplecanfly.observerwave;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import peoplecanfly.observerwave.client.Slice;
import peoplecanfly.observerwave.client.SpectrumGeometry;
import peoplecanfly.observerwave.config.ObserverWaveConfig;
import peoplecanfly.observerwave.model.ObserverKey;
import peoplecanfly.observerwave.model.ObserverTrack;
import peoplecanfly.observerwave.model.SpectrumModel;

class SpectrumGeometryTest {

    private static SpectrumModel modelWithPoweredTicks(int count) {
        SpectrumModel model = new SpectrumModel();
        ObserverTrack track = model.addTrack(new ObserverKey("minecraft:overworld", 0, 64, 0));
        track.baseline(false);
        for (int i = 0; i < count; i++) {
            track.sampleAt(track.nextUnit(), true, i);
        }
        model.setTick(count);
        return model;
    }

    @Test
    void drawsOneSlicePerActiveUnitNewestLowest() {
        SpectrumModel model = modelWithPoweredTicks(3);
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.normalise();

        SpectrumGeometry.Geometry geometry = SpectrumGeometry.build(
                model, config, "minecraft:overworld", 255);

        assertEquals(3, geometry.slices().size());
        Slice newest = geometry.slices().get(0);
        Slice oldest = geometry.slices().get(2);
        double base = 64.0D + 1.0D + config.sliceThickness * 0.5D;
        assertEquals(base, newest.y(), 1.0E-9D);
        assertEquals(base + 2.0D * config.heightPerUnit, oldest.y(), 1.0E-9D);
    }

    @Test
    void maximumHeightClipsOldSlices() {
        SpectrumModel model = modelWithPoweredTicks(3);
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.normalise();
        // Bypass normalise() here to exercise the geometry clipping rule directly.
        config.maxSpectrumHeight = 0.1D;

        SpectrumGeometry.Geometry geometry = SpectrumGeometry.build(
                model, config, "minecraft:overworld", 255);

        assertEquals(2, geometry.slices().size());
    }

    @Test
    void seeThroughModeRaisesVeryLowAlpha() {
        SpectrumModel model = modelWithPoweredTicks(1);
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.alpha = 0.05D;
        config.seeThroughBlocks = true;
        config.normalise();

        SpectrumGeometry.Geometry geometry = SpectrumGeometry.build(
                model, config, "minecraft:overworld", 255);

        assertEquals(1, geometry.slices().size());
        int alpha = (geometry.slices().get(0).argb() >>> 24) & 0xFF;
        assertTrue(alpha >= 26);
    }

    @Test
    void historyWindowClipsTickIndexedSlices() {
        SpectrumModel model = modelWithPoweredTicks(5);
        model.setHistoryTicks(2);
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.normalise();

        SpectrumGeometry.Geometry geometry = SpectrumGeometry.build(
                model, config, "minecraft:overworld", 255);

        assertEquals(2, geometry.slices().size());
    }

    @Test
    void otherDimensionsAreIgnored() {
        SpectrumModel model = modelWithPoweredTicks(1);
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.normalise();

        SpectrumGeometry.Geometry geometry = SpectrumGeometry.build(
                model, config, "minecraft:the_nether", 255);

        assertTrue(geometry.slices().isEmpty());
    }
}
