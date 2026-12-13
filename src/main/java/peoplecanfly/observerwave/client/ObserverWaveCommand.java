package peoplecanfly.observerwave.client;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import peoplecanfly.observerwave.ObserverWaveClient;
import peoplecanfly.observerwave.config.ObserverWaveConfig;
import peoplecanfly.observerwave.config.TimeUnit;
import peoplecanfly.observerwave.model.ObserverKey;
import peoplecanfly.observerwave.model.ObserverTrack;

/** Client-side {@code /observerwave} command tree. */
public final class ObserverWaveCommand {

    private static final int MAX_REGION_VOLUME = 32768;

    private ObserverWaveCommand() {
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                ClientCommandManager.literal("observerwave")
                        .then(ClientCommandManager.literal("add")
                                .executes(ObserverWaveCommand::addLookedAt)
                                .then(ClientCommandManager.argument("pos", new ClientPosArgument())
                                        .executes(ObserverWaveCommand::addOne)
                                        .then(ClientCommandManager.argument("to", new ClientPosArgument())
                                                .executes(ctx -> region(ctx, RegionAction.ADD)))))
                        .then(ClientCommandManager.literal("remove")
                                .executes(ObserverWaveCommand::removeLookedAt)
                                .then(ClientCommandManager.argument("pos", new ClientPosArgument())
                                        .executes(ObserverWaveCommand::removeOne)
                                        .then(ClientCommandManager.argument("to", new ClientPosArgument())
                                                .executes(ctx -> region(ctx, RegionAction.REMOVE)))))
                        .then(ClientCommandManager.literal("toggle")
                                .executes(ObserverWaveCommand::toggleLookedAt)
                                .then(ClientCommandManager.argument("pos", new ClientPosArgument())
                                        .executes(ObserverWaveCommand::toggleOne)
                                        .then(ClientCommandManager.argument("to", new ClientPosArgument())
                                                .executes(ctx -> region(ctx, RegionAction.TOGGLE)))))
                        .then(ClientCommandManager.literal("clear").executes(ObserverWaveCommand::clear))
                        .then(ClientCommandManager.literal("list").executes(ObserverWaveCommand::list))
                        .then(ClientCommandManager.literal("config").executes(ObserverWaveCommand::config))
                        .then(ClientCommandManager.literal("reload").executes(ObserverWaveCommand::reload))
                        .then(ClientCommandManager.literal("status").executes(ObserverWaveCommand::status))
        ));
    }

    private static SpectrumService service() {
        return ObserverWaveClient.service();
    }

    private static int addLookedAt(CommandContext<FabricClientCommandSource> ctx) {
        BlockPos pos = lookedAt();
        if (pos == null) {
            ctx.getSource().sendError(Component.translatable("observerwave.command.look_at"));
            return 0;
        }
        return add(ctx, pos);
    }

    private static int addOne(CommandContext<FabricClientCommandSource> ctx) {
        return add(ctx, pos(ctx, "pos"));
    }

    private static int add(CommandContext<FabricClientCommandSource> ctx, BlockPos pos) {
        SpectrumService service = service();
        if (service == null) {
            return 0;
        }
        ObserverKey key = key(ctx.getSource(), pos);
        SpectrumService.AddResult result = service.add(key);
        switch (result) {
            case ADDED -> {
                service.saveNow();
                ctx.getSource().sendFeedback(Component.translatable("observerwave.command.added", key.posString()));
                return 1;
            }
            case DUPLICATE -> {
                ctx.getSource().sendError(Component.translatable("observerwave.command.duplicate", key.posString()));
                return 0;
            }
            case LIMIT -> {
                ctx.getSource().sendError(Component.translatable("observerwave.command.limit",
                        SpectrumService.MAX_OBSERVERS));
                return 0;
            }
            case NOT_OBSERVER -> {
                ctx.getSource().sendError(Component.translatable("observerwave.command.not_observer",
                        key.posString()));
                return 0;
            }
            default -> {
                return 0;
            }
        }
    }

    private static int removeLookedAt(CommandContext<FabricClientCommandSource> ctx) {
        BlockPos pos = lookedAt();
        if (pos == null) {
            ctx.getSource().sendError(Component.translatable("observerwave.command.look_at"));
            return 0;
        }
        return remove(ctx, pos);
    }

    private static int removeOne(CommandContext<FabricClientCommandSource> ctx) {
        return remove(ctx, pos(ctx, "pos"));
    }

    private static int remove(CommandContext<FabricClientCommandSource> ctx, BlockPos pos) {
        SpectrumService service = service();
        if (service == null) {
            return 0;
        }
        ObserverKey key = key(ctx.getSource(), pos);
        if (!service.remove(key)) {
            ctx.getSource().sendError(Component.translatable("observerwave.command.not_tracked", key.posString()));
            return 0;
        }
        service.saveNow();
        ctx.getSource().sendFeedback(Component.translatable("observerwave.command.removed", key.posString()));
        return 1;
    }

    private static int toggleLookedAt(CommandContext<FabricClientCommandSource> ctx) {
        BlockPos pos = lookedAt();
        if (pos == null) {
            ctx.getSource().sendError(Component.translatable("observerwave.command.look_at"));
            return 0;
        }
        return toggle(ctx, pos);
    }

    private static int toggleOne(CommandContext<FabricClientCommandSource> ctx) {
        return toggle(ctx, pos(ctx, "pos"));
    }

    private static int toggle(CommandContext<FabricClientCommandSource> ctx, BlockPos pos) {
        SpectrumService service = service();
        if (service == null) {
            return 0;
        }
        ObserverKey key = key(ctx.getSource(), pos);
        if (service.tracked(key)) {
            service.remove(key);
            service.saveNow();
            ctx.getSource().sendFeedback(Component.translatable("observerwave.command.toggled_off", key.posString()));
            return 1;
        }
        return switch (service.add(key)) {
            case ADDED -> {
                service.saveNow();
                ctx.getSource().sendFeedback(
                        Component.translatable("observerwave.command.toggled_on", key.posString()));
                yield 1;
            }
            case DUPLICATE -> {
                ctx.getSource().sendError(Component.translatable("observerwave.command.duplicate",
                        key.posString()));
                yield 0;
            }
            case LIMIT -> {
                ctx.getSource().sendError(Component.translatable("observerwave.command.limit",
                        SpectrumService.MAX_OBSERVERS));
                yield 0;
            }
            case NOT_OBSERVER -> {
                ctx.getSource().sendError(Component.translatable("observerwave.command.not_observer",
                        key.posString()));
                yield 0;
            }
        };
    }

    private enum RegionAction {
        ADD,
        REMOVE,
        TOGGLE
    }

    private static int region(CommandContext<FabricClientCommandSource> ctx, RegionAction action) {
        SpectrumService service = service();
        if (service == null) {
            return 0;
        }
        Vec3 origin = ctx.getSource().getPosition();
        BlockPos first = BlockPos.containing(ctx.getArgument("pos", ClientPosArgument.Pos.class).resolve(origin));
        BlockPos second = BlockPos.containing(ctx.getArgument("to", ClientPosArgument.Pos.class).resolve(origin));
        long volume = (long) (Math.abs(first.getX() - second.getX()) + 1)
                * (Math.abs(first.getY() - second.getY()) + 1)
                * (Math.abs(first.getZ() - second.getZ()) + 1);
        if (volume > MAX_REGION_VOLUME) {
            ctx.getSource().sendError(Component.translatable("observerwave.command.region.too_large",
                    volume, MAX_REGION_VOLUME));
            return 0;
        }
        int minX = Math.min(first.getX(), second.getX());
        int minY = Math.min(first.getY(), second.getY());
        int minZ = Math.min(first.getZ(), second.getZ());
        int maxX = Math.max(first.getX(), second.getX());
        int maxY = Math.max(first.getY(), second.getY());
        int maxZ = Math.max(first.getZ(), second.getZ());
        String dimension = ctx.getSource().getWorld().dimension().identifier().toString();
        int added = 0;
        int removed = 0;
        int duplicates = 0;
        int notObservers = 0;
        boolean limitReached = false;

        for (BlockPos mutable : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            if (action == RegionAction.ADD && service.model().size() >= SpectrumService.MAX_OBSERVERS) {
                limitReached = true;
                break;
            }
            if (!ctx.getSource().getWorld().isLoaded(mutable)) {
                continue;
            }
            BlockState state = ctx.getSource().getWorld().getBlockState(mutable);
            boolean isObserver = state.getBlock() instanceof ObserverBlock;
            ObserverKey key = new ObserverKey(dimension, mutable.getX(), mutable.getY(), mutable.getZ());
            boolean tracked = service.tracked(key);
            switch (action) {
                case ADD -> {
                    if (!isObserver) {
                        notObservers++;
                    } else if (tracked) {
                        duplicates++;
                    } else {
                        SpectrumService.AddResult result = service.add(key);
                        if (result == SpectrumService.AddResult.ADDED) {
                            added++;
                        } else if (result == SpectrumService.AddResult.LIMIT) {
                            limitReached = true;
                        }
                    }
                }
                case REMOVE -> {
                    if (tracked && service.remove(key)) {
                        removed++;
                    }
                }
                case TOGGLE -> {
                    if (tracked) {
                        if (service.remove(key)) {
                            removed++;
                        }
                    } else if (!isObserver) {
                        notObservers++;
                    } else {
                        SpectrumService.AddResult result = service.add(key);
                        if (result == SpectrumService.AddResult.ADDED) {
                            added++;
                        } else if (result == SpectrumService.AddResult.LIMIT) {
                            limitReached = true;
                        }
                    }
                }
            }
        }
        service.saveNow();
        if (action == RegionAction.ADD) {
            ctx.getSource().sendFeedback(Component.translatable("observerwave.command.region.added",
                    added, duplicates, notObservers));
        } else if (action == RegionAction.REMOVE) {
            ctx.getSource().sendFeedback(Component.translatable("observerwave.command.region.removed", removed));
        } else {
            ctx.getSource().sendFeedback(Component.translatable("observerwave.command.region.toggled",
                    added, removed));
        }
        if (limitReached) {
            ctx.getSource().sendFeedback(Component.translatable("observerwave.command.region.limit",
                    SpectrumService.MAX_OBSERVERS));
        }
        return added + removed > 0 ? 1 : 0;
    }

    private static int clear(CommandContext<FabricClientCommandSource> ctx) {
        SpectrumService service = service();
        if (service == null) {
            return 0;
        }
        int count = service.model().size();
        service.clear();
        service.saveNow();
        ctx.getSource().sendFeedback(Component.translatable("observerwave.command.cleared", count));
        return count > 0 ? 1 : 0;
    }

    private static int list(CommandContext<FabricClientCommandSource> ctx) {
        SpectrumService service = service();
        if (service == null) {
            return 0;
        }
        if (service.model().size() == 0) {
            ctx.getSource().sendFeedback(Component.translatable("observerwave.command.none"));
            return 0;
        }
        ctx.getSource().sendFeedback(Component.translatable("observerwave.command.list.header",
                service.model().size()));
        for (ObserverTrack track : service.model().tracks()) {
            Component available = Component.translatable(track.available()
                    ? "observerwave.command.yes" : "observerwave.command.no");
            ctx.getSource().sendFeedback(Component.translatable("observerwave.command.list.entry",
                    track.key().dimension(), track.key().posString(), track.pulses().size(), available));
        }
        return 1;
    }

    private static int status(CommandContext<FabricClientCommandSource> ctx) {
        SpectrumService service = service();
        if (service == null) {
            return 0;
        }
        ObserverWaveConfig config = ObserverWaveConfig.get();
        ctx.getSource().sendFeedback(Component.translatable("observerwave.command.status",
                config.timeUnit.id(),
                config.historyTicks,
                format(config.heightPerUnit),
                format(config.baseHeight),
                format(config.maxSpectrumHeight),
                service.model().size()));
        ctx.getSource().sendFeedback(Component.translatable("observerwave.command.status.world",
                service.worldKey() == null ? "-" : service.worldKey(),
                service.currentDimension() == null ? "-" : service.currentDimension()));
        return 1;
    }

    private static int config(CommandContext<FabricClientCommandSource> ctx) {
        if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
            ctx.getSource().sendError(Component.translatable("observerwave.command.config_missing"));
            return 0;
        }
        ConfigScreens.open(null);
        return 1;
    }

    private static int reload(CommandContext<FabricClientCommandSource> ctx) {
        SpectrumService service = service();
        if (service == null) {
            return 0;
        }
        ObserverWaveConfig old = ObserverWaveConfig.get();
        TimeUnit oldUnit = old.timeUnit;
        boolean oldEnabled = old.enabled;
        ObserverWaveConfig.reload();
        service.onConfigSaved(oldUnit, oldEnabled);
        ctx.getSource().sendFeedback(Component.translatable("observerwave.command.reloaded"));
        return 1;
    }

    private static BlockPos pos(CommandContext<FabricClientCommandSource> ctx, String name) {
        ClientPosArgument.Pos argument = ctx.getArgument(name, ClientPosArgument.Pos.class);
        return BlockPos.containing(argument.resolve(ctx.getSource().getPosition()));
    }

    private static BlockPos lookedAt() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : null;
    }

    private static ObserverKey key(FabricClientCommandSource source, BlockPos pos) {
        return new ObserverKey(source.getWorld().dimension().identifier().toString(),
                pos.getX(), pos.getY(), pos.getZ());
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }
}
