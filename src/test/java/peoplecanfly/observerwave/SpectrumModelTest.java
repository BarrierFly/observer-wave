package peoplecanfly.observerwave;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import peoplecanfly.observerwave.config.TimeUnit;
import peoplecanfly.observerwave.model.ObserverKey;
import peoplecanfly.observerwave.model.ObserverTrack;
import peoplecanfly.observerwave.model.SpectrumModel;

class SpectrumModelTest {

    @Test
    void changingUnitResetsHistoryButKeepsSelections() {
        SpectrumModel model = new SpectrumModel();
        ObserverKey key = new ObserverKey("minecraft:overworld", 1, 2, 3);
        ObserverTrack track = model.addTrack(key);
        track.baseline(false);
        track.sampleAt(track.nextUnit(), true, 1L);
        assertEquals(1, track.pulses().size());

        model.setTimeUnit(TimeUnit.TICKS);
        assertEquals(1, model.size());
        assertTrue(track.pulses().isEmpty());
        assertEquals(0L, track.unitCounter());
    }

    @Test
    void settingTheSameUnitDoesNotResetHistory() {
        SpectrumModel model = new SpectrumModel();
        ObserverTrack track = model.addTrack(new ObserverKey("minecraft:overworld", 0, 0, 0));
        track.baseline(false);
        track.sampleAt(track.nextUnit(), true, 1L);

        model.setTimeUnit(model.timeUnit());
        assertEquals(1, track.pulses().size());
    }

    @Test
    void pruneAllUsesModelTickAndHistory() {
        SpectrumModel model = new SpectrumModel();
        ObserverTrack track = model.addTrack(new ObserverKey("minecraft:overworld", 0, 0, 0));
        track.baseline(false);
        track.sampleAt(track.nextUnit(), true, 0L);
        model.setTick(200L);
        model.setHistoryTicks(200);

        model.pruneAll();
        assertTrue(track.pulses().isEmpty());
    }

    @Test
    void removingATrackBumpsRevision() {
        SpectrumModel model = new SpectrumModel();
        ObserverKey key = new ObserverKey("minecraft:overworld", 0, 0, 0);
        model.addTrack(key);
        long before = model.revision();
        assertTrue(model.remove(key));
        assertTrue(model.revision() > before);
        assertEquals(0, model.size());
    }
}
