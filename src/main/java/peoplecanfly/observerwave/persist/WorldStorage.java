package peoplecanfly.observerwave.persist;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import peoplecanfly.observerwave.ObserverWave;
import peoplecanfly.observerwave.config.TimeUnit;
import peoplecanfly.observerwave.model.ObserverKey;
import peoplecanfly.observerwave.model.ObserverTrack;
import peoplecanfly.observerwave.model.SpectrumModel;

/**
 * Per-world persistence for selections and history. Files live under
 * {@code config/observerwave/worlds/} and are keyed by a hash of the world identity.
 */
public final class WorldStorage {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int VERSION = 2;

    private WorldStorage() {
    }

    public static void loadInto(String worldKey, SpectrumModel model, TimeUnit currentUnit) {
        Path path = path(worldKey);
        if (!Files.exists(path)) {
            return;
        }
        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            applyJson(json, model, currentUnit);
        } catch (Exception e) {
            ObserverWave.LOGGER.warn("Failed to read observer wave history from {}", path, e);
        }
    }

    public static void save(String worldKey, SpectrumModel model, TimeUnit currentUnit) {
        Path path = path(worldKey);
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, toJson(model, currentUnit), StandardCharsets.UTF_8);
        } catch (Exception e) {
            ObserverWave.LOGGER.warn("Failed to write observer wave history to {}", path, e);
        }
    }

    static String toJson(SpectrumModel model, TimeUnit currentUnit) {
        WorldFile file = new WorldFile();
        file.timeUnit = currentUnit.name();
        file.tick = model.tick();
        for (ObserverTrack track : model.tracks()) {
            ObserverFile observer = new ObserverFile();
            observer.dimension = track.key().dimension();
            observer.x = track.key().x();
            observer.y = track.key().y();
            observer.z = track.key().z();
            observer.unitCounter = track.unitCounter();
            for (var pulse : track.pulses()) {
                PulseFile entry = new PulseFile();
                entry.startUnit = pulse.startUnit();
                entry.endUnit = pulse.endUnit();
                entry.lastSampleTick = pulse.lastSampleTick();
                observer.pulses.add(entry);
            }
            file.observers.add(observer);
        }
        return GSON.toJson(file);
    }

    static void applyJson(String json, SpectrumModel model, TimeUnit currentUnit) {
        WorldFile file = GSON.fromJson(json, WorldFile.class);
        if (file == null || file.configVersion > VERSION) {
            return;
        }
        model.setTick(file.tick);
        boolean unitsMatch = file.configVersion == VERSION
                && currentUnit.name().equalsIgnoreCase(file.timeUnit);
        if (file.observers != null) {
            for (ObserverFile observer : file.observers) {
                if (observer == null || observer.dimension == null) {
                    continue;
                }
                ObserverKey key = new ObserverKey(observer.dimension, observer.x, observer.y, observer.z);
                ObserverTrack track = new ObserverTrack(key);
                track.setUnitCounter(observer.unitCounter);
                if (unitsMatch && observer.pulses != null) {
                    for (PulseFile pulse : observer.pulses) {
                        if (pulse != null) {
                            track.restorePulse(pulse.startUnit, pulse.endUnit, pulse.lastSampleTick);
                        }
                    }
                    track.sortPulses();
                }
                model.putTrack(track);
            }
        }
        model.invalidateAll();
    }

    private static Path path(String worldKey) {
        return FabricLoader.getInstance().getConfigDir()
                .resolve("observerwave")
                .resolve("worlds")
                .resolve(hash(worldKey) + ".json");
    }

    private static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(32);
            for (int i = 0; i < 16; i++) {
                int b = bytes[i] & 0xFF;
                if (b < 16) {
                    builder.append('0');
                }
                builder.append(Integer.toHexString(b));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is required by the Java platform; this is only a defensive fallback.
            return Integer.toHexString(value.hashCode());
        }
    }

    private static final class WorldFile {
        int configVersion = VERSION;
        String timeUnit;
        long tick;
        List<ObserverFile> observers = new ArrayList<>();
    }

    private static final class ObserverFile {
        String dimension;
        int x;
        int y;
        int z;
        long unitCounter;
        List<PulseFile> pulses = new ArrayList<>();
    }

    private static final class PulseFile {
        long startUnit;
        long endUnit;
        long lastSampleTick;
    }
}
