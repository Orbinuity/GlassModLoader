package nl.orbinuity.glass.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

public final class MenuLayout<S extends Screen> {
    public static final int DEFAULT_ROW_WIDTH = 200;
    public static final int DEFAULT_ROW_SPACING = 24;
    public static final int DEFAULT_BUTTON_GAP = 4;
    public static final int DEFAULT_ICON_SIZE = 20;

    private static final InputWithModifiers SYNTHETIC_PRESS = new InputWithModifiers() {
        @Override public int input() { return 0; }
        @Override public int modifiers() { return 0; }
    };

    public final S screen;
    public final Minecraft minecraft;
    public final List<MenuRow> mainRows = new ArrayList<>();
    public final List<AbstractWidget> iconRow = new ArrayList<>();
    public final List<MenuRow> bottomRows = new ArrayList<>();
    public final List<AbstractWidget> pinnedWidgets = new ArrayList<>();
    public final List<AbstractWidget> freeWidgets = new ArrayList<>();
    public final List<String> versionLines = new ArrayList<>();

    public int rowWidth = DEFAULT_ROW_WIDTH;
    public int rowSpacing = DEFAULT_ROW_SPACING;
    public int buttonGap = DEFAULT_BUTTON_GAP;
    public int iconSize = DEFAULT_ICON_SIZE;
    public int startY;
    public int minY = 40;
    public int bottomMargin = 24;

    private @Nullable String editableScreenId;
    private @Nullable String activeModId = null;
    private @Nullable String activeModName = null;
    private final Map<String, AbstractWidget> namedWidgets = new LinkedHashMap<>();
    private final Map<String, PaletteEntry> palette = new LinkedHashMap<>();

    private final Map<AbstractWidget, AbstractWidget> iconProxies = new IdentityHashMap<>();
    private final Map<AbstractWidget, AbstractWidget> textProxies = new IdentityHashMap<>();
    private final Map<AbstractWidget, AbstractWidget> activeProxies = new IdentityHashMap<>();
    private final Set<AbstractWidget> activeDisplayWidgets = Collections.newSetFromMap(new IdentityHashMap<>());

    public MenuLayout(S screen, Minecraft minecraft) {
        this.screen = screen;
        this.minecraft = minecraft;
        this.startY = screen.height / 4 + 48;
        this.editableScreenId = screen.getClass().getSimpleName().toLowerCase(Locale.ROOT);
    }

    public MenuLayout<S> startY(int y) {
        this.startY = y;
        return this;
    }

    public MenuLayout<S> rowWidth(int width) {
        this.rowWidth = width;
        return this;
    }

    public MenuLayout<S> editable(String screenId) {
        this.editableScreenId = screenId;
        return this;
    }

    public MenuLayout<S> nonEditable() {
        this.editableScreenId = null;
        return this;
    }

    public @Nullable String getEditableScreenId() {
        return this.editableScreenId;
    }

    public Map<String, PaletteEntry> getPalette() {
        return this.palette;
    }

    void setActiveMod(String modId, String modName) {
        this.activeModId = modId;
        this.activeModName = modName;
    }

    void clearActiveMod() {
        this.activeModId = null;
        this.activeModName = null;
    }

    private String resolveWidgetId(String widgetId) {
        if (this.activeModId != null && !widgetId.contains(":")) {
            return Identifier.fromNamespaceAndPath(this.activeModId, widgetId).toString();
        }
        return widgetId;
    }

    public MenuRow addMainRow(AbstractWidget... widgets) {
        return this.addMainRow(null, widgets);
    }

    public MenuRow addMainRow(@Nullable String rowId, AbstractWidget... widgets) {
        MenuRow row = new MenuRow(rowId, this.iconSize, widgets);
        this.mainRows.add(row);
        return row;
    }

    public MenuRow insertMainRow(int index, @Nullable String rowId, AbstractWidget... widgets) {
        MenuRow row = new MenuRow(rowId, this.iconSize, widgets);
        this.mainRows.add(Mth.clamp(index, 0, this.mainRows.size()), row);
        return row;
    }

    public MenuRow addBottomRow(AbstractWidget... widgets) {
        return this.addBottomRow(null, widgets);
    }

    public MenuRow addBottomRow(@Nullable String rowId, AbstractWidget... widgets) {
        MenuRow row = new MenuRow(rowId, this.iconSize, widgets);
        this.bottomRows.add(row);
        return row;
    }

    public Optional<MenuRow> getRow(String rowId) {
        for (MenuRow row : this.mainRows) {
            if (rowId.equals(row.id)) return Optional.of(row);
        }
        for (MenuRow row : this.bottomRows) {
            if (rowId.equals(row.id)) return Optional.of(row);
        }
        return Optional.empty();
    }

    public boolean removeRow(String rowId) {
        return this.mainRows.removeIf(r -> rowId.equals(r.id))
                || this.bottomRows.removeIf(r -> rowId.equals(r.id));
    }

    public void addIcon(AbstractWidget icon) {
        this.iconRow.add(icon);
    }

    public void addIcon(String widgetId, AbstractWidget icon) {
        this.iconRow.add(icon);
        this.registerWidget(widgetId, icon);
    }

    public void addPinnedWidget(String widgetId, AbstractWidget widget) {
        String id = this.resolveWidgetId(widgetId);
        this.pinnedWidgets.add(widget);
        boolean isMod = this.activeModId != null;
        this.namedWidgets.put(id, widget);
        PaletteEntry prev = this.palette.get(id);
        this.palette.put(id, new PaletteEntry(
                id,
                widget,
                isMod,
                this.activeModName,
                PaletteEntry.isSquareCompatible(widget),
                true,
                widget.getWidth(),
                prev != null ? prev.altIcon() : null,
                prev != null ? prev.altText() : null
        ));
    }

    public void addFreeWidget(AbstractWidget widget) {
        this.freeWidgets.add(widget);
    }

    public void addVersionLine(String text) {
        this.versionLines.add(text);
    }

    public void setWidgetIcon(String widgetId, Identifier sprite) {
        this.setWidgetIcon(widgetId, sprite, 16, 16);
    }

    public void setWidgetIcon(String widgetId, Identifier sprite, int spriteWidth, int spriteHeight) {
        PaletteEntry entry = this.findPaletteEntry(widgetId);
        if (entry != null) {
            this.palette.put(entry.id(), entry.withAltIcon(new IconSpec(sprite, spriteWidth, spriteHeight)));
            this.iconProxies.remove(entry.widget());
        }
    }

    public void setWidgetText(String widgetId, Component text) {
        PaletteEntry entry = this.findPaletteEntry(widgetId);
        if (entry != null) {
            this.palette.put(entry.id(), entry.withAltText(text));
            this.textProxies.remove(entry.widget());
        }
    }

    private @Nullable PaletteEntry findPaletteEntry(String widgetId) {
        PaletteEntry exact = this.palette.get(widgetId);
        if (exact != null) return exact;
        if (this.activeModId != null && !widgetId.contains(":")) {
            return this.palette.get(this.activeModId + ":" + widgetId);
        }
        return null;
    }

    private @Nullable PaletteEntry findEntryByWidget(AbstractWidget widget) {
        for (PaletteEntry entry : this.palette.values()) {
            if (entry.widget() == widget) return entry;
        }
        return null;
    }

    public void registerWidget(String widgetId, AbstractWidget widget) {
        String id = this.resolveWidgetId(widgetId);
        this.namedWidgets.put(id, widget);
        boolean isMod = this.activeModId != null;
        PaletteEntry prev = this.palette.get(id);
        this.palette.put(id, new PaletteEntry(
                id,
                widget,
                isMod,
                this.activeModName,
                PaletteEntry.isSquareCompatible(widget),
                !isMod || (prev != null && prev.canPin()),
                widget.getWidth(),
                prev != null ? prev.altIcon() : null,
                prev != null ? prev.altText() : null
        ));
    }

    public void registerModPaletteWidget(String widgetId, AbstractWidget widget) {
        this.registerModPaletteWidget(this.resolveWidgetId(widgetId), widget, this.activeModName);
    }

    void registerModPaletteWidget(String fullId, AbstractWidget widget, @Nullable String modName) {
        PaletteEntry prev = this.palette.get(fullId);
        boolean canPin = (prev != null && prev.canPin()) || this.pinnedWidgets.contains(widget);
        this.palette.put(fullId, new PaletteEntry(
                fullId,
                widget,
                true,
                modName,
                PaletteEntry.isSquareCompatible(widget),
                canPin,
                widget.getWidth(),
                prev != null ? prev.altIcon() : null,
                prev != null ? prev.altText() : null
        ));
    }

    public Optional<AbstractWidget> getWidget(String widgetId) {
        return Optional.ofNullable(this.namedWidgets.get(widgetId));
    }

    public boolean editWidget(String widgetId, Consumer<AbstractWidget> editor) {
        AbstractWidget widget = this.namedWidgets.get(widgetId);
        if (widget == null) return false;
        editor.accept(widget);
        return true;
    }

    public boolean replaceWidget(String widgetId, AbstractWidget replacement) {
        AbstractWidget old = this.namedWidgets.get(widgetId);
        if (old == null) return false;

        boolean replaced = false;
        for (MenuRow row : this.mainRows) {
            if (row.replace(old, replacement)) { replaced = true; break; }
        }
        if (!replaced) {
            for (MenuRow row : this.bottomRows) {
                if (row.replace(old, replacement)) { replaced = true; break; }
            }
        }
        if (!replaced) {
            int idx = this.iconRow.indexOf(old);
            if (idx >= 0) {
                this.iconRow.set(idx, replacement);
                replaced = true;
            }
        }
        if (!replaced) {
            int idx = this.pinnedWidgets.indexOf(old);
            if (idx >= 0) {
                this.pinnedWidgets.set(idx, replacement);
                replaced = true;
            }
        }
        if (!replaced) {
            int idx = this.freeWidgets.indexOf(old);
            if (idx >= 0) {
                this.freeWidgets.set(idx, replacement);
                replaced = true;
            }
        }

        if (replaced) {
            this.iconProxies.remove(old);
            this.textProxies.remove(old);
            this.namedWidgets.put(widgetId, replacement);
            PaletteEntry prev = this.palette.get(widgetId);
            this.palette.put(widgetId, new PaletteEntry(
                    widgetId,
                    replacement,
                    prev != null && prev.isMod(),
                    prev != null ? prev.modName() : null,
                    PaletteEntry.isSquareCompatible(replacement),
                    prev == null || prev.canPin(),
                    replacement.getWidth(),
                    prev != null ? prev.altIcon() : null,
                    prev != null ? prev.altText() : null
            ));
        }
        return replaced;
    }

    public boolean removeWidget(String widgetId) {
        AbstractWidget old = this.namedWidgets.remove(widgetId);
        if (old == null) return false;

        this.iconProxies.remove(old);
        this.textProxies.remove(old);
        for (MenuRow row : this.mainRows) {
            if (row.remove(old)) return true;
        }
        for (MenuRow row : this.bottomRows) {
            if (row.remove(old)) return true;
        }
        return this.iconRow.remove(old) || this.pinnedWidgets.remove(old) || this.freeWidgets.remove(old);
    }

    Set<AbstractWidget> collectAllWidgets() {
        Set<AbstractWidget> set = Collections.newSetFromMap(new IdentityHashMap<>());
        for (MenuRow row : this.mainRows) {
            set.addAll(row.left);
            set.addAll(row.center);
            set.addAll(row.right);
        }
        set.addAll(this.iconRow);
        for (MenuRow row : this.bottomRows) {
            set.addAll(row.left);
            set.addAll(row.center);
            set.addAll(row.right);
        }
        set.addAll(this.pinnedWidgets);
        for (PaletteEntry entry : this.palette.values()) {
            set.add(entry.widget());
        }
        return set;
    }

    void markNewWidgetsAsMod(Set<AbstractWidget> before, String modId, String modName) {
        Map<AbstractWidget, String> reverseIds = this.buildReverseIdMap();
        int autoIndex = this.palette.size();

        for (PaletteEntry entry : new ArrayList<>(this.palette.values())) {
            if (!before.contains(entry.widget())) {
                boolean canPin = entry.canPin() || this.pinnedWidgets.contains(entry.widget());
                String resolvedMod = (entry.modName() != null && !entry.modName().isBlank()) ? entry.modName() : modName;
                this.palette.put(entry.id(), new PaletteEntry(
                        entry.id(),
                        entry.widget(),
                        true,
                        resolvedMod,
                        entry.canBeSquare(),
                        canPin,
                        entry.naturalWidth(),
                        entry.altIcon(),
                        entry.altText()
                ));
            }
        }

        for (AbstractWidget widget : this.collectAllWidgets()) {
            if (before.contains(widget)) continue;
            if (!reverseIds.containsKey(widget)) {
                String id = Identifier.fromNamespaceAndPath(modId, "widget_" + (++autoIndex)).toString();
                reverseIds.put(widget, id);
                boolean canPin = this.pinnedWidgets.contains(widget);
                this.palette.put(id, new PaletteEntry(id, widget, true, modName, canPin));
                this.namedWidgets.put(id, widget);
            }
        }
    }

    void finalizeAndApplyUserConfig() {
        if (this.editableScreenId == null) {
            return;
        }

        this.populatePaletteFromRows();
        GlassMenus.applyPresentationOverrides(this);

        Optional<MenuLayoutConfig.SavedLayout> savedOpt = MenuLayoutConfig.load(this.editableScreenId);
        savedOpt.ifPresent(this::applySavedLayout);

        if (GlassMenus.isEditButtonEnabled()) {
            Button editButton = this.createEditButton(this.editableScreenId);
            this.freeWidgets.add(editButton);
            GlassMenus.registerEditButton(this.screen, editButton);
        } else {
            Button oldEdit = GlassMenus.removeEditButton(this.screen);
            if (oldEdit != null) {
                this.freeWidgets.remove(oldEdit);
                this.screen.removeScreenWidget(oldEdit);
            }
        }
    }

    void populatePaletteFromRows() {
        Map<AbstractWidget, String> reverseIds = this.buildReverseIdMap();
        int autoIndex = 0;
        for (MenuRow row : this.mainRows) {
            autoIndex = this.ensureRowInPalette(row, reverseIds, autoIndex);
        }
        for (AbstractWidget icon : this.iconRow) {
            autoIndex = this.ensureWidgetInPalette(icon, reverseIds, autoIndex);
        }
        for (MenuRow row : this.bottomRows) {
            autoIndex = this.ensureRowInPalette(row, reverseIds, autoIndex);
        }
        for (AbstractWidget pinned : this.pinnedWidgets) {
            autoIndex = this.ensureWidgetInPalette(pinned, reverseIds, autoIndex);
        }
    }

    Button createEditButton(String screenId) {
        return Button.builder(
                        Component.translatable("glass.menu.edit"),
                        b -> this.minecraft.gui.setScreen(new MenuEditorScreen(
                                this.screen,
                                screenId,
                                this.toSavedLayout(),
                                new LinkedHashMap<>(this.palette)
                        ))
                )
                .bounds(this.screen.width - 40, 4, 36, 20)
                .tooltip(Tooltip.create(Component.translatable("glass.menu.edit.tooltip")))
                .build();
    }

    private Map<AbstractWidget, String> buildReverseIdMap() {
        Map<AbstractWidget, String> map = new IdentityHashMap<>();
        for (PaletteEntry entry : this.palette.values()) {
            map.put(entry.widget(), entry.id());
        }
        return map;
    }

    private int ensureRowInPalette(MenuRow row, Map<AbstractWidget, String> reverseIds, int autoIndex) {
        for (AbstractWidget w : row.left) autoIndex = this.ensureWidgetInPalette(w, reverseIds, autoIndex);
        for (AbstractWidget w : row.center) autoIndex = this.ensureWidgetInPalette(w, reverseIds, autoIndex);
        for (AbstractWidget w : row.right) autoIndex = this.ensureWidgetInPalette(w, reverseIds, autoIndex);
        return autoIndex;
    }

    private int ensureWidgetInPalette(AbstractWidget widget, Map<AbstractWidget, String> reverseIds, int autoIndex) {
        if (!reverseIds.containsKey(widget)) {
            String id = "widget_" + (++autoIndex);
            reverseIds.put(widget, id);
            this.palette.put(id, new PaletteEntry(id, widget, false));
            this.namedWidgets.put(id, widget);
        }
        return autoIndex;
    }

    public MenuLayoutConfig.SavedLayout toSavedLayout() {
        Map<AbstractWidget, String> reverseIds = this.buildReverseIdMap();
        MenuLayoutConfig.SavedLayout saved = new MenuLayoutConfig.SavedLayout();

        for (MenuRow row : this.mainRows) {
            MenuLayoutConfig.SavedRow sr = this.rowToSaved(row, reverseIds);
            if (!sr.isEmpty()) saved.mainRows.add(sr);
        }
        for (AbstractWidget icon : this.iconRow) {
            String id = reverseIds.get(icon);
            if (id != null) saved.iconRow.add(id);
        }
        for (MenuRow row : this.bottomRows) {
            MenuLayoutConfig.SavedRow sr = this.rowToSaved(row, reverseIds);
            if (!sr.isEmpty()) saved.bottomRows.add(sr);
        }
        for (AbstractWidget pinned : this.pinnedWidgets) {
            String id = reverseIds.get(pinned);
            if (id != null) saved.pinned.add(id);
        }
        return saved;
    }

    private MenuLayoutConfig.SavedRow rowToSaved(MenuRow row, Map<AbstractWidget, String> reverseIds) {
        MenuLayoutConfig.SavedRow sr = new MenuLayoutConfig.SavedRow();
        for (AbstractWidget w : row.left) {
            String id = reverseIds.get(w);
            if (id != null) sr.left.add(id);
        }
        for (AbstractWidget w : row.center) {
            String id = reverseIds.get(w);
            if (id != null) sr.center.add(id);
        }
        for (AbstractWidget w : row.right) {
            String id = reverseIds.get(w);
            if (id != null) sr.right.add(id);
        }
        return sr;
    }

    void applySavedLayout(MenuLayoutConfig.SavedLayout saved) {
        this.mainRows.clear();
        this.iconRow.clear();
        this.bottomRows.clear();
        this.pinnedWidgets.clear();
        this.namedWidgets.clear();

        Set<String> usedIds = new HashSet<>();

        for (MenuLayoutConfig.SavedRow sr : saved.mainRows) {
            MenuRow row = this.savedToRow(sr, usedIds);
            if (!row.isEmpty()) this.mainRows.add(row);
        }

        for (String id : saved.iconRow) {
            if (!usedIds.add(id)) continue;
            PaletteEntry entry = this.palette.get(id);
            if (entry != null) {
                AbstractWidget w = entry.widget();
                if (!entry.canBeSquare()) {
                    MenuRow rescued = new MenuRow(null, this.iconSize);
                    rescued.addCenter(w);
                    this.mainRows.add(rescued);
                } else {
                    this.iconRow.add(w);
                }
                this.namedWidgets.put(id, w);
            }
        }

        for (MenuLayoutConfig.SavedRow sr : saved.bottomRows) {
            MenuRow row = this.savedToRow(sr, usedIds);
            if (!row.isEmpty()) this.bottomRows.add(row);
        }

        if (saved.pinned != null) {
            for (String id : saved.pinned) {
                if (!usedIds.add(id)) continue;
                PaletteEntry entry = this.palette.get(id);
                if (entry != null && entry.canPin()) {
                    this.pinnedWidgets.add(entry.widget());
                    this.namedWidgets.put(id, entry.widget());
                }
            }
        }
    }

    private MenuRow savedToRow(MenuLayoutConfig.SavedRow sr, Set<String> usedIds) {
        MenuRow row = new MenuRow(null, this.iconSize);
        if (sr.left != null) {
            for (String id : sr.left) {
                if (!usedIds.add(id)) continue;
                PaletteEntry entry = this.palette.get(id);
                if (entry != null) {
                    AbstractWidget w = entry.widget();
                    if (!entry.canBeSquare()) {
                        row.addCenter(w);
                    } else {
                        row.addLeft(w);
                    }
                    this.namedWidgets.put(id, w);
                }
            }
        }
        if (sr.center != null) {
            for (String id : sr.center) {
                if (!usedIds.add(id)) continue;
                PaletteEntry entry = this.palette.get(id);
                if (entry != null) {
                    row.addCenter(entry.widget());
                    this.namedWidgets.put(id, entry.widget());
                }
            }
        }
        if (sr.right != null) {
            for (String id : sr.right) {
                if (!usedIds.add(id)) continue;
                PaletteEntry entry = this.palette.get(id);
                if (entry != null) {
                    AbstractWidget w = entry.widget();
                    if (!entry.canBeSquare()) {
                        row.addCenter(w);
                    } else {
                        row.addRight(w);
                    }
                    this.namedWidgets.put(id, w);
                }
            }
        }
        return row;
    }

    void beginPlacement() {
        this.activeProxies.clear();
        this.activeDisplayWidgets.clear();
    }

    void finishPlacement(List<AbstractWidget> extraOriginals) {
        for (AbstractWidget proxy : this.iconProxies.values()) {
            if (!this.activeDisplayWidgets.contains(proxy)) {
                this.screen.removeScreenWidget(proxy);
            }
        }
        for (AbstractWidget proxy : this.textProxies.values()) {
            if (!this.activeDisplayWidgets.contains(proxy)) {
                this.screen.removeScreenWidget(proxy);
            }
        }
        for (PaletteEntry entry : this.palette.values()) {
            if (!this.activeDisplayWidgets.contains(entry.widget())) {
                this.screen.removeScreenWidget(entry.widget());
            }
        }
        for (AbstractWidget original : extraOriginals) {
            if (!this.activeDisplayWidgets.contains(original)) {
                this.screen.removeScreenWidget(original);
            }
        }
        GlassMenus.registerActiveLayout(this.screen, this);
    }

    void removeAllProxiesFromScreen() {
        for (AbstractWidget proxy : this.iconProxies.values()) {
            this.screen.removeScreenWidget(proxy);
        }
        for (AbstractWidget proxy : this.textProxies.values()) {
            this.screen.removeScreenWidget(proxy);
        }
        this.activeProxies.clear();
        this.activeDisplayWidgets.clear();
    }

    void syncActiveProxies() {
        for (Map.Entry<AbstractWidget, AbstractWidget> pair : this.activeProxies.entrySet()) {
            AbstractWidget proxy = pair.getKey();
            AbstractWidget original = pair.getValue();
            PaletteEntry entry = this.findEntryByWidget(original);
            boolean isIconProxy = this.iconProxies.get(original) == proxy;
            this.syncProxy(proxy, original, entry, isIconProxy);
        }
    }

    private void syncProxy(AbstractWidget proxy, AbstractWidget original, @Nullable PaletteEntry entry, boolean isIconProxy) {
        proxy.active = original.active;
        proxy.visible = original.visible;
        Component desiredLabel = (entry != null && entry.altText() != null) ? entry.altText() : original.getMessage();
        if (desiredLabel != null && !desiredLabel.equals(proxy.getMessage())) {
            proxy.setMessage(desiredLabel);
            if (isIconProxy && !desiredLabel.getString().isBlank()) {
                proxy.setTooltip(Tooltip.create(desiredLabel));
            }
        }
    }

    private static boolean isIconOnlyButton(AbstractWidget widget, @Nullable PaletteEntry entry) {
        if (!(widget instanceof SpriteIconButton)) {
            return false;
        }
        int naturalW = (entry != null) ? entry.naturalWidth() : widget.getWidth();
        return naturalW <= 24 || widget.getClass().getSimpleName().contains("CenteredIcon");
    }

    private static void invokeOriginalButton(AbstractWidget original) {
        if (original instanceof AbstractButton abstractButton && original.active) {
            abstractButton.onPress(SYNTHETIC_PRESS);
        }
    }

    private AbstractWidget resolveWidgetForSlot(AbstractWidget original, boolean iconSlot) {
        if (!(original instanceof AbstractButton)) {
            this.activeDisplayWidgets.add(original);
            return original;
        }

        PaletteEntry entry = this.findEntryByWidget(original);

        if (iconSlot) {
            if (entry != null && entry.altIcon() != null) {
                AbstractWidget proxy = this.iconProxies.computeIfAbsent(original, w -> {
                    IconSpec icon = entry.altIcon();
                    Component label = (entry.altText() != null) ? entry.altText() : w.getMessage();
                    Component safeLabel = (label != null) ? label : Component.empty();
                    SpriteIconButton btn = SpriteIconButton.builder(safeLabel, b -> {
                                invokeOriginalButton(w);
                                this.syncProxy(b, w, entry, true);
                            }, true)
                            .size(this.iconSize, this.iconSize)
                            .sprite(icon.sprite(), icon.width(), icon.height())
                            .build();
                    if (!safeLabel.getString().isBlank()) {
                        btn.setTooltip(Tooltip.create(safeLabel));
                    }
                    return btn;
                });
                this.syncProxy(proxy, original, entry, true);
                this.activeProxies.put(proxy, original);
                this.activeDisplayWidgets.add(proxy);
                return proxy;
            }
            this.activeDisplayWidgets.add(original);
            return original;
        }

        boolean needsTextProxy = (entry != null && entry.altText() != null) || isIconOnlyButton(original, entry);
        if (needsTextProxy) {
            Component label = (entry != null && entry.altText() != null) ? entry.altText() : original.getMessage();
            if (label != null && !label.getString().isBlank()) {
                AbstractWidget proxy = this.textProxies.computeIfAbsent(original, w ->
                        Button.builder(label, b -> {
                                    invokeOriginalButton(w);
                                    this.syncProxy(b, w, entry, false);
                                })
                                .bounds(0, 0, this.rowWidth, this.iconSize)
                                .build()
                );
                this.syncProxy(proxy, original, entry, false);
                this.activeProxies.put(proxy, original);
                this.activeDisplayWidgets.add(proxy);
                return proxy;
            }
        }

        this.activeDisplayWidgets.add(original);
        return original;
    }

    int getRowGap() {
        return Math.max(2, this.rowSpacing - this.iconSize);
    }

    int rowHeight(MenuRow row) {
        int maxH = 0;
        for (AbstractWidget w : row.left) maxH = Math.max(maxH, w.getHeight());
        for (AbstractWidget w : row.center) maxH = Math.max(maxH, w.getHeight());
        for (AbstractWidget w : row.right) maxH = Math.max(maxH, w.getHeight());
        return maxH > 0 ? maxH : this.iconSize;
    }

    int measureBlockHeight(List<MenuRow> rows, boolean includeIcons, int gap) {
        int total = 0;
        int count = 0;
        for (MenuRow row : rows) {
            if (!row.isEmpty()) {
                if (count > 0) total += gap;
                total += this.rowHeight(row);
                count++;
            }
        }
        if (includeIcons && !this.iconRow.isEmpty()) {
            if (count > 0) total += gap;
            total += this.iconSize;
        }
        return total;
    }

    int measureTotalHeight(int gap) {
        List<MenuRow> combined = new ArrayList<>();
        for (MenuRow r : this.mainRows) {
            if (!r.isEmpty()) combined.add(r);
        }
        for (MenuRow r : this.bottomRows) {
            if (!r.isEmpty()) combined.add(r);
        }
        return this.measureBlockHeight(combined, !this.iconRow.isEmpty(), gap);
    }

    public void apply() {
        int gap = this.getRowGap();
        int totalHeight = this.measureTotalHeight(gap);
        int maxStartY = this.screen.height - totalHeight - this.bottomMargin;
        int y = Math.max(this.minY, Math.min(this.startY, maxStartY));
        this.placeRowsAt(y, List.of());
    }

    void placeRowsAt(int startY) {
        this.placeRowsAt(startY, List.of());
    }

    void placeRowsAt(int startY, List<AbstractWidget> extraOriginals) {
        this.beginPlacement();

        List<MenuRow> activeMainRows = this.mainRows.stream().filter(r -> !r.isEmpty()).toList();
        List<MenuRow> activeBottomRows = this.bottomRows.stream().filter(r -> !r.isEmpty()).toList();
        boolean hasIcons = !this.iconRow.isEmpty();

        int gap = this.getRowGap();
        int totalHeight = this.measureTotalHeight(gap);
        int y = startY;

        if (y + totalHeight > this.screen.height - 4) {
            y = Math.max(4, this.screen.height - 4 - totalHeight);
        }
        while (gap > 1 && y + this.measureTotalHeight(gap) > this.screen.height - 4) {
            gap--;
        }

        boolean placedAnything = false;
        if (!activeMainRows.isEmpty()) {
            y = this.placeRowList(activeMainRows, y, gap);
            placedAnything = true;
        }
        if (hasIcons) {
            if (placedAnything) y += gap;
            this.placeIconRow(this.iconRow, y);
            y += this.iconSize;
            placedAnything = true;
        }
        if (!activeBottomRows.isEmpty()) {
            if (placedAnything) y += gap;
            this.placeRowList(activeBottomRows, y, gap);
        }

        this.ensurePinnedAndFreeAdded();
        this.finishPlacement(extraOriginals);
    }

    int placeRowList(List<MenuRow> rows, int startY, int gap) {
        int y = startY;
        boolean first = true;
        for (MenuRow row : rows) {
            if (row.isEmpty()) continue;
            if (!first) y += gap;
            int rowH = this.rowHeight(row);
            this.placeRow(row, y, rowH);
            y += rowH;
            first = false;
        }
        return y;
    }

    void placeIconRowAt(int y) {
        this.placeIconRow(this.iconRow, y);
    }

    void ensurePinnedAndFreeAdded() {
        for (AbstractWidget pinned : this.pinnedWidgets) {
            this.activeDisplayWidgets.add(pinned);
            this.ensureAdded(pinned);
        }
        for (AbstractWidget widget : this.freeWidgets) {
            this.activeDisplayWidgets.add(widget);
            this.ensureAdded(widget);
        }
    }

    private void ensureAdded(AbstractWidget widget) {
        if (!this.screen.children().contains(widget)) {
            this.screen.addScreenWidget(widget);
        }
    }

    private int clampWidgetY(int y, int height) {
        int maxY = Math.max(0, this.screen.height - Math.max(1, height));
        return Mth.clamp(y, 0, maxY);
    }

    private int getNaturalWidth(AbstractWidget widget) {
        for (PaletteEntry entry : this.palette.values()) {
            if (entry.widget() == widget) {
                return entry.naturalWidth();
            }
        }
        return widget.getWidth();
    }

    private void sizeForIconSlot(AbstractWidget display, AbstractWidget original) {
        if (display instanceof AbstractStringWidget || display instanceof PlainTextButton) {
            display.setWidth(Math.max(this.iconSize, Math.min(this.getNaturalWidth(original), this.rowWidth)));
        } else {
            display.setWidth(this.iconSize);
            display.setHeight(this.iconSize);
        }
    }

    private void placeRow(MenuRow row, int y, int rowH) {
        int centerStartX = this.screen.width / 2 - this.rowWidth / 2;
        int centerEndX = centerStartX + this.rowWidth;

        int count = row.center.size();
        if (count > 0) {
            int totalGap = (count - 1) * this.buttonGap;
            int baseWidth = (this.rowWidth - totalGap) / count;
            int remainder = (this.rowWidth - totalGap) % count;

            int x = centerStartX;
            for (int i = 0; i < count; i++) {
                AbstractWidget original = row.center.get(i);
                AbstractWidget display = this.resolveWidgetForSlot(original, false);
                int slotWidth = baseWidth + (i < remainder ? 1 : 0);
                int drawX = x;

                if (display instanceof AbstractStringWidget || display instanceof PlainTextButton) {
                    int naturalW = this.getNaturalWidth(original);
                    display.setWidth(Math.max(10, Math.min(naturalW, slotWidth)));
                    drawX = x + (slotWidth - display.getWidth()) / 2;
                } else {
                    display.setWidth(Math.max(20, slotWidth));
                }

                int drawY = this.clampWidgetY(y + (rowH - display.getHeight()) / 2, display.getHeight());
                display.setPosition(drawX, drawY);
                this.ensureAdded(display);
                x += slotWidth + this.buttonGap;
            }
        }

        int leftX = centerStartX;
        for (AbstractWidget original : row.left) {
            AbstractWidget display = this.resolveWidgetForSlot(original, true);
            this.sizeForIconSlot(display, original);
            leftX -= this.buttonGap + display.getWidth();
            int drawY = this.clampWidgetY(y + (rowH - display.getHeight()) / 2, display.getHeight());
            display.setPosition(leftX, drawY);
            this.ensureAdded(display);
        }

        int rightX = centerEndX;
        for (AbstractWidget original : row.right) {
            AbstractWidget display = this.resolveWidgetForSlot(original, true);
            this.sizeForIconSlot(display, original);
            rightX += this.buttonGap;
            int drawY = this.clampWidgetY(y + (rowH - display.getHeight()) / 2, display.getHeight());
            display.setPosition(rightX, drawY);
            this.ensureAdded(display);
            rightX += display.getWidth();
        }
    }

    private void placeIconRow(List<AbstractWidget> icons, int y) {
        List<AbstractWidget> resolved = new ArrayList<>(icons.size());
        int totalWidth = (icons.size() - 1) * this.buttonGap;
        int maxH = this.iconSize;

        for (AbstractWidget original : icons) {
            AbstractWidget display = this.resolveWidgetForSlot(original, true);
            this.sizeForIconSlot(display, original);
            resolved.add(display);
            totalWidth += display.getWidth();
            maxH = Math.max(maxH, display.getHeight());
        }

        int x = this.screen.width / 2 - totalWidth / 2;
        for (AbstractWidget display : resolved) {
            int drawY = this.clampWidgetY(y + (maxH - display.getHeight()) / 2, display.getHeight());
            display.setPosition(x, drawY);
            this.ensureAdded(display);
            x += display.getWidth() + this.buttonGap;
        }
    }

    public record IconSpec(Identifier sprite, int width, int height) {
        public IconSpec(Identifier sprite) {
            this(sprite, 16, 16);
        }
    }

    public record PaletteEntry(
            String id,
            AbstractWidget widget,
            boolean isMod,
            @Nullable String modName,
            boolean canBeSquare,
            boolean canPin,
            int naturalWidth,
            @Nullable IconSpec altIcon,
            @Nullable Component altText
    ) {
        public PaletteEntry(String id, AbstractWidget widget, boolean isMod, @Nullable String modName, boolean canPin) {
            this(id, widget, isMod, modName, isSquareCompatible(widget), canPin, widget.getWidth(), null, null);
        }

        public PaletteEntry(String id, AbstractWidget widget, boolean isMod) {
            this(id, widget, isMod, null, isSquareCompatible(widget), !isMod, widget.getWidth(), null, null);
        }

        public PaletteEntry withAltIcon(@Nullable IconSpec icon) {
            return new PaletteEntry(this.id, this.widget, this.isMod, this.modName, this.canBeSquare, this.canPin, this.naturalWidth, icon, this.altText);
        }

        public PaletteEntry withAltText(@Nullable Component text) {
            return new PaletteEntry(this.id, this.widget, this.isMod, this.modName, this.canBeSquare, this.canPin, this.naturalWidth, this.altIcon, text);
        }

        public static boolean isSquareCompatible(AbstractWidget widget) {
            return !(widget instanceof AbstractSliderButton)
                    && !(widget instanceof EditBox);
        }

        public String displayName() {
            String msg = this.widget.getMessage().getString();
            if (msg != null && !msg.isBlank()) return msg;
            if (this.altText != null && !this.altText.getString().isBlank()) return this.altText.getString();
            return this.id;
        }
    }

    public static final class MenuRow {
        public final @Nullable String id;
        private final int iconSize;
        public final List<AbstractWidget> center = new ArrayList<>();
        public final List<AbstractWidget> left = new ArrayList<>();
        public final List<AbstractWidget> right = new ArrayList<>();

        public MenuRow(@Nullable String id, int iconSize, AbstractWidget... centerWidgets) {
            this.id = id;
            this.iconSize = iconSize;
            this.center.addAll(List.of(centerWidgets));
        }

        public MenuRow addCenter(AbstractWidget widget) {
            this.center.add(widget);
            return this;
        }

        public MenuRow addLeft(AbstractWidget widget) {
            this.left.add(widget);
            return this;
        }

        public MenuRow addLeftSquare(AbstractWidget widget) {
            widget.setWidth(this.iconSize);
            widget.setHeight(this.iconSize);
            this.left.add(widget);
            return this;
        }

        public MenuRow addRight(AbstractWidget widget) {
            this.right.add(widget);
            return this;
        }

        public MenuRow addRightSquare(AbstractWidget widget) {
            widget.setWidth(this.iconSize);
            widget.setHeight(this.iconSize);
            this.right.add(widget);
            return this;
        }

        public boolean isEmpty() {
            return this.center.isEmpty() && this.left.isEmpty() && this.right.isEmpty();
        }

        private boolean replace(AbstractWidget target, AbstractWidget replacement) {
            return replaceInList(this.center, target, replacement)
                    || replaceInList(this.left, target, replacement)
                    || replaceInList(this.right, target, replacement);
        }

        private boolean remove(AbstractWidget target) {
            return this.center.remove(target)
                    || this.left.remove(target)
                    || this.right.remove(target);
        }

        private static boolean replaceInList(List<AbstractWidget> list, AbstractWidget target, AbstractWidget replacement) {
            int idx = list.indexOf(target);
            if (idx >= 0) {
                list.set(idx, replacement);
                return true;
            }
            return false;
        }
    }
}