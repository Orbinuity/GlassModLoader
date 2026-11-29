package nl.orbinuity.glass.event;

import net.minecraft.client.Minecraft;

public final class ClientLifecycleEvents {
    private ClientLifecycleEvents() {}

    public static final GlassEvent<Client> STARTED = GlassEvent.create();
    public static final GlassEvent<Client> STOPPING = GlassEvent.create();
    public static final GlassEvent<Client> TICK_START = GlassEvent.create();
    public static final GlassEvent<Client> TICK_END = GlassEvent.create();
    public static final GlassEvent<Client> RESOURCES_RELOADED = GlassEvent.create();
    public static final GlassEvent<PauseChange> PAUSE_CHANGE = GlassEvent.create();

    public record Client(Minecraft client) {}
    public record PauseChange(Minecraft client, boolean paused) {}
}