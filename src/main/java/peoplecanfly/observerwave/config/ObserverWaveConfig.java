package peoplecanfly.observerwave.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.annotations.JsonAdapter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import peoplecanfly.observerwave.ObserverWave;

/** Client configuration, persisted as {@code config/observerwave-client.json}. */
public final class ObserverWaveConfig {

    public static final int CONFIG_VERSION = 2;
    public static final double DEFAULT_HEIGHT_PER_UNIT = 1.0D / 16.0D;
    public static final double DEFAULT_SLICE_THICKNESS = DEFAULT_HEIGHT_PER_UNIT;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ObserverWaveConfig instance;
    private static long revisionCounter;

    public int configVersion = CONFIG_VERSION;
    public boolean enabled = true;
    @JsonAdapter(TimeUnitAdapter.class)
    public TimeUnit timeUnit = TimeUnit.QUEUE;
    public int historyTicks = 200;
    public double heightPerUnit = DEFAULT_HEIGHT_PER_UNIT;
    public double baseHeight = 0.0D;
    public double maxSpectrumHeight = 64.0D;
    public String color = "#33FF88";
    public double alpha = 0.75D;
    public double sliceThickness = DEFAULT_SLICE_THICKNESS;
    public boolean seeThroughBlocks = false;
    public boolean showSelectionMarker = true;

    /** Unique across instances so replacing the config object cannot alias a cached geometry. */
    private transient long revision = ++revisionCounter;

    public ObserverWaveConfig() {
    }

    public static ObserverWaveConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static ObserverWaveConfig reload() {
        instance = load();
        return instance;
    }

    public long revision() {
        return this.revision;
    }

    public int rgb() {
        return parseRgb(this.color);
    }

    public int argb() {
        int alphaByte = (int) Math.round(clamp(this.alpha, 0.05D, 1.0D) * 255.0D);
        return (alphaByte << 24) | rgb();
    }

    public void normalise() {
        int loadedVersion = this.configVersion;
        if (this.timeUnit == null) {
            this.timeUnit = TimeUnit.QUEUE;
        }
        this.historyTicks = (int) clamp(this.historyTicks, 20, 2400);
        this.heightPerUnit = clamp(this.heightPerUnit, 0.05D, 4.0D);
        this.baseHeight = clamp(this.baseHeight, 0.0D, 16.0D);
        this.maxSpectrumHeight = clamp(this.maxSpectrumHeight, 8.0D, 256.0D);
        this.maxSpectrumHeight = Math.max(this.maxSpectrumHeight, this.baseHeight + 1.0D);
        this.alpha = clamp(this.alpha, 0.05D, 1.0D);
        this.sliceThickness = clamp(this.sliceThickness, 0.001D, 0.25D);
        if (loadedVersion < 2 && Math.abs(this.sliceThickness - 0.02D) < 1.0E-9D) {
            // v1 used thin plates by default. v2 fills one unit height so a continuous signal
            // becomes a continuous solid band.
            this.sliceThickness = this.heightPerUnit;
        }
        if (!isValidRgb(this.color)) {
            this.color = "#33FF88";
        }
        this.configVersion = CONFIG_VERSION;
        this.revision = ++revisionCounter;
    }

    public void save() {
        normalise();
        try {
            Path path = configPath();
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            ObserverWave.LOGGER.warn("Failed to write {}", configPath(), e);
        }
    }

    private static ObserverWaveConfig load() {
        Path path = configPath();
        if (Files.exists(path)) {
            try {
                JsonObject json = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                ObserverWaveConfig config = GSON.fromJson(json, ObserverWaveConfig.class);
                if (config != null) {
                    int loadedVersion = config.configVersion;
                    config.normalise();
                    if (loadedVersion < CONFIG_VERSION) {
                        config.save();
                    }
                    return config;
                }
            } catch (Exception e) {
                ObserverWave.LOGGER.warn("Failed to read {}, using defaults", path, e);
            }
        }
        ObserverWaveConfig config = new ObserverWaveConfig();
        config.save();
        return config;
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("observerwave-client.json");
    }

    public static int parseRgb(String value) {
        if (value != null && value.length() == 7 && value.charAt(0) == '#') {
            try {
                return Integer.parseInt(value.substring(1), 16) & 0xFFFFFF;
            } catch (NumberFormatException ignored) {
                // Fall through to the default colour.
            }
        }
        return 0x33FF88;
    }

    private static boolean isValidRgb(String value) {
        if (value == null || value.length() != 7 || value.charAt(0) != '#') {
            return false;
        }
        for (int i = 1; i < value.length(); i++) {
            char c = Character.toLowerCase(value.charAt(i));
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                return false;
            }
        }
        return true;
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value) || value == Double.NEGATIVE_INFINITY) {
            return min;
        }
        if (value == Double.POSITIVE_INFINITY) {
            return max;
        }
        return Math.max(min, Math.min(max, value));
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "ObserverWaveConfig[unit=%s, history=%d, height/unit=%.4f, base=%.2f]",
                this.timeUnit, this.historyTicks, this.heightPerUnit, this.baseHeight);
    }
}
