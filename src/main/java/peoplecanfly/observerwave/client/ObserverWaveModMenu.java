package peoplecanfly.observerwave.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;

/** ModMenu integration. Cloth is optional, so the screen class is only touched when present. */
public final class ObserverWaveModMenu implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> {
            if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
                return null;
            }
            return ConfigScreens.create(parent);
        };
    }
}
