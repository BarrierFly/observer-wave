package peoplecanfly.observerwave.client;

import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import peoplecanfly.observerwave.ObserverWave;
import peoplecanfly.observerwave.config.ObserverWaveConfig;
import peoplecanfly.observerwave.config.TimeUnit;
import peoplecanfly.observerwave.model.ObserverKey;
import peoplecanfly.observerwave.model.ObserverTrack;
import peoplecanfly.observerwave.model.SpectrumModel;
import peoplecanfly.observerwave.persist.WorldStorage;

/** Minecraft-facing glue: sampling, selection, persistence and geometry cache. */
public final class SpectrumService {

    public static final int MAX_OBSERVERS = 64;
    private static final int SAVE_INTERVAL_TICKS = 200;

    public enum AddResult {
        ADDED,
        DUPLICATE,
        NOT_OBSERVER,
        LIMIT
    }

    private final SpectrumModel model = new SpectrumModel();
    private String currentDimension;
    private String worldKey;
    private boolean samplingEnabled;
    private int ticksSinceSave;
    private SpectrumGeometry.Geometry cachedGeometry;
    private long cachedModelRevision = Long.MIN_VALUE;
    private long cachedConfigRevision = Long.MIN_VALUE;

    public SpectrumModel model() {
        return this.model;
    }

    public String currentDimension() {
        return this.currentDimension;
    }

    public String worldKey() {
        return this.worldKey;
    }

    public void tick(Minecraft client) {
        if (client.level == null) {
            return;
        }
        ObserverWaveConfig config = ObserverWaveConfig.get();
        if (!config.enabled) {
            if (this.samplingEnabled) {
                this.samplingEnabled = false;
                this.model.invalidateAll();
            }
            return;
        }
        if (!this.samplingEnabled) {
            this.samplingEnabled = true;
            this.model.invalidateAll();
        }

        String dimension = client.level.dimension().identifier().toString();
        if (!dimension.equals(this.currentDimension)) {
            this.currentDimension = dimension;
            this.model.invalidateAll();
        }
        this.model.setTimeUnit(config.timeUnit);
        this.model.setHistoryTicks(config.historyTicks);
        long now = this.model.advanceTick();

        for (ObserverTrack track : this.model.tracks()) {
            if (!track.key().dimension().equals(dimension)) {
                continue;
            }
            BlockPos pos = new BlockPos(track.key().x(), track.key().y(), track.key().z());
            boolean loaded = client.level.isLoaded(pos);
            BlockState state = loaded ? client.level.getBlockState(pos) : null;
            boolean observer = state != null && state.getBlock() instanceof ObserverBlock;
            boolean powered = observer && state.getValue(ObserverBlock.POWERED);

            if (config.timeUnit.isTickBoundary()) {
                // Consume a unit even while unavailable so the history keeps ageing.
                long unit = track.nextUnit();
                if (observer) {
                    if (!track.initialized()) {
                        track.baseline(powered);
                    } else {
                        track.sampleAt(unit, powered, now);
                    }
                } else if (track.available() || track.initialized()) {
                    track.invalidate();
                }
                this.model.bumpRevision();
                continue;
            }

            if (!observer) {
                if (track.available() || track.initialized()) {
                    track.invalidate();
                    this.model.bumpRevision();
                }
                continue;
            }
            if (!track.available()) {
                track.markAvailable();
            }
            if (!track.initialized()) {
                track.baseline(powered);
                continue;
            }
            if (config.timeUnit == TimeUnit.QUEUE && track.consumeQueueBoundary()) {
                long unit = track.nextUnit();
                track.sampleAt(unit, powered, now);
                this.model.bumpRevision();
            }
        }

        this.model.pruneAll();
        this.ticksSinceSave++;
        if (this.ticksSinceSave >= SAVE_INTERVAL_TICKS) {
            this.ticksSinceSave = 0;
            saveNow();
        }
    }

    /** Called by the block-update mixin after the client level accepted a new block state. */
    public void onBlockStateChanged(Level level, BlockPos pos, BlockState state) {
        ObserverWaveConfig config = ObserverWaveConfig.get();
        if (!config.enabled) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || level != client.level) {
            return;
        }
        ObserverKey key = new ObserverKey(level.dimension().identifier().toString(),
                pos.getX(), pos.getY(), pos.getZ());
        ObserverTrack track = this.model.get(key);
        if (track == null) {
            return;
        }
        if (!(state.getBlock() instanceof ObserverBlock)) {
            if (track.available() || track.initialized()) {
                track.invalidate();
                this.model.bumpRevision();
            }
            return;
        }
        boolean powered = state.getValue(ObserverBlock.POWERED);
        track.markAvailable();
        if (!track.initialized()) {
            track.baseline(powered);
            return;
        }
        switch (config.timeUnit) {
            case QUEUE -> track.requestQueueBoundary();
            case UPDATES -> {
                long unit = track.nextUnit();
                track.sampleAt(unit, powered, this.model.tick());
                this.model.bumpRevision();
            }
            case STEPS -> {
                if (track.stepAt(powered, this.model.tick())) {
                    this.model.bumpRevision();
                }
            }
            default -> {
            }
        }
    }

    public AddResult add(ObserverKey key) {
        if (this.model.get(key) != null) {
            return AddResult.DUPLICATE;
        }
        if (this.model.size() >= MAX_OBSERVERS) {
            return AddResult.LIMIT;
        }
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || !level.dimension().identifier().toString().equals(key.dimension())) {
            return AddResult.NOT_OBSERVER;
        }
        BlockPos pos = new BlockPos(key.x(), key.y(), key.z());
        if (!level.isLoaded(pos)) {
            return AddResult.NOT_OBSERVER;
        }
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ObserverBlock)) {
            return AddResult.NOT_OBSERVER;
        }
        ObserverTrack track = this.model.addTrack(key);
        track.baseline(state.getValue(ObserverBlock.POWERED));
        track.markAvailable();
        this.model.bumpRevision();
        return AddResult.ADDED;
    }

    public boolean remove(ObserverKey key) {
        return this.model.remove(key);
    }

    public boolean tracked(ObserverKey key) {
        return this.model.get(key) != null;
    }

    public void clear() {
        this.model.clear();
    }

    public SpectrumGeometry.Geometry geometry() {
        ObserverWaveConfig config = ObserverWaveConfig.get();
        Minecraft client = Minecraft.getInstance();
        int maxY = client.level != null ? client.level.getMaxY() : 255;
        if (this.cachedGeometry == null
                || this.cachedModelRevision != this.model.revision()
                || this.cachedConfigRevision != config.revision()) {
            this.cachedGeometry = SpectrumGeometry.build(this.model, config, this.currentDimension, maxY);
            this.cachedModelRevision = this.model.revision();
            this.cachedConfigRevision = config.revision();
        }
        return this.cachedGeometry;
    }

    public void onJoin(Minecraft client) {
        ObserverWaveConfig config = ObserverWaveConfig.get();
        this.model.clear();
        this.model.setTimeUnit(config.timeUnit);
        this.worldKey = computeWorldKey(client);
        this.currentDimension = null;
        this.samplingEnabled = config.enabled;
        this.ticksSinceSave = 0;
        this.cachedGeometry = null;
        if (this.worldKey != null) {
            WorldStorage.loadInto(this.worldKey, this.model, config.timeUnit);
        }
    }

    public void onDisconnect() {
        saveNow();
        this.model.clear();
        this.worldKey = null;
        this.currentDimension = null;
        this.samplingEnabled = false;
        this.cachedGeometry = null;
    }

    public void onConfigSaved(TimeUnit previousUnit, boolean previousEnabled) {
        ObserverWaveConfig config = ObserverWaveConfig.get();
        if (config.timeUnit != previousUnit) {
            this.model.setTimeUnit(config.timeUnit);
            saveNow();
        }
        if (config.enabled != previousEnabled) {
            this.model.invalidateAll();
        }
        this.cachedGeometry = null;
    }

    public void saveNow() {
        if (this.worldKey != null) {
            WorldStorage.save(this.worldKey, this.model, ObserverWaveConfig.get().timeUnit);
        }
    }

    private static String computeWorldKey(Minecraft client) {
        IntegratedServer integrated = client.getSingleplayerServer();
        if (integrated != null) {
            Path root = integrated.getWorldPath(LevelResource.ROOT);
            Path name = root.getFileName();
            return "singleplayer:" + (name != null ? name : root.toString());
        }
        ServerData server = client.getCurrentServer();
        if (server != null && server.ip != null && !server.ip.isBlank()) {
            return "multiplayer:" + server.ip;
        }
        ObserverWave.LOGGER.debug("No world identity available; history persistence disabled for this session");
        return null;
    }
}
