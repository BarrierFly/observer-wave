package peoplecanfly.observerwave.persist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import peoplecanfly.observerwave.config.TimeUnit;
import peoplecanfly.observerwave.model.ObserverKey;
import peoplecanfly.observerwave.model.ObserverTrack;
import peoplecanfly.observerwave.model.SpectrumModel;

class WorldStorageTest {

    private static SpectrumModel sampleModel() {
        SpectrumModel model = new SpectrumModel();
        model.setTimeUnit(TimeUnit.TICKS);
        model.setTick(10L);
        ObserverTrack track = model.addTrack(new ObserverKey("minecraft:overworld", 1, 64, -3));
        track.setUnitCounter(12L);
        track.restorePulse(3L, 5L, 4L);
        return model;
    }

    @Test
    void roundTripKeepsSelectionsUnitsAndPulses() {
        SpectrumModel model = sampleModel();
        String json = WorldStorage.toJson(model, TimeUnit.TICKS);

        SpectrumModel restored = new SpectrumModel();
        restored.setTimeUnit(TimeUnit.TICKS);
        WorldStorage.applyJson(json, restored, TimeUnit.TICKS);

        assertEquals(10L, restored.tick());
        ObserverTrack track = restored.get(new ObserverKey("minecraft:overworld", 1, 64, -3));
        assertNotNull(track);
        assertEquals(12L, track.unitCounter());
        assertEquals(1, track.pulses().size());
        assertEquals(3L, track.pulses().get(0).startUnit());
        assertEquals(5L, track.pulses().get(0).endUnit());
    }

    @Test
    void changedUnitKeepsSelectionButDropsHistory() {
        SpectrumModel model = sampleModel();
        String json = WorldStorage.toJson(model, TimeUnit.TICKS);

        SpectrumModel restored = new SpectrumModel();
        restored.setTimeUnit(TimeUnit.QUEUE);
        WorldStorage.applyJson(json, restored, TimeUnit.QUEUE);

        ObserverTrack track = restored.get(new ObserverKey("minecraft:overworld", 1, 64, -3));
        assertNotNull(track);
        assertTrue(track.pulses().isEmpty());
    }

    @Test
    void oldHistoryVersionKeepsSelectionsButDropsPulses() {
        SpectrumModel model = sampleModel();
        String json = WorldStorage.toJson(model, TimeUnit.TICKS).replace("\"configVersion\": 2",
                "\"configVersion\": 1");

        SpectrumModel restored = new SpectrumModel();
        restored.setTimeUnit(TimeUnit.TICKS);
        WorldStorage.applyJson(json, restored, TimeUnit.TICKS);

        assertEquals(1, restored.size());
        ObserverTrack track = restored.get(new ObserverKey("minecraft:overworld", 1, 64, -3));
        assertNotNull(track);
        assertTrue(track.pulses().isEmpty());
    }

    @Test
    void futureConfigVersionIsIgnored() {
        SpectrumModel model = sampleModel();
        SpectrumModel restored = new SpectrumModel();
        WorldStorage.applyJson("{\"configVersion\":99}", restored, TimeUnit.TICKS);

        assertEquals(0, restored.size());
    }
}
