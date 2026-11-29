package nl.orbinuity.glass.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.contents.TranslatableContents;

final class AutoMenuSupport {
    private static final int ROW_Y_TOLERANCE = 4;
    private static final Set<String> EXCLUDED_SCREEN_NAMES = Set.of(
            "ChatScreen",
            "InBedChatScreen",
            "WinScreen",
            "ProgressScreen",
            "GenericMessageScreen",
            "ConnectScreen",
            "LevelLoadingScreen",
            "ReceivingLevelScreen",
            "SignEditScreen",
            "HangingSignEditScreen",
            "BookEditScreen",
            "BookViewScreen",
            "CommandBlockEditScreen",
            "MinecartCommandBlockEditScreen",
            "JigsawBlockEditScreen",
            "StructureBlockEditScreen",
            "TestBlockEditScreen",
            "TestInstanceBlockEditScreen"
    );

    private static final Map<Screen, AutoMenuState> STATES = Collections.synchronizedMap(new WeakHashMap<>());

    private AutoMenuSupport() {
    }

    static boolean hasState(Screen screen) {
        return STATES.containsKey(screen);
    }

    static boolean isAutoEditable(Screen screen) {
        Boolean override = GlassMenus.getEditableOverride(screen.getClass());
        if (override != null) {
            return override;
        }
        if (screen instanceof MenuEditorScreen) return false;
        if (screen.isInGameUi()) return false;
        if (screen instanceof AbstractContainerScreen<?>) return false;
        return !EXCLUDED_SCREEN_NAMES.contains(screen.getClass().getSimpleName());
    }

    static void attach(Screen screen) {
        STATES.remove(screen);
        if (!isAutoEditable(screen)) {
            return;
        }

        List<AbstractWidget> allWidgets = screen.getWidgets();
        List<AbstractWidget> editableWidgets = new ArrayList<>();
        List<AbstractSelectionList<?>> lists = new ArrayList<>();

        for (AbstractWidget widget : allWidgets) {
            if (GlassMenus.isEditButton(widget)) {
                continue;
            }
            if (widget instanceof AbstractSelectionList<?> list) {
                lists.add(list);
            } else if (isEditableControl(widget)) {
                editableWidgets.add(widget);
            }
        }

        if (editableWidgets.isEmpty() && !GlassMenus.hasModButtonsFor(screen)) {
            return;
        }

        Map<AbstractWidget, WidgetBounds> originalBounds = new IdentityHashMap<>();
        for (AbstractWidget w : editableWidgets) {
            originalBounds.put(w, new WidgetBounds(w.getX(), w.getY(), w.getWidth(), w.getHeight()));
        }

        String screenId = screen.getClass().getSimpleName().toLowerCase(Locale.ROOT);
        MenuLayout<Screen> layout = new MenuLayout<>(screen, Minecraft.getInstance())
                .editable(screenId);

        Map<AbstractWidget, String> widgetIds = assignStableIds(editableWidgets);
        List<List<AbstractWidget>> visualRows = groupIntoVisualRows(editableWidgets);

        List<List<AbstractWidget>> controlRows = new ArrayList<>();
        for (List<AbstractWidget> rowWidgets : visualRows) {
            boolean isPureTextRow = rowWidgets.stream().allMatch(w ->
                    w instanceof AbstractStringWidget || w instanceof PlainTextButton
            );
            if (isPureTextRow) {
                for (AbstractWidget w : rowWidgets) {
                    layout.addPinnedWidget(widgetIds.get(w), w);
                }
            } else {
                controlRows.add(rowWidgets);
            }
        }

        boolean hasList = !lists.isEmpty();
        int originalListTop = Integer.MAX_VALUE;
        for (AbstractSelectionList<?> list : lists) {
            originalListTop = Math.min(originalListTop, list.getY());
        }

        int maxCenterSpan = 0;
        int inferredGap = MenuLayout.DEFAULT_BUTTON_GAP;
        int minSpacing = Integer.MAX_VALUE;
        int firstControlY = Integer.MAX_VALUE;
        int firstHeaderY = Integer.MAX_VALUE;
        int maxFooterBottomY = 0;

        for (int i = 0; i < controlRows.size(); i++) {
            List<AbstractWidget> rowWidgets = controlRows.get(i);
            int rowY = rowWidgets.get(0).getY();

            boolean allSquare = rowWidgets.stream().allMatch(w ->
                    MenuLayout.PaletteEntry.isSquareCompatible(w) && w.getWidth() <= 24 && w.getHeight() <= 24
            );
            if (allSquare && layout.iconRow.isEmpty()) {
                for (AbstractWidget w : rowWidgets) {
                    layout.addIcon(widgetIds.get(w), w);
                }
                continue;
            }

            boolean putInBottom = hasList
                    ? (rowY >= originalListTop)
                    : (controlRows.size() > 1 && i == controlRows.size() - 1);

            MenuLayout.MenuRow menuRow = putInBottom ? layout.addBottomRow() : layout.addMainRow();

            int start = 0;
            int end = rowWidgets.size() - 1;
            boolean hasWideWidget = rowWidgets.stream().anyMatch(w -> w.getWidth() > 24);
            if (hasWideWidget) {
                while (start <= end
                        && MenuLayout.PaletteEntry.isSquareCompatible(rowWidgets.get(start))
                        && rowWidgets.get(start).getWidth() <= 24) {
                    menuRow.left.add(rowWidgets.get(start));
                    start++;
                }
                while (end >= start
                        && MenuLayout.PaletteEntry.isSquareCompatible(rowWidgets.get(end))
                        && rowWidgets.get(end).getWidth() <= 24) {
                    menuRow.right.add(rowWidgets.get(end));
                    end--;
                }
                Collections.reverse(menuRow.left);
            }
            for (int j = start; j <= end; j++) {
                menuRow.center.add(rowWidgets.get(j));
            }
            for (AbstractWidget w : rowWidgets) {
                layout.registerWidget(widgetIds.get(w), w);
            }

            if (!menuRow.center.isEmpty()) {
                int cLeft = menuRow.center.get(0).getX();
                AbstractWidget cLast = menuRow.center.get(menuRow.center.size() - 1);
                int cRight = cLast.getX() + cLast.getWidth();
                maxCenterSpan = Math.max(maxCenterSpan, cRight - cLeft);

                if (menuRow.center.size() >= 2) {
                    int gap = menuRow.center.get(1).getX() - (menuRow.center.get(0).getX() + menuRow.center.get(0).getWidth());
                    if (gap >= 2 && gap <= 12) {
                        inferredGap = gap;
                    }
                }
                firstControlY = Math.min(firstControlY, rowY);
            }

            if (hasList && !putInBottom) {
                firstHeaderY = Math.min(firstHeaderY, rowY);
            }
            for (AbstractWidget w : rowWidgets) {
                if (!hasList || putInBottom) {
                    maxFooterBottomY = Math.max(maxFooterBottomY, w.getY() + w.getHeight());
                }
            }

            if (i > 0) {
                int spacing = rowY - controlRows.get(i - 1).get(0).getY();
                if (spacing >= 20 && spacing <= 28) {
                    minSpacing = Math.min(minSpacing, spacing);
                }
            }
        }

        int resolvedWidth = (maxCenterSpan > 0) ? maxCenterSpan : MenuLayout.DEFAULT_ROW_WIDTH;
        layout.rowWidth = Math.min(Math.max(160, resolvedWidth), Math.max(160, screen.width - 32));
        layout.buttonGap = inferredGap;
        layout.rowSpacing = (minSpacing != Integer.MAX_VALUE) ? minSpacing : MenuLayout.DEFAULT_ROW_SPACING;
        layout.startY = (firstControlY != Integer.MAX_VALUE) ? firstControlY : (screen.height / 4 + 48);

        int topSafeY = 8;
        int bottomSafeMargin = 12;
        for (AbstractWidget pinned : layout.pinnedWidgets) {
            if (pinned.getY() + pinned.getHeight() <= layout.startY) {
                topSafeY = Math.max(topSafeY, pinned.getY() + pinned.getHeight() + 6);
            } else if (pinned.getY() >= screen.height - 24) {
                bottomSafeMargin = Math.max(bottomSafeMargin, screen.height - pinned.getY() + 4);
            }
        }
        layout.minY = topSafeY;
        layout.bottomMargin = bottomSafeMargin;

        GlassMenus.registerModPaletteButtons(layout);

        boolean hadHooks = GlassMenus.fireLayoutHooksOnly(layout);
        for (AbstractWidget pinned : layout.pinnedWidgets) {
            originalBounds.putIfAbsent(pinned, new WidgetBounds(
                    pinned.getX(), pinned.getY(), pinned.getWidth(), pinned.getHeight()
            ));
        }
        layout.populatePaletteFromRows();
        GlassMenus.applyPresentationOverrides(layout);

        MenuLayoutConfig.SavedLayout defaultLayout = layout.toSavedLayout();

        Optional<MenuLayoutConfig.SavedLayout> savedOpt = MenuLayoutConfig.load(screenId);
        boolean hasCustomLayout = savedOpt.isPresent() || hadHooks;
        savedOpt.ifPresent(layout::applySavedLayout);

        boolean anchorBottom = !hasList && (firstControlY != Integer.MAX_VALUE && firstControlY > screen.height / 2);
        int bottomOffset = (maxFooterBottomY > 0) ? Math.max(6, screen.height - maxFooterBottomY) : 8;
        int headerStartY = (firstHeaderY != Integer.MAX_VALUE) ? Math.max(topSafeY, firstHeaderY) : topSafeY;

        if (GlassMenus.isEditButtonEnabled()) {
            Button editButton = layout.createEditButton(screenId);
            screen.addScreenWidget(editButton);
            GlassMenus.registerEditButton(screen, editButton);
        } else {
            Button oldEdit = GlassMenus.removeEditButton(screen);
            if (oldEdit != null) {
                screen.removeScreenWidget(oldEdit);
            }
        }

        AutoMenuState state = new AutoMenuState(
                screenId,
                layout,
                defaultLayout,
                editableWidgets,
                originalBounds,
                lists,
                hadHooks,
                hasCustomLayout,
                hasList,
                anchorBottom,
                headerStartY,
                bottomOffset
        );
        STATES.put(screen, state);

        if (hasCustomLayout) {
            applyState(screen, state);
        }
    }

    static void refreshMatching(Class<? extends Screen> screenClass) {
        List<Screen> targets = new ArrayList<>();
        synchronized (STATES) {
            for (Screen screen : STATES.keySet()) {
                if (screenClass.isInstance(screen)) {
                    targets.add(screen);
                }
            }
        }
        for (Screen screen : targets) {
            refresh(screen);
        }
    }

    static void refresh(Screen screen) {
        AutoMenuState state = STATES.get(screen);
        if (state == null) {
            return;
        }

        state.layout.removeAllProxiesFromScreen();

        Set<AbstractWidget> originals = Collections.newSetFromMap(new IdentityHashMap<>());
        originals.addAll(state.originalWidgets);
        for (MenuLayout.PaletteEntry entry : state.layout.getPalette().values()) {
            if (!originals.contains(entry.widget())) {
                screen.removeScreenWidget(entry.widget());
            }
        }
        Button oldEdit = GlassMenus.removeEditButton(screen);
        if (oldEdit != null) {
            screen.removeScreenWidget(oldEdit);
        }

        for (AbstractWidget original : state.originalWidgets) {
            WidgetBounds bounds = state.originalBounds.get(original);
            if (bounds != null) {
                original.setPosition(bounds.x, bounds.y);
                original.setWidth(bounds.width);
                original.setHeight(bounds.height);
            }
            if (!screen.children().contains(original)) {
                screen.addScreenWidget(original);
            }
        }

        attach(screen);
    }

    static void prepareForReturn(Screen screen) {
        AutoMenuState state = STATES.get(screen);
        if (state == null) {
            return;
        }

        state.layout.removeAllProxiesFromScreen();

        Set<AbstractWidget> originals = Collections.newSetFromMap(new IdentityHashMap<>());
        originals.addAll(state.originalWidgets);
        for (MenuLayout.PaletteEntry entry : state.layout.getPalette().values()) {
            if (!originals.contains(entry.widget())) {
                screen.removeScreenWidget(entry.widget());
            }
        }

        for (AbstractWidget original : state.originalWidgets) {
            WidgetBounds bounds = state.originalBounds.get(original);
            if (bounds != null) {
                original.setPosition(bounds.x, bounds.y);
                original.setWidth(bounds.width);
                original.setHeight(bounds.height);
            }
            if (!screen.children().contains(original)) {
                screen.addScreenWidget(original);
            }
        }

        state.needsReload = true;
    }

    static void onAfterReposition(Screen screen) {
        AutoMenuState state = STATES.get(screen);
        if (state == null) {
            return;
        }

        if (state.needsReload) {
            state.needsReload = false;

            for (AbstractWidget original : state.originalWidgets) {
                state.originalBounds.put(original, new WidgetBounds(
                        original.getX(), original.getY(), original.getWidth(), original.getHeight()
                ));
            }

            Optional<MenuLayoutConfig.SavedLayout> savedOpt = MenuLayoutConfig.load(state.screenId);
            if (savedOpt.isPresent()) {
                state.layout.applySavedLayout(savedOpt.get());
                state.hasCustomLayout = true;
            } else {
                state.layout.applySavedLayout(state.defaultLayout);
                state.hasCustomLayout = state.hadHooks;
            }
        }

        if (state.hasCustomLayout) {
            applyState(screen, state);
        }
    }

    private static void applyState(Screen screen, AutoMenuState state) {
        MenuLayout<Screen> layout = state.layout;

        for (AbstractWidget pinned : layout.pinnedWidgets) {
            WidgetBounds bounds = state.originalBounds.get(pinned);
            if (bounds != null) {
                pinned.setPosition(bounds.x, bounds.y);
                pinned.setWidth(bounds.width);
                pinned.setHeight(bounds.height);
            }
        }

        int gap = layout.getRowGap();

        if (state.hasList) {
            layout.beginPlacement();

            List<MenuLayout.MenuRow> activeMain = layout.mainRows.stream().filter(r -> !r.isEmpty()).toList();
            List<MenuLayout.MenuRow> activeBottom = layout.bottomRows.stream().filter(r -> !r.isEmpty()).toList();
            boolean hasIcons = !layout.iconRow.isEmpty();

            int pinnedHeaderBottom = 20;
            for (AbstractWidget pinned : layout.pinnedWidgets) {
                if (pinned.getY() < screen.height / 3) {
                    pinnedHeaderBottom = Math.max(pinnedHeaderBottom, pinned.getY() + pinned.getHeight() + 4);
                }
            }

            int headerTop = Math.max(pinnedHeaderBottom, state.headerStartY);
            int headerBottom = activeMain.isEmpty()
                    ? pinnedHeaderBottom
                    : layout.placeRowList(activeMain, headerTop, gap);

            int footerHeight = layout.measureBlockHeight(activeBottom, hasIcons, gap);
            int footerTop = Math.max(headerBottom + 48, screen.height - state.bottomOffset - footerHeight);
            if (footerTop + footerHeight > screen.height - 4) {
                footerTop = Math.max(headerBottom + 44, screen.height - 4 - footerHeight);
            }

            int y = footerTop;
            if (hasIcons) {
                layout.placeIconRowAt(y);
                y += layout.iconSize + gap;
            }
            if (!activeBottom.isEmpty()) {
                layout.placeRowList(activeBottom, y, gap);
            }
            layout.ensurePinnedAndFreeAdded();
            layout.finishPlacement(state.originalWidgets);

            int listTop = Math.max(24, headerBottom + 4);
            int listBottom = Math.min(screen.height - 4, footerTop - 4);
            int listHeight = Math.max(40, listBottom - listTop);
            for (AbstractSelectionList<?> list : state.lists) {
                list.setY(listTop);
                list.setHeight(listHeight);
            }
            return;
        }

        int totalHeight = layout.measureTotalHeight(gap);
        int startY;
        if (state.anchorBottom) {
            int desiredBottom = screen.height - state.bottomOffset;
            startY = Math.max(layout.minY, desiredBottom - totalHeight);
        } else {
            int maxStartY = screen.height - totalHeight - layout.bottomMargin;
            startY = Math.max(layout.minY, Math.min(layout.startY, maxStartY));
        }

        layout.placeRowsAt(startY, state.originalWidgets);
    }

    private static boolean isEditableControl(AbstractWidget widget) {
        if (widget.getWidth() <= 0 || widget.getHeight() <= 0) {
            return false;
        }
        return widget instanceof AbstractButton
                || widget instanceof AbstractSliderButton
                || widget instanceof EditBox
                || widget instanceof AbstractStringWidget;
    }

    private static List<List<AbstractWidget>> groupIntoVisualRows(List<AbstractWidget> widgets) {
        List<AbstractWidget> sorted = new ArrayList<>(widgets);
        sorted.sort(Comparator.comparingInt(AbstractWidget::getY).thenComparingInt(AbstractWidget::getX));

        List<List<AbstractWidget>> rows = new ArrayList<>();
        for (AbstractWidget widget : sorted) {
            if (rows.isEmpty()) {
                List<AbstractWidget> first = new ArrayList<>();
                first.add(widget);
                rows.add(first);
                continue;
            }
            List<AbstractWidget> lastRow = rows.get(rows.size() - 1);
            int rowY = lastRow.get(0).getY();
            if (Math.abs(widget.getY() - rowY) <= ROW_Y_TOLERANCE) {
                lastRow.add(widget);
            } else {
                List<AbstractWidget> next = new ArrayList<>();
                next.add(widget);
                rows.add(next);
            }
        }

        for (List<AbstractWidget> row : rows) {
            row.sort(Comparator.comparingInt(AbstractWidget::getX));
        }
        return rows;
    }

    private static Map<AbstractWidget, String> assignStableIds(List<AbstractWidget> widgets) {
        Map<AbstractWidget, String> result = new IdentityHashMap<>();
        Map<String, Integer> seenCounts = new HashMap<>();
        int fallbackIndex = 0;

        for (AbstractWidget widget : widgets) {
            String baseId = null;
            if (widget.getMessage().getContents() instanceof TranslatableContents tc) {
                baseId = tc.getKey();
            } else {
                String text = widget.getMessage().getString();
                if (text != null && !text.isBlank()) {
                    baseId = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "_");
                }
            }
            if (baseId == null || baseId.isBlank()) {
                baseId = "widget_" + (++fallbackIndex);
            }

            int count = seenCounts.merge(baseId, 1, Integer::sum);
            String finalId = (count == 1) ? baseId : (baseId + "_" + count);
            result.put(widget, finalId);
        }
        return result;
    }

    private record WidgetBounds(int x, int y, int width, int height) {}

    private static final class AutoMenuState {
        final String screenId;
        final MenuLayout<Screen> layout;
        final MenuLayoutConfig.SavedLayout defaultLayout;
        final List<AbstractWidget> originalWidgets;
        final Map<AbstractWidget, WidgetBounds> originalBounds;
        final List<AbstractSelectionList<?>> lists;
        final boolean hadHooks;
        boolean hasCustomLayout;
        final boolean hasList;
        final boolean anchorBottom;
        final int headerStartY;
        final int bottomOffset;
        boolean needsReload = false;

        AutoMenuState(
                String screenId,
                MenuLayout<Screen> layout,
                MenuLayoutConfig.SavedLayout defaultLayout,
                List<AbstractWidget> originalWidgets,
                Map<AbstractWidget, WidgetBounds> originalBounds,
                List<AbstractSelectionList<?>> lists,
                boolean hadHooks,
                boolean hasCustomLayout,
                boolean hasList,
                boolean anchorBottom,
                int headerStartY,
                int bottomOffset
        ) {
            this.screenId = screenId;
            this.layout = layout;
            this.defaultLayout = defaultLayout;
            this.originalWidgets = originalWidgets;
            this.originalBounds = originalBounds;
            this.lists = lists;
            this.hadHooks = hadHooks;
            this.hasCustomLayout = hasCustomLayout;
            this.hasList = hasList;
            this.anchorBottom = anchorBottom;
            this.headerStartY = headerStartY;
            this.bottomOffset = bottomOffset;
        }
    }
}