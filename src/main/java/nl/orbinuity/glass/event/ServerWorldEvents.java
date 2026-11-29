package nl.orbinuity.glass.event;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.loot.LootTable;

public final class ServerWorldEvents {
    private ServerWorldEvents() {}

    public static final GlassEvent<LevelState> LEVEL_LOAD = GlassEvent.create();
    public static final GlassEvent<LevelState> LEVEL_UNLOAD = GlassEvent.create();
    public static final GlassEvent<LevelTick> LEVEL_TICK_START = GlassEvent.create();
    public static final GlassEvent<LevelTick> LEVEL_TICK_END = GlassEvent.create();

    public static final GlassEvent<Chunk> CHUNK_LOAD = GlassEvent.create();
    public static final GlassEvent<Chunk> CHUNK_UNLOAD = GlassEvent.create();
    public static final GlassEvent<Chunk> CHUNK_SAVE = GlassEvent.create();

    public static final GlassEvent<ExplosionStart> EXPLOSION_START = GlassEvent.create();
    public static final GlassEvent<ExplosionDetonate> EXPLOSION_DETONATE = GlassEvent.create();

    public static final GlassEvent<WeatherChange> WEATHER_CHANGE = GlassEvent.create();
    public static final GlassEvent<LootTableLoad> LOOT_TABLE_LOAD = GlassEvent.create();

    public record LevelState(MinecraftServer server, ServerLevel level) {}
    public record LevelTick(ServerLevel level) {}
    public record Chunk(ServerLevel level, LevelChunk chunk) {}

    public static final class ExplosionStart extends CancellableEvent {
        private final ServerLevel level;
        private final Explosion explosion;

        public ExplosionStart(ServerLevel level, Explosion explosion) {
            this.level = level;
            this.explosion = explosion;
        }

        public ServerLevel level() { return this.level; }
        public Explosion explosion() { return this.explosion; }
    }

    public record ExplosionDetonate(
            ServerLevel level,
            Explosion explosion,
            List<BlockPos> affectedBlocks,
            List<Entity> affectedEntities
    ) {}

    public static final class WeatherChange extends CancellableEvent {
        private final ServerLevel level;
        private boolean raining;
        private boolean thundering;

        public WeatherChange(ServerLevel level, boolean raining, boolean thundering) {
            this.level = level;
            this.raining = raining;
            this.thundering = thundering;
        }

        public ServerLevel level() { return this.level; }
        public boolean isRaining() { return this.raining; }
        public void setRaining(boolean raining) { this.raining = raining; }
        public boolean isThundering() { return this.thundering; }
        public void setThundering(boolean thundering) { this.thundering = thundering; }
    }

    public static final class LootTableLoad {
        private final Identifier id;
        private LootTable table;

        public LootTableLoad(ResourceKey<LootTable> id, LootTable table) {
            this.id = id.identifier();
            this.table = table;
        }

        public Identifier id() { return this.id; }
        public LootTable table() { return this.table; }
        public void setTable(LootTable table) { this.table = table; }
    }
}