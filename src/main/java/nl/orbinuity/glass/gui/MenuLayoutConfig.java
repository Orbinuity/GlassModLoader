package nl.orbinuity.glass.gui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import nl.orbinuity.glass.Glass;

public final class MenuLayoutConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private MenuLayoutConfig() {
    }

    private static Path getConfigFile(String screenId) {
        String safeId = screenId.replaceAll("[^a-zA-Z0-9._-]", "_");
        Path root = nl.orbinuity.glass.DataUpload.getGameDir().toPath();
        return root.resolve("config").resolve("glass").resolve("menus").resolve(safeId + ".json");
    }

    public static Optional<SavedLayout> load(String screenId) {
        Path file = getConfigFile(screenId);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            SavedLayout layout = GSON.fromJson(reader, SavedLayout.class);
            if (layout == null) {
                return Optional.empty();
            }
            if (layout.mainRows == null) layout.mainRows = new ArrayList<>();
            if (layout.iconRow == null) layout.iconRow = new ArrayList<>();
            if (layout.bottomRows == null) layout.bottomRows = new ArrayList<>();
            if (layout.pinned == null) layout.pinned = new ArrayList<>();
            sanitizeRows(layout.mainRows);
            sanitizeRows(layout.bottomRows);
            return Optional.of(layout);
        } catch (Exception e) {
            Glass.LOGGER.error("Failed to load menu layout config for '{}'", screenId, e);
            return Optional.empty();
        }
    }

    public static void save(String screenId, SavedLayout layout) {
        Path file = getConfigFile(screenId);
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(layout, writer);
            }
        } catch (IOException e) {
            Glass.LOGGER.error("Failed to save menu layout config for '{}'", screenId, e);
        }
    }

    public static void delete(String screenId) {
        Path file = getConfigFile(screenId);
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            Glass.LOGGER.error("Failed to delete menu layout config for '{}'", screenId, e);
        }
    }

    private static void sanitizeRows(List<SavedRow> rows) {
        rows.removeIf(r -> r == null);
        for (SavedRow row : rows) {
            if (row.left == null) row.left = new ArrayList<>();
            if (row.center == null) row.center = new ArrayList<>();
            if (row.right == null) row.right = new ArrayList<>();
        }
    }

    public static final class SavedLayout {
        public List<SavedRow> mainRows = new ArrayList<>();
        public List<String> iconRow = new ArrayList<>();
        public List<SavedRow> bottomRows = new ArrayList<>();
        public List<String> pinned = new ArrayList<>();
    }

    public static final class SavedRow {
        public List<String> left = new ArrayList<>();
        public List<String> center = new ArrayList<>();
        public List<String> right = new ArrayList<>();

        public SavedRow() {
        }

        public SavedRow(List<String> left, List<String> center, List<String> right) {
            if (left != null) this.left.addAll(left);
            if (center != null) this.center.addAll(center);
            if (right != null) this.right.addAll(right);
        }

        public boolean isEmpty() {
            return this.left.isEmpty() && this.center.isEmpty() && this.right.isEmpty();
        }
    }
}