package peoplecanfly.observerwave;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import peoplecanfly.observerwave.client.ObserverWaveCommand;
import peoplecanfly.observerwave.client.SpectrumService;
import peoplecanfly.observerwave.config.ObserverWaveConfig;
import peoplecanfly.observerwave.version.RenderCompat;

public final class ObserverWaveClient implements ClientModInitializer {

    private static SpectrumService service;

    public static SpectrumService service() {
        return service;
    }

    @Override
    public void onInitializeClient() {
        ObserverWaveConfig.get();
        service = new SpectrumService();
        RenderCompat.register();
        ObserverWaveCommand.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> service.tick(client));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> service.onJoin(client));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> service.onDisconnect());
    }
}
