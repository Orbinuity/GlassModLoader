package nl.orbinuity.glassapi;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import nl.orbinuity.glass.DataUpload;
import nl.orbinuity.glass.GlassEnvironment;
import nl.orbinuity.glass.gui.GlassMenus;

public final class GlassAPIConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile boolean editButtonEnabled = true;
    private static volatile boolean loaded = false;

    private GlassAPIConfig() {}

    private static Path getConfigFile() {
        return DataUpload.getGameDir()
                .toPath()
                .resolve("config")
                .resolve("glassapi")
                .resolve("settings.json");
    }

    private static void ensureLoaded() {
        if (!loaded) {
            load();
        }
    }

    public static synchronized void load() {
        editButtonEnabled = true;
        Path file = getConfigFile();
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                SettingsData data = GSON.fromJson(reader, SettingsData.class);
                if (data != null) {
                    editButtonEnabled = data.editButtonEnabled;
                }
            } catch (Exception e) {
                GlassAPI.LOGGER.error("Failed to load Glass API config", e);
            }
        }
        loaded = true;
        applyToRuntime();
    }

    public static synchronized void save() {
        Path file = getConfigFile();
        SettingsData data = new SettingsData();
        data.editButtonEnabled = editButtonEnabled;
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
        } catch (IOException e) {
            GlassAPI.LOGGER.error("Failed to save Glass API config", e);
        }
    }

    public static boolean isEditButtonEnabled() {
        ensureLoaded();
        return editButtonEnabled;
    }

    public static void setEditButtonEnabled(boolean enabled) {
        ensureLoaded();
        if (editButtonEnabled != enabled) {
            editButtonEnabled = enabled;
            save();
            applyToRuntime();
        }
    }

    public static boolean toggleEditButton() {
        boolean next = !isEditButtonEnabled();
        setEditButtonEnabled(next);
        return next;
    }

    private static void applyToRuntime() {
        if (GlassEnvironment.isClient()) {
            GlassMenus.setEditButtonEnabled(editButtonEnabled);
        }
    }

    private static final class SettingsData {
        boolean editButtonEnabled = true;
    }
}