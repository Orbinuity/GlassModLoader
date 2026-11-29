package nl.orbinuity.glass;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

public final class GlassModConfig {
    private static final String CORE_PACKAGE = "nl.orbinuity.glassapi";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> DISABLED_MODS = ConcurrentHashMap.newKeySet();
    private static final Set<String> ALWAYS_ENABLED_MODS = ConcurrentHashMap.newKeySet();
    private static volatile boolean loaded = false;

    private GlassModConfig() {}

    public static boolean isCoreModClass(@Nullable Class<?> modClass) {
        if (modClass == null) {
            return false;
        }
        String pkg = modClass.getPackageName();
        return pkg.equals(CORE_PACKAGE) || pkg.startsWith(CORE_PACKAGE + ".");
    }

    public static void registerAlwaysEnabled(String modId) {
        if (modId == null || modId.isBlank()) {
            return;
        }
        ALWAYS_ENABLED_MODS.add(modId);
        if (DISABLED_MODS.remove(modId) && loaded) {
            save();
        }
    }

    public static boolean isAlwaysEnabled(@Nullable String modId) {
        return modId != null && ALWAYS_ENABLED_MODS.contains(modId);
    }

    public static boolean isAlwaysEnabled(@Nullable Class<?> modClass, @Nullable String modId) {
        return isCoreModClass(modClass) || isAlwaysEnabled(modId);
    }

    private static Path getConfigFile() {
        return DataUpload.getGameDir()
                .toPath()
                .resolve("config")
                .resolve("glass")
                .resolve("disabled_mods.json");
    }

    private static void ensureLoaded() {
        if (!loaded) {
            load();
        }
    }

    public static synchronized void load() {
        DISABLED_MODS.clear();
        Path file = getConfigFile();
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                DisabledModsData data = GSON.fromJson(reader, DisabledModsData.class);
                if (data != null && data.disabledMods != null) {
                    for (String id : data.disabledMods) {
                        if (id != null && !id.isBlank() && !ALWAYS_ENABLED_MODS.contains(id)) {
                            DISABLED_MODS.add(id);
                        }
                    }
                }
            } catch (Exception e) {
                Glass.LOGGER.error("Failed to load disabled mods config", e);
            }
        }
        loaded = true;
    }

    public static synchronized void save() {
        Path file = getConfigFile();
        DisabledModsData data = new DisabledModsData();
        for (String id : DISABLED_MODS) {
            if (!ALWAYS_ENABLED_MODS.contains(id)) {
                data.disabledMods.add(id);
            }
        }
        Collections.sort(data.disabledMods);
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
        } catch (IOException e) {
            Glass.LOGGER.error("Failed to save disabled mods config", e);
        }
    }

    public static boolean isEnabled(@Nullable String modId) {
        ensureLoaded();
        if (modId == null) {
            return false;
        }
        if (ALWAYS_ENABLED_MODS.contains(modId)) {
            return true;
        }
        return !DISABLED_MODS.contains(modId);
    }

    public static boolean isEnabled(@Nullable Class<?> modClass, @Nullable String modId) {
        return isCoreModClass(modClass) || isEnabled(modId);
    }

    public static boolean isDisabled(@Nullable String modId) {
        return !isEnabled(modId);
    }

    public static void setEnabled(String modId, boolean enabled) {
        ensureLoaded();
        if (modId == null || modId.isBlank()) {
            return;
        }
        if (!enabled && ALWAYS_ENABLED_MODS.contains(modId)) {
            return;
        }
        boolean changed = enabled ? DISABLED_MODS.remove(modId) : DISABLED_MODS.add(modId);
        if (changed) {
            save();
        }
    }

    public static boolean toggle(String modId) {
        if (ALWAYS_ENABLED_MODS.contains(modId)) {
            return true;
        }
        boolean nextState = !isEnabled(modId);
        setEnabled(modId, nextState);
        return nextState;
    }

    public static Set<String> getDisabledMods() {
        ensureLoaded();
        return Collections.unmodifiableSet(DISABLED_MODS);
    }

    private static final class DisabledModsData {
        List<String> disabledMods = new ArrayList<>();
    }
}