package nl.orbinuity.glass.event;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;

public final class ServerLifecycleEvents {
    private ServerLifecycleEvents() {}

    public static final GlassEvent<ServerState> STARTING = GlassEvent.create();
    public static final GlassEvent<ServerState> STARTED = GlassEvent.create();
    public static final GlassEvent<ServerState> STOPPING = GlassEvent.create();
    public static final GlassEvent<ServerState> STOPPED = GlassEvent.create();

    public static final GlassEvent<Tick> TICK_START = GlassEvent.create();
    public static final GlassEvent<Tick> TICK_END = GlassEvent.create();

    public static final GlassEvent<Save> SAVE_START = GlassEvent.create();
    public static final GlassEvent<Save> SAVE_END = GlassEvent.create();

    public static final GlassEvent<DatapackReload> DATAPACK_RELOAD_START = GlassEvent.create();
    public static final GlassEvent<DatapackReload> DATAPACK_RELOAD_END = GlassEvent.create();

    public static final GlassEvent<RegisterCommands> REGISTER_COMMANDS = GlassEvent.create();
    public static final GlassEvent<CommandExecute> COMMAND_EXECUTE = GlassEvent.create();

    public record ServerState(MinecraftServer server) {}
    public record Tick(MinecraftServer server) {}
    public record Save(MinecraftServer server, boolean suppressLog, boolean flush, boolean force) {}
    public record DatapackReload(MinecraftServer server) {}

    public record RegisterCommands(
            CommandDispatcher<CommandSourceStack> dispatcher,
            CommandBuildContext buildContext,
            Commands.CommandSelection environment
    ) {}

    public static final class CommandExecute extends CancellableEvent {
        private final ParseResults<CommandSourceStack> parseResults;
        private final String command;

        public CommandExecute(ParseResults<CommandSourceStack> parseResults, String command) {
            this.parseResults = parseResults;
            this.command = command;
        }

        public ParseResults<CommandSourceStack> parseResults() { return this.parseResults; }
        public CommandSourceStack source() { return this.parseResults.getContext().getSource(); }
        public String command() { return this.command; }
    }
}