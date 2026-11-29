package net.minecraft.server;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.ValidationContextSource;
import nl.orbinuity.glass.event.ServerWorldEvents;
import org.slf4j.Logger;

public class ReloadableServerRegistries {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final RegistrationInfo DEFAULT_REGISTRATION_INFO = new RegistrationInfo(Optional.empty(), Lifecycle.experimental());

    public ReloadableServerRegistries() {
    }

    public static CompletableFuture<LoadResult> reload(final LayeredRegistryAccess<RegistryLayer> context, final List<Registry.PendingTags<?>> updatedContextTags, final ResourceManager manager, final Executor executor) {
        List<HolderLookup.RegistryLookup<?>> contextRegistriesWithTags = TagLoader.buildUpdatedLookups(context.getAccessForLoading(RegistryLayer.RELOADABLE), updatedContextTags);
        HolderLookup.Provider loadingContextWithTags = Provider.create(contextRegistriesWithTags.stream());
        return RegistryDataLoader.load(manager, contextRegistriesWithTags, RegistryDataLoader.RELOADABLE_REGISTRIES, executor).thenApplyAsync((newlyLoadedRegistries) -> createAndValidateFullContext(context, loadingContextWithTags, newlyLoadedRegistries), executor);
    }

    private static LoadResult createAndValidateFullContext(final LayeredRegistryAccess<RegistryLayer> contextLayers, final HolderLookup.Provider contextLookupWithUpdatedTags, final RegistryAccess.Frozen reloadableRegistries) {
        RegistryAccess.Frozen finalRegistries = applyLootTableEvents(reloadableRegistries);
        LayeredRegistryAccess<RegistryLayer> fullLayers = contextLayers.replaceFrom(RegistryLayer.RELOADABLE, finalRegistries);
        HolderLookup.Provider fullLookupWithUpdatedTags = concatenateLookups(contextLookupWithUpdatedTags, finalRegistries);
        validateLootRegistries(fullLookupWithUpdatedTags);
        return new LoadResult(fullLayers, fullLookupWithUpdatedTags);
    }

    @SuppressWarnings("unchecked")
    private static RegistryAccess.Frozen applyLootTableEvents(final RegistryAccess.Frozen reloadableRegistries) {
        if (!ServerWorldEvents.LOOT_TABLE_LOAD.hasListeners()) {
            return reloadableRegistries;
        }

        List<Registry<?>> updatedRegistries = reloadableRegistries.registries().map((entry) -> {
            if (entry.key().equals(Registries.LOOT_TABLE)) {
                Registry<LootTable> original = (Registry<LootTable>) entry.value();
                MappedRegistry<LootTable> modified = new MappedRegistry<>(Registries.LOOT_TABLE, Lifecycle.experimental());

                for (Map.Entry<ResourceKey<LootTable>, LootTable> lootEntry : original.entrySet()) {
                    ResourceKey<LootTable> key = lootEntry.getKey();
                    LootTable table = lootEntry.getValue();
                    ServerWorldEvents.LootTableLoad event = ServerWorldEvents.LOOT_TABLE_LOAD.post(
                            new ServerWorldEvents.LootTableLoad(key, table)
                    );
                    LootTable result = event.table();
                    if (result != null) {
                        modified.register(key, result, DEFAULT_REGISTRATION_INFO);
                    }
                }

                return (Registry<?>) modified.freeze();
            }

            return (Registry<?>) entry.value();
        }).toList();

        return new RegistryAccess.ImmutableRegistryAccess(updatedRegistries).freeze();
    }

    private static HolderLookup.Provider concatenateLookups(final HolderLookup.Provider first, final HolderLookup.Provider second) {
        return Provider.create(Stream.concat(first.listRegistries(), second.listRegistries()));
    }

    private static void validateLootRegistries(final HolderLookup.Provider fullContextWithNewTags) {
        ProblemReporter.Collector problems = new ProblemReporter.Collector();
        ValidationContextSource contextSource = new ValidationContextSource(problems, fullContextWithNewTags);
        LootDataType.values().forEach((lootDataType) -> lootDataType.runValidation(contextSource, fullContextWithNewTags));
        problems.forEach((id, problem) -> LOGGER.warn("Found loot table element validation problem in {}: {}", id, problem.description()));
        if (problems.hasFatalProblems()) {
            throw new IllegalStateException("Found loot table validation problems");
        }
    }

    public static record LoadResult(LayeredRegistryAccess<RegistryLayer> layers, HolderLookup.Provider lookupWithUpdatedTags) {
    }

    public static class Holder {
        private final HolderLookup.Provider registries;

        public Holder(final HolderLookup.Provider registries) {
            this.registries = registries;
        }

        public HolderLookup.Provider lookup() {
            return this.registries;
        }

        public LootTable getLootTable(final ResourceKey<LootTable> id) {
            return this.registries.lookup(Registries.LOOT_TABLE).flatMap((r) -> r.get(id)).map(net.minecraft.core.Holder::value).orElse(LootTable.EMPTY);
        }
    }
}