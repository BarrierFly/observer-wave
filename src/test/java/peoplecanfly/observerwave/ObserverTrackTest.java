package peoplecanfly.observerwave;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import peoplecanfly.observerwave.model.ObserverKey;
import peoplecanfly.observerwave.model.ObserverTrack;
import peoplecanfly.observerwave.model.Pulse;

class ObserverTrackTest {

    private static ObserverTrack track() {
        return new ObserverTrack(new ObserverKey("minecraft:overworld", 0, 64, 0));
    }

    @Test
    void consecutivePoweredTicksMergeIntoOnePulse() {
        ObserverTrack track = track();
        track.baseline(false);
        track.sampleAt(track.nextUnit(), true, 1L);
        track.sampleAt(track.nextUnit(), true, 2L);
        track.sampleAt(track.nextUnit(), false, 3L);

        assertEquals(1, track.pulses().size());
        Pulse pulse = track.pulses().get(0);
        assertEquals(0L, pulse.startUnit());
        assertEquals(2L, pulse.endUnit());
        assertEquals(2L, pulse.lastSampleTick());
        assertEquals(2L, track.nowUnit());
    }

    @Test
    void aGapDoesNotMergePulses() {
        ObserverTrack track = track();
        track.baseline(false);
        track.sampleAt(track.nextUnit(), true, 1L);
        track.nextUnit();
        track.nextUnit();
        track.sampleAt(track.nextUnit(), true, 4L);

        assertEquals(2, track.pulses().size());
        assertEquals(0L, track.pulses().get(0).startUnit());
        assertEquals(1L, track.pulses().get(0).endUnit());
        assertEquals(3L, track.pulses().get(1).startUnit());
    }

    @Test
    void stepUnitOnlyConsumesChangedStates() {
        ObserverTrack track = track();
        track.baseline(false);
        assertTrue(track.stepAt(true, 1L));
        assertFalse(track.stepAt(true, 2L));
        assertTrue(track.stepAt(false, 3L));
        assertTrue(track.stepAt(true, 4L));

        assertEquals(2, track.pulses().size());
        assertEquals(0L, track.pulses().get(0).startUnit());
        assertEquals(1L, track.pulses().get(0).endUnit());
        assertEquals(2L, track.pulses().get(1).startUnit());
        assertEquals(3L, track.pulses().get(1).endUnit());
    }

    @Test
    void baselineDoesNotFabricateHistory() {
        ObserverTrack track = track();
        track.baseline(true);
        track.sampleAt(track.nextUnit(), true, 1L);
        track.sampleAt(track.nextUnit(), true, 2L);

        assertEquals(1, track.pulses().size());
        assertEquals(0L, track.pulses().get(0).startUnit());
        assertEquals(2L, track.pulses().get(0).endUnit());
    }

    @Test
    void pruneUsesTickAge() {
        ObserverTrack track = track();
        track.baseline(false);
        track.sampleAt(track.nextUnit(), true, 0L);

        assertEquals(0, track.prune(199L, 200, 2048));
        assertEquals(1, track.pulses().size());
        assertEquals(1, track.prune(200L, 200, 2048));
        assertTrue(track.pulses().isEmpty());
    }

    @Test
    void resetHistoryClearsUnitsAndPulses() {
        ObserverTrack track = track();
        track.baseline(false);
        track.sampleAt(track.nextUnit(), true, 1L);
        track.resetHistory();

        assertTrue(track.pulses().isEmpty());
        assertEquals(0L, track.unitCounter());
        assertFalse(track.initialized());
    }

    @Test
    void reloadDoesNotMergeAcrossUnload() {
        ObserverTrack track = track();
        track.baseline(false);
        track.sampleAt(track.nextUnit(), true, 1L);
        track.invalidate();
        track.baseline(true);
        // Event units do not advance while unavailable, so this unit equals the old end.
        track.sampleAt(track.nextUnit(), true, 2L);

        assertEquals(2, track.pulses().size());
        assertEquals(0L, track.pulses().get(0).startUnit());
        assertEquals(1L, track.pulses().get(0).endUnit());
        assertEquals(1L, track.pulses().get(1).startUnit());
        assertEquals(2L, track.pulses().get(1).endUnit());
    }

    @Test
    void restoredPulsesKeepAbsoluteUnits() {
        ObserverTrack track = track();
        track.setUnitCounter(100L);
        track.restorePulse(10L, 12L, 11L);

        assertEquals(1, track.pulses().size());
        assertEquals(10L, track.pulses().get(0).startUnit());
        assertEquals(12L, track.pulses().get(0).endUnit());
        assertEquals(99L, track.nowUnit());
    }
}
