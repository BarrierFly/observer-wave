package peoplecanfly.observerwave;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import peoplecanfly.observerwave.config.ObserverWaveConfig;
import peoplecanfly.observerwave.config.TimeUnit;

class ConfigTest {

    @Test
    void timeUnitParsingIsCaseInsensitive() {
        assertEquals(TimeUnit.TICKS, TimeUnit.parse("ticks"));
        assertEquals(TimeUnit.TICKS, TimeUnit.parse("TICKS"));
        assertEquals(TimeUnit.QUEUE, TimeUnit.parse("unknown"));
        assertEquals(TimeUnit.QUEUE, TimeUnit.parse(null));
    }

    @Test
    void queueUsesTheTickBoundary() {
        assertTrue(TimeUnit.QUEUE.isTickBoundary());
        assertFalse(TimeUnit.QUEUE.isEventBoundary());
        assertTrue(TimeUnit.UPDATES.isEventBoundary());
    }

    @Test
    void v1DefaultThicknessMigratesToOneUnitHeight() {
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.configVersion = 1;
        config.heightPerUnit = 0.25D;
        config.sliceThickness = 0.02D;

        config.normalise();

        assertEquals(ObserverWaveConfig.CONFIG_VERSION, config.configVersion);
        assertEquals(0.25D, config.sliceThickness);
    }

    @Test
    void v1CustomThicknessIsKept() {
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.configVersion = 1;
        config.heightPerUnit = 0.25D;
        config.sliceThickness = 0.1D;

        config.normalise();

        assertEquals(0.1D, config.sliceThickness);
    }

    @Test
    void normaliseClampsValues() {
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.historyTicks = -1;
        config.heightPerUnit = 0.0D;
        config.baseHeight = -5.0D;
        config.maxSpectrumHeight = 1.0D;
        config.alpha = 2.0D;
        config.sliceThickness = 0.0D;
        config.color = "nope";
        config.timeUnit = null;

        config.normalise();

        assertEquals(20, config.historyTicks);
        assertEquals(0.05D, config.heightPerUnit);
        assertEquals(0.0D, config.baseHeight);
        assertEquals(8.0D, config.maxSpectrumHeight);
        assertEquals(1.0D, config.alpha);
        assertEquals(0.001D, config.sliceThickness);
        assertEquals("#33FF88", config.color);
        assertEquals(TimeUnit.QUEUE, config.timeUnit);
    }

    @Test
    void crossFieldRuleKeepsOneBlockOfRoom() {
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.baseHeight = 16.0D;
        config.maxSpectrumHeight = 8.0D;

        config.normalise();

        assertEquals(17.0D, config.maxSpectrumHeight);
    }

    @Test
    void colourParsingFallsBack() {
        assertEquals(0x33FF88, ObserverWaveConfig.parseRgb("#33FF88"));
        assertEquals(0x33FF88, ObserverWaveConfig.parseRgb("not a colour"));
        assertEquals(0x000000, ObserverWaveConfig.parseRgb("#000000"));
    }
}
