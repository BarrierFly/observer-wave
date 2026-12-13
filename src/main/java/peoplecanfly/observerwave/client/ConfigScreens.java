package peoplecanfly.observerwave.client;

import java.util.Arrays;
import java.util.Locale;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import peoplecanfly.observerwave.ObserverWaveClient;
import peoplecanfly.observerwave.config.ObserverWaveConfig;
import peoplecanfly.observerwave.config.TimeUnit;

/** Cloth Config screen, reachable from ModMenu and {@code /observerwave config}. */
public final class ConfigScreens {

    private ConfigScreens() {
    }

    public static void open(Screen parent) {
        Minecraft.getInstance().setScreen(create(parent));
    }

    public static Screen create(Screen parent) {
        ObserverWaveConfig config = ObserverWaveConfig.get();
        TimeUnit oldUnit = config.timeUnit;
        boolean oldEnabled = config.enabled;
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("observerwave.config.title"))
                .setSavingRunnable(() -> {
                    config.save();
                    SpectrumService service = ObserverWaveClient.service();
                    if (service != null) {
                        service.onConfigSaved(oldUnit, oldEnabled);
                    }
                });
        ConfigEntryBuilder entries = builder.entryBuilder();

        ConfigCategory general = builder.getOrCreateCategory(Component.translatable("observerwave.config.general"));
        general.addEntry(entries.startBooleanToggle(Component.translatable("observerwave.config.enabled"),
                        config.enabled)
                .setDefaultValue(true)
                .setTooltip(Component.translatable("observerwave.config.enabled.tooltip"))
                .setSaveConsumer(value -> config.enabled = value)
                .build());
        general.addEntry(entries.startStringDropdownMenu(Component.translatable("observerwave.config.time_unit"),
                        config.timeUnit.id(),
                        value -> Component.translatable("observerwave.config.unit." + value))
                .setSelections(Arrays.stream(TimeUnit.values()).map(TimeUnit::id).toList())
                .setDefaultValue(TimeUnit.QUEUE.id())
                .setTooltip(Component.translatable("observerwave.config.time_unit.tooltip"))
                .setSaveConsumer(value -> config.timeUnit = TimeUnit.parse(value))
                .build());
        general.addEntry(entries.startIntSlider(Component.translatable("observerwave.config.history_ticks"),
                        config.historyTicks, 20, 2400)
                .setDefaultValue(200)
                .setTooltip(Component.translatable("observerwave.config.history_ticks.tooltip"))
                .setSaveConsumer(value -> config.historyTicks = value)
                .build());
        general.addEntry(entries.startBooleanToggle(Component.translatable("observerwave.config.marker"),
                        config.showSelectionMarker)
                .setDefaultValue(true)
                .setTooltip(Component.translatable("observerwave.config.marker.tooltip"))
                .setSaveConsumer(value -> config.showSelectionMarker = value)
                .build());
        general.addEntry(entries.startBooleanToggle(Component.translatable("observerwave.config.see_through"),
                        config.seeThroughBlocks)
                .setDefaultValue(false)
                .setTooltip(Component.translatable("observerwave.config.see_through.tooltip"))
                .setSaveConsumer(value -> config.seeThroughBlocks = value)
                .build());

        ConfigCategory timeline = builder.getOrCreateCategory(Component.translatable("observerwave.config.timeline"));
        timeline.addEntry(entries.startDoubleField(Component.translatable("observerwave.config.height_per_unit"),
                        config.heightPerUnit)
                .setDefaultValue(ObserverWaveConfig.DEFAULT_HEIGHT_PER_UNIT)
                .setMin(0.05D)
                .setMax(4.0D)
                .setTooltip(Component.translatable("observerwave.config.height_per_unit.tooltip"))
                .setSaveConsumer(value -> config.heightPerUnit = value)
                .build());
        timeline.addEntry(entries.startDoubleField(Component.translatable("observerwave.config.base_height"),
                        config.baseHeight)
                .setDefaultValue(0.0D)
                .setMin(0.0D)
                .setMax(16.0D)
                .setTooltip(Component.translatable("observerwave.config.base_height.tooltip"))
                .setSaveConsumer(value -> config.baseHeight = value)
                .build());
        timeline.addEntry(entries.startDoubleField(Component.translatable("observerwave.config.max_height"),
                        config.maxSpectrumHeight)
                .setDefaultValue(64.0D)
                .setMin(8.0D)
                .setMax(256.0D)
                .setTooltip(Component.translatable("observerwave.config.max_height.tooltip"))
                .setSaveConsumer(value -> config.maxSpectrumHeight = value)
                .build());

        ConfigCategory appearance = builder.getOrCreateCategory(Component.translatable("observerwave.config.appearance"));
        appearance.addEntry(entries.startColorField(Component.translatable("observerwave.config.color"),
                        config.rgb())
                .setDefaultValue(0x33FF88)
                .setSaveConsumer(value -> config.color = String.format(Locale.ROOT, "#%06X", value & 0xFFFFFF))
                .build());
        appearance.addEntry(entries.startDoubleField(Component.translatable("observerwave.config.alpha"),
                        config.alpha)
                .setDefaultValue(0.75D)
                .setMin(0.05D)
                .setMax(1.0D)
                .setSaveConsumer(value -> config.alpha = value)
                .build());
        appearance.addEntry(entries.startDoubleField(Component.translatable("observerwave.config.thickness"),
                        config.sliceThickness)
                .setDefaultValue(ObserverWaveConfig.DEFAULT_SLICE_THICKNESS)
                .setMin(0.001D)
                .setMax(0.25D)
                .setTooltip(Component.translatable("observerwave.config.thickness.tooltip"))
                .setSaveConsumer(value -> config.sliceThickness = value)
                .build());

        return builder.build();
    }
}
