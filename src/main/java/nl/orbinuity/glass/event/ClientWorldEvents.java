package nl.orbinuity.glass.event;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;

public final class ClientWorldEvents {
    private ClientWorldEvents() {}

    public static final GlassEvent<Level> LOAD = GlassEvent.create();
    public static final GlassEvent<Level> UNLOAD = GlassEvent.create();
    public static final GlassEvent<Level> TICK_START = GlassEvent.create();
    public static final GlassEvent<Level> TICK_END = GlassEvent.create();

    public static final GlassEvent<Chunk> CHUNK_LOAD = GlassEvent.create();
    public static final GlassEvent<Chunk> CHUNK_UNLOAD = GlassEvent.create();

    public static final GlassEvent<EntityAdd> ENTITY_ADD = GlassEvent.create();
    public static final GlassEvent<EntityRemove> ENTITY_REMOVE = GlassEvent.create();

    public record Level(ClientLevel level) {}
    public record Chunk(ClientLevel level, LevelChunk chunk) {}
    public record EntityAdd(ClientLevel level, Entity entity) {}
    public record EntityRemove(ClientLevel level, Entity entity, Entity.RemovalReason reason) {}
}