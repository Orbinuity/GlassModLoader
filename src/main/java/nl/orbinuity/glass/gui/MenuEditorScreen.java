package nl.orbinuity.glass.gui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

public class MenuEditorScreen extends Screen {
    private static final int TRAY_WIDTH = 152;
    private static final int HEADER_HEIGHT = 32;
    private static final int FOOTER_HEIGHT = 34;
    private static final int ITEM_HEIGHT = 20;
    private static final int ITEM_GAP = 4;
    private static final int ROW_STRIDE = ITEM_HEIGHT + ITEM_GAP + 2;
    private static final int ROW_PREVIEW_WIDTH = 200;
    private static final int SIDE_SLOT_SIZE = 20;
    private static final int SCROLLBAR_WIDTH = 4;
    private static final int SCROLL_STEP_PX = 16;

    private final Screen parent;
    private final String screenId;
    private final Map<String, MenuLayout.PaletteEntry> palette;

    private final List<MenuLayoutConfig.SavedRow> mainRows = new ArrayList<>();
    private final List<String> iconRow = new ArrayList<>();
    private final List<MenuLayoutConfig.SavedRow> bottomRows = new ArrayList<>();
    private final List<String> pinned = new ArrayList<>();

    private int trayScroll = 0;
    private int canvasScroll = 0;

    private boolean draggingTrayScrollbar = false;
    private int trayScrollbarGrabOffset = 0;
    private boolean draggingCanvasScrollbar = false;
    private int canvasScrollbarGrabOffset = 0;

    private @Nullable String draggedId = null;
    private @Nullable DragOrigin dragOrigin = null;

    private final List<ItemHitbox> trayHitboxes = new ArrayList<>();
    private final List<ItemHitbox> canvasItemHitboxes = new ArrayList<>();
    private final List<DropZone> dropZones = new ArrayList<>();

    public MenuEditorScreen(
            Screen parent,
            String screenId,
            MenuLayoutConfig.SavedLayout initialLayout,
            Map<String, MenuLayout.PaletteEntry> palette
    ) {
        super(Component.translatable("glass.menu.editor.title", screenId));
        this.parent = parent;
        this.screenId = screenId;
        this.palette = palette;

        Set<String> seen = new HashSet<>();
        for (MenuLayoutConfig.SavedRow row : initialLayout.mainRows) {
            MenuLayoutConfig.SavedRow clean = dedupeRow(row, seen);
            if (!clean.isEmpty()) this.mainRows.add(clean);
        }
        for (String id : initialLayout.iconRow) {
            if (seen.add(id)) this.iconRow.add(id);
        }
        for (MenuLayoutConfig.SavedRow row : initialLayout.bottomRows) {
            MenuLayoutConfig.SavedRow clean = dedupeRow(row, seen);
            if (!clean.isEmpty()) this.bottomRows.add(clean);
        }
        if (initialLayout.pinned != null) {
            for (String id : initialLayout.pinned) {
                if (seen.add(id)) this.pinned.add(id);
            }
        }
    }

    private static MenuLayoutConfig.SavedRow dedupeRow(MenuLayoutConfig.SavedRow row, Set<String> seen) {
        MenuLayoutConfig.SavedRow clean = new MenuLayoutConfig.SavedRow();
        if (row.left != null) {
            for (String id : row.left) if (seen.add(id)) clean.left.add(id);
        }
        if (row.center != null) {
            for (String id : row.center) if (seen.add(id)) clean.center.add(id);
        }
        if (row.right != null) {
            for (String id : row.right) if (seen.add(id)) clean.right.add(id);
        }
        return clean;
    }

    protected void init() {
        int footerY = this.height - 26;

        int rightPaneX = TRAY_WIDTH + 8;
        int rightPaneWidth = Math.max(120, this.width - TRAY_WIDTH - 16);
        int gap = 4;
        int totalTargetWidth = Math.min(268, rightPaneWidth);
        int btnWidth = (totalTargetWidth - gap * 2) / 3;
        int startX = rightPaneX + (rightPaneWidth - (btnWidth * 3 + gap * 2)) / 2;

        this.addRenderableWidget(
                Button.builder(Component.translatable("glass.menu.editor.save"), b -> this.saveAndClose())
                        .bounds(startX, footerY, btnWidth, 20)
                        .build()
        );
        this.addRenderableWidget(
                Button.builder(Component.translatable("glass.menu.editor.reset"), b -> this.resetAndClose())
                        .bounds(startX + btnWidth + gap, footerY, btnWidth, 20)
                        .build()
        );
        this.addRenderableWidget(
                Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
                        .bounds(startX + (btnWidth + gap) * 2, footerY, btnWidth, 20)
                        .build()
        );

        this.clampScrolls();
    }

    private void clampScrolls() {
        this.trayScroll = Mth.clamp(this.trayScroll, 0, this.getMaxTrayScroll());
        this.canvasScroll = Mth.clamp(this.canvasScroll, 0, this.getMaxCanvasScroll());
    }

    private int getTrayContentHeight() {
        int count = this.getHiddenPaletteIds().size();
        if (count == 0) return 0;
        return 6 + count * ITEM_HEIGHT + (count - 1) * ITEM_GAP + 6;
    }

    private int getMaxTrayScroll() {
        int viewportHeight = Math.max(1, this.height - HEADER_HEIGHT);
        return Math.max(0, this.getTrayContentHeight() - viewportHeight);
    }

    private int getTrayThumbHeight(int trackHeight) {
        int viewportHeight = Math.max(1, this.height - HEADER_HEIGHT);
        int contentHeight = Math.max(viewportHeight, this.getTrayContentHeight());
        return Mth.clamp((int) ((float) viewportHeight * trackHeight / contentHeight), 18, trackHeight);
    }

    private void updateTrayScrollFromMouse(int mouseY) {
        int maxScroll = this.getMaxTrayScroll();
        if (maxScroll <= 0) {
            this.trayScroll = 0;
            return;
        }
        int trackTop = HEADER_HEIGHT + 4;
        int trackHeight = Math.max(1, this.height - HEADER_HEIGHT - 8);
        int thumbHeight = this.getTrayThumbHeight(trackHeight);
        int thumbRange = Math.max(1, trackHeight - thumbHeight);
        int targetThumbTop = Mth.clamp(mouseY - this.trayScrollbarGrabOffset - trackTop, 0, thumbRange);
        this.trayScroll = Mth.clamp(Math.round((float) targetThumbTop / thumbRange * maxScroll), 0, maxScroll);
    }

    private int getCanvasContentHeight() {
        int contentHeight = 12;

        contentHeight += 12 + this.mainRows.size() * ROW_STRIDE;
        if (this.draggedId != null || this.mainRows.isEmpty()) {
            contentHeight += 22;
        }

        contentHeight += 8 + 12 + ITEM_HEIGHT + ITEM_GAP;

        contentHeight += 8 + 12 + this.bottomRows.size() * ROW_STRIDE;
        if (this.draggedId != null || this.bottomRows.isEmpty()) {
            contentHeight += 22;
        }

        contentHeight += 8 + 12 + this.pinned.size() * (ITEM_HEIGHT + ITEM_GAP);
        if (this.pinned.isEmpty() || (this.draggedId != null && this.canPin(this.draggedId))) {
            contentHeight += 22;
        }

        contentHeight += 12;
        return contentHeight;
    }

    private int getMaxCanvasScroll() {
        int viewportHeight = Math.max(1, this.height - HEADER_HEIGHT - FOOTER_HEIGHT);
        return Math.max(0, this.getCanvasContentHeight() - viewportHeight);
    }

    private int getCanvasThumbHeight(int trackHeight) {
        int viewportHeight = Math.max(1, this.height - HEADER_HEIGHT - FOOTER_HEIGHT);
        int contentHeight = Math.max(viewportHeight, this.getCanvasContentHeight());
        return Mth.clamp((int) ((float) viewportHeight * trackHeight / contentHeight), 18, trackHeight);
    }

    private void updateCanvasScrollFromMouse(int mouseY) {
        int maxScroll = this.getMaxCanvasScroll();
        if (maxScroll <= 0) {
            this.canvasScroll = 0;
            return;
        }
        int trackTop = HEADER_HEIGHT + 4;
        int trackHeight = Math.max(1, this.height - HEADER_HEIGHT - FOOTER_HEIGHT - 8);
        int thumbHeight = this.getCanvasThumbHeight(trackHeight);
        int thumbRange = Math.max(1, trackHeight - thumbHeight);
        int targetThumbTop = Mth.clamp(mouseY - this.canvasScrollbarGrabOffset - trackTop, 0, thumbRange);
        this.canvasScroll = Mth.clamp(Math.round((float) targetThumbTop / thumbRange * maxScroll), 0, maxScroll);
    }

    private void saveAndClose() {
        this.pruneEmptyRows();
        MenuLayoutConfig.SavedLayout saved = new MenuLayoutConfig.SavedLayout();
        saved.mainRows.addAll(this.mainRows);
        saved.iconRow.addAll(this.iconRow);
        saved.bottomRows.addAll(this.bottomRows);
        saved.pinned.addAll(this.pinned);

        MenuLayoutConfig.save(this.screenId, saved);
        GlassMenus.returnFromEditor(this.parent, this.minecraft);
    }

    private void resetAndClose() {
        MenuLayoutConfig.delete(this.screenId);
        GlassMenus.returnFromEditor(this.parent, this.minecraft);
    }

    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    private List<String> getHiddenPaletteIds() {
        Set<String> placed = new HashSet<>();
        for (MenuLayoutConfig.SavedRow r : this.mainRows) {
            placed.addAll(r.left);
            placed.addAll(r.center);
            placed.addAll(r.right);
        }
        placed.addAll(this.iconRow);
        for (MenuLayoutConfig.SavedRow r : this.bottomRows) {
            placed.addAll(r.left);
            placed.addAll(r.center);
            placed.addAll(r.right);
        }
        placed.addAll(this.pinned);
        if (this.draggedId != null) {
            placed.add(this.draggedId);
        }

        List<String> hidden = new ArrayList<>();
        for (String id : this.palette.keySet()) {
            if (!placed.contains(id)) {
                hidden.add(id);
            }
        }
        return hidden;
    }

    private void pruneEmptyRows() {
        this.mainRows.removeIf(MenuLayoutConfig.SavedRow::isEmpty);
        this.bottomRows.removeIf(MenuLayoutConfig.SavedRow::isEmpty);
    }

    private boolean canBeSquare(String id) {
        MenuLayout.PaletteEntry entry = this.palette.get(id);
        return entry == null || entry.canBeSquare();
    }

    private boolean canPin(String id) {
        MenuLayout.PaletteEntry entry = this.palette.get(id);
        return entry != null && entry.canPin();
    }

    public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
        this.trayHitboxes.clear();
        this.canvasItemHitboxes.clear();
        this.dropZones.clear();

        if (this.draggingTrayScrollbar) {
            this.updateTrayScrollFromMouse(mouseY);
        }
        if (this.draggingCanvasScrollbar) {
            this.updateCanvasScrollFromMouse(mouseY);
        }
        this.clampScrolls();

        int canvasBottom = this.height - FOOTER_HEIGHT;

        fillRect(graphics, 0, 0, this.width, this.height, 0xCC101218);
        fillRect(graphics, 0, HEADER_HEIGHT, TRAY_WIDTH, this.height - HEADER_HEIGHT, 0xDD1A1D26);

        this.renderTray(graphics, mouseX, mouseY);
        this.renderCanvas(graphics, mouseX, mouseY);

        fillRect(graphics, 0, 0, this.width, HEADER_HEIGHT, 0xFF141720);
        fillRect(graphics, TRAY_WIDTH, canvasBottom, this.width - TRAY_WIDTH, FOOTER_HEIGHT, 0xFF141720);

        fillRect(graphics, TRAY_WIDTH, 0, 1, this.height, 0xFF3E4455);
        fillRect(graphics, 0, HEADER_HEIGHT - 1, this.width, 1, 0xFF3E4455);
        fillRect(graphics, TRAY_WIDTH, canvasBottom, this.width - TRAY_WIDTH, 1, 0xFF3E4455);

        int maxCanvasScroll = this.getMaxCanvasScroll();
        if (maxCanvasScroll > 0) {
            int trackX = this.width - 8;
            int trackTop = HEADER_HEIGHT + 4;
            int trackHeight = Math.max(1, canvasBottom - HEADER_HEIGHT - 8);
            int thumbHeight = this.getCanvasThumbHeight(trackHeight);
            int thumbRange = Math.max(1, trackHeight - thumbHeight);
            int thumbY = trackTop + Math.round((float) this.canvasScroll / maxCanvasScroll * thumbRange);

            boolean thumbHovered = this.draggingCanvasScrollbar
                    || isInside(mouseX, mouseY, trackX - 2, thumbY, SCROLLBAR_WIDTH + 4, thumbHeight);

            fillRect(graphics, trackX, trackTop, SCROLLBAR_WIDTH, trackHeight, 0xFF11131A);
            fillRect(graphics, trackX, thumbY, SCROLLBAR_WIDTH, thumbHeight, thumbHovered ? 0xFF94A3B8 : 0xFF475569);
        }

        String trayTitle = Component.translatable("glass.menu.editor.tray.title").getString();
        graphics.text(this.font, this.trimWithEllipsis(trayTitle, TRAY_WIDTH - 16), 8, 12, 0xFFFFFFFF);

        String canvasTitle = Component.translatable("glass.menu.editor.canvas.header", this.screenId).getString();
        int rightHeaderMaxW = Math.max(20, this.width - TRAY_WIDTH - 24);
        graphics.text(this.font, this.trimWithEllipsis(canvasTitle, rightHeaderMaxW), TRAY_WIDTH + 12, 12, 0xFFCBD5E1);

        super.extractRenderState(graphics, mouseX, mouseY, a);

        if (this.draggedId != null) {
            String label = this.displayLabel(this.draggedId);
            boolean isMod = this.isModButton(this.draggedId);
            int ghostW = Math.min(140, Math.max(70, this.font.width(label) + 18));
            int gx = mouseX - ghostW / 2;
            int gy = mouseY - ITEM_HEIGHT / 2;
            fillRect(graphics, gx, gy, ghostW, ITEM_HEIGHT, isMod ? 0xEE1E3A5F : 0xEE334155);
            drawBorder(graphics, gx, gy, ghostW, ITEM_HEIGHT, 0xFF38BDF8);
            this.drawCenteredTrimmed(graphics, label, gx + 3, gy, ghostW - 6, ITEM_HEIGHT, 0xFFFFFFFF);
        } else if (!this.draggingTrayScrollbar && !this.draggingCanvasScrollbar) {
            String hoveredId = this.findHoveredItemId(mouseX, mouseY);
            if (hoveredId != null) {
                this.renderItemTooltip(graphics, hoveredId, mouseX, mouseY);
            }
        }
    }

    private void renderTray(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<String> hidden = this.getHiddenPaletteIds();
        int maxScroll = this.getMaxTrayScroll();
        int itemX = 6;
        int itemW = maxScroll > 0 ? TRAY_WIDTH - 18 : TRAY_WIDTH - 12;

        if (hidden.isEmpty()) {
            String emptyText = Component.translatable("glass.menu.editor.tray.empty").getString();
            this.drawCenteredTrimmed(graphics, emptyText, 6, HEADER_HEIGHT + 16, TRAY_WIDTH - 12, 14, 0xFF94A3B8);
        } else {
            int y = HEADER_HEIGHT + 6 - this.trayScroll;
            for (String id : hidden) {
                if (y + ITEM_HEIGHT > HEADER_HEIGHT && y < this.height) {
                    boolean isMod = this.isModButton(id);
                    boolean hovered = this.draggedId == null
                            && !this.draggingTrayScrollbar
                            && !this.draggingCanvasScrollbar
                            && mouseY >= HEADER_HEIGHT
                            && isInside(mouseX, mouseY, itemX, y, itemW, ITEM_HEIGHT);

                    int bg = isMod ? (hovered ? 0xFF254E70 : 0xFF1B3650) : (hovered ? 0xFF3E4656 : 0xFF2B303B);
                    int border = isMod ? 0xFF38BDF8 : 0xFF64748B;
                    fillRect(graphics, itemX, y, itemW, ITEM_HEIGHT, bg);
                    drawBorder(graphics, itemX, y, itemW, ITEM_HEIGHT, border);

                    String rawName = this.displayLabel(id);
                    String label = isMod
                            ? Component.translatable("glass.menu.editor.mod_prefix", rawName).getString()
                            : rawName;
                    this.drawCenteredTrimmed(graphics, label, itemX + 3, y, itemW - 6, ITEM_HEIGHT, 0xFFFFFFFF);
                    this.trayHitboxes.add(new ItemHitbox(itemX, y, itemW, ITEM_HEIGHT, id, Section.TRAY, -1, -1));
                }
                y += ITEM_HEIGHT + ITEM_GAP;
            }
        }

        if (maxScroll > 0) {
            int trackX = TRAY_WIDTH - 8;
            int trackTop = HEADER_HEIGHT + 4;
            int trackHeight = Math.max(1, this.height - HEADER_HEIGHT - 8);
            int thumbHeight = this.getTrayThumbHeight(trackHeight);
            int thumbRange = Math.max(1, trackHeight - thumbHeight);
            int thumbY = trackTop + Math.round((float) this.trayScroll / maxScroll * thumbRange);

            boolean thumbHovered = this.draggingTrayScrollbar
                    || isInside(mouseX, mouseY, trackX - 2, thumbY, SCROLLBAR_WIDTH + 4, thumbHeight);

            fillRect(graphics, trackX, trackTop, SCROLLBAR_WIDTH, trackHeight, 0xFF11131A);
            fillRect(graphics, trackX, thumbY, SCROLLBAR_WIDTH, thumbHeight, thumbHovered ? 0xFF94A3B8 : 0xFF475569);
        }

        if (this.draggedId != null) {
            boolean hovered = mouseX < TRAY_WIDTH && mouseY >= HEADER_HEIGHT && mouseY < this.height;
            int tint = hovered ? 0x66EF4444 : 0x22EF4444;
            fillRect(graphics, 2, HEADER_HEIGHT + 2, TRAY_WIDTH - 4, this.height - HEADER_HEIGHT - 4, tint);
            drawBorder(graphics, 2, HEADER_HEIGHT + 2, TRAY_WIDTH - 4, this.height - HEADER_HEIGHT - 4, hovered ? 0xFFF87171 : 0x88F87171);
            this.dropZones.add(new DropZone(0, HEADER_HEIGHT, TRAY_WIDTH, this.height - HEADER_HEIGHT, DropType.TRAY, -1, -1));
            if (hovered) {
                String dropHide = Component.translatable("glass.menu.editor.tray.drop_hide").getString();
                fillRect(graphics, 6, this.height - 24, TRAY_WIDTH - 12, 18, 0xCC7F1D1D);
                this.drawCenteredTrimmed(graphics, dropHide, 8, this.height - 24, TRAY_WIDTH - 16, 18, 0xFFFECACA);
            }
        }
    }

    private void renderCanvas(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int canvasX = TRAY_WIDTH + 12;
        int canvasW = Math.max(100, this.width - TRAY_WIDTH - 28);
        int centerX = canvasX + canvasW / 2;
        int rowW = Math.min(ROW_PREVIEW_WIDTH, Math.max(80, canvasW - 56));
        int rowX = centerX - rowW / 2;

        int y = HEADER_HEIGHT + 12 - this.canvasScroll;

        this.drawSectionLabel(graphics, "glass.menu.editor.section.main", rowX, y, rowW);
        y += 12;
        y = this.renderRowSection(graphics, mouseX, mouseY, this.mainRows, Section.MAIN_ROW, rowX, rowW, y);

        y += 8;
        this.drawSectionLabel(graphics, "glass.menu.editor.section.icon", rowX, y, rowW);
        y += 12;
        y = this.renderIconSection(graphics, mouseX, mouseY, centerX, rowX, rowW, y);

        y += 8;
        this.drawSectionLabel(graphics, "glass.menu.editor.section.bottom", rowX, y, rowW);
        y += 12;
        y = this.renderRowSection(graphics, mouseX, mouseY, this.bottomRows, Section.BOTTOM_ROW, rowX, rowW, y);

        y += 8;
        this.drawSectionLabel(graphics, "glass.menu.editor.section.pinned", rowX, y, rowW);
        y += 12;
        this.renderPinnedSection(graphics, mouseX, mouseY, rowX, rowW, y);
    }

    private void drawSectionLabel(GuiGraphicsExtractor graphics, String translationKey, int x, int y, int maxWidth) {
        if (this.isVisibleInCanvas(y, 10)) {
            String text = Component.translatable(translationKey).getString();
            graphics.text(this.font, this.trimWithEllipsis(text, maxWidth), x, y, 0xFF94A3B8);
        }
    }

    private int renderRowSection(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            List<MenuLayoutConfig.SavedRow> rows,
            Section section,
            int rowX,
            int rowW,
            int y
    ) {
        DropType newRowDrop = (section == Section.MAIN_ROW) ? DropType.NEW_MAIN_ROW : DropType.NEW_BOTTOM_ROW;
        DropType leftDrop = (section == Section.MAIN_ROW) ? DropType.MAIN_LEFT : DropType.BOTTOM_LEFT;
        DropType centerDrop = (section == Section.MAIN_ROW) ? DropType.MAIN_CENTER : DropType.BOTTOM_CENTER;
        DropType rightDrop = (section == Section.MAIN_ROW) ? DropType.MAIN_RIGHT : DropType.BOTTOM_RIGHT;

        String leftTag = Component.translatable("glass.menu.editor.drop.left").getString();
        String rightTag = Component.translatable("glass.menu.editor.drop.right").getString();
        String centerPrompt = Component.translatable("glass.menu.editor.drop.center").getString();
        String newRowPrompt = Component.translatable("glass.menu.editor.drop.new_row").getString();

        for (int r = 0; r < rows.size(); r++) {
            if (this.draggedId != null && this.isVisibleInCanvas(y - 3, 6)) {
                this.addAndDrawStripZone(graphics, mouseX, mouseY, rowX, y - 3, rowW, 6, newRowDrop, r);
            }

            if (this.isVisibleInCanvas(y, ITEM_HEIGHT)) {
                MenuLayoutConfig.SavedRow row = rows.get(r);

                int leftX = rowX;
                for (int i = 0; i < row.left.size(); i++) {
                    String id = row.left.get(i);
                    leftX -= ITEM_GAP + SIDE_SLOT_SIZE;
                    this.drawPlacedButton(graphics, mouseX, mouseY, leftX, y, SIDE_SLOT_SIZE, ITEM_HEIGHT, id, section, r, -(i + 1), true);
                }
                if (this.draggedId != null && this.canBeSquare(this.draggedId)) {
                    int slotX = leftX - ITEM_GAP - SIDE_SLOT_SIZE;
                    this.addAndDrawBoxZone(graphics, mouseX, mouseY, slotX, y, SIDE_SLOT_SIZE, ITEM_HEIGHT, leftTag, leftDrop, r, row.left.size());
                }

                int count = row.center.size();
                if (count > 0) {
                    int totalGap = (count - 1) * ITEM_GAP;
                    int baseW = (rowW - totalGap) / count;
                    int rem = (rowW - totalGap) % count;
                    int cx = rowX;
                    for (int i = 0; i < count; i++) {
                        int w = baseW + (i < rem ? 1 : 0);
                        String id = row.center.get(i);
                        this.drawPlacedButton(graphics, mouseX, mouseY, cx, y, w, ITEM_HEIGHT, id, section, r, i, false);
                        if (this.draggedId != null) {
                            int half = w / 2;
                            this.dropZones.add(new DropZone(cx, y, half, ITEM_HEIGHT, centerDrop, r, i));
                            this.dropZones.add(new DropZone(cx + half, y, w - half, ITEM_HEIGHT, centerDrop, r, i + 1));
                        }
                        cx += w + ITEM_GAP;
                    }
                    if (this.draggedId != null && this.isPointerInCanvas(mouseY) && isInside(mouseX, mouseY, rowX, y, rowW, ITEM_HEIGHT)) {
                        drawBorder(graphics, rowX, y, rowW, ITEM_HEIGHT, 0xFF22C55E);
                    }
                } else if (this.draggedId != null) {
                    this.addAndDrawBoxZone(graphics, mouseX, mouseY, rowX, y, rowW, ITEM_HEIGHT, centerPrompt, centerDrop, r, 0);
                }

                int rightX = rowX + rowW;
                for (int i = 0; i < row.right.size(); i++) {
                    String id = row.right.get(i);
                    rightX += ITEM_GAP;
                    this.drawPlacedButton(graphics, mouseX, mouseY, rightX, y, SIDE_SLOT_SIZE, ITEM_HEIGHT, id, section, r, 1000 + i, true);
                    rightX += SIDE_SLOT_SIZE;
                }
                if (this.draggedId != null && this.canBeSquare(this.draggedId)) {
                    int slotX = rightX + ITEM_GAP;
                    this.addAndDrawBoxZone(graphics, mouseX, mouseY, slotX, y, SIDE_SLOT_SIZE, ITEM_HEIGHT, rightTag, rightDrop, r, row.right.size());
                }
            }

            y += ROW_STRIDE;
        }

        if (this.draggedId != null || rows.isEmpty()) {
            if (this.isVisibleInCanvas(y, 18)) {
                this.addAndDrawBoxZone(graphics, mouseX, mouseY, rowX, y, rowW, 18, newRowPrompt, newRowDrop, rows.size(), 0);
            }
            y += 22;
        }

        return y;
    }

    private int renderIconSection(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int centerX, int rowX, int rowW, int y) {
        if (this.isVisibleInCanvas(y, ITEM_HEIGHT)) {
            int count = this.iconRow.size();
            if (count > 0) {
                int totalW = count * SIDE_SLOT_SIZE + (count - 1) * ITEM_GAP;
                int startX = centerX - totalW / 2;
                for (int i = 0; i < count; i++) {
                    int ix = startX + i * (SIDE_SLOT_SIZE + ITEM_GAP);
                    String id = this.iconRow.get(i);
                    this.drawPlacedButton(graphics, mouseX, mouseY, ix, y, SIDE_SLOT_SIZE, ITEM_HEIGHT, id, Section.ICON_ROW, 0, i, true);
                }
                if (this.draggedId != null && this.canBeSquare(this.draggedId)) {
                    String plusTag = Component.translatable("glass.menu.editor.drop.plus").getString();
                    int addX = startX + totalW + ITEM_GAP;
                    this.addAndDrawBoxZone(graphics, mouseX, mouseY, addX, y, SIDE_SLOT_SIZE, ITEM_HEIGHT, plusTag, DropType.ICON_ROW, 0, count);
                    this.addAndDrawBoxZone(graphics, mouseX, mouseY, startX - ITEM_GAP - SIDE_SLOT_SIZE, y, SIDE_SLOT_SIZE, ITEM_HEIGHT, plusTag, DropType.ICON_ROW, 0, 0);
                }
            } else if (this.draggedId == null || this.canBeSquare(this.draggedId)) {
                String iconPrompt = Component.translatable("glass.menu.editor.drop.icon").getString();
                this.addAndDrawBoxZone(graphics, mouseX, mouseY, rowX, y, rowW, ITEM_HEIGHT, iconPrompt, DropType.ICON_ROW, 0, 0);
            }
        }
        return y + ITEM_HEIGHT + ITEM_GAP;
    }

    private int renderPinnedSection(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int rowX, int rowW, int y) {
        for (int i = 0; i < this.pinned.size(); i++) {
            if (this.isVisibleInCanvas(y, ITEM_HEIGHT)) {
                this.drawPlacedButton(graphics, mouseX, mouseY, rowX, y, rowW, ITEM_HEIGHT, this.pinned.get(i), Section.PINNED, 0, i, false);
            }
            y += ITEM_HEIGHT + ITEM_GAP;
        }

        boolean allowPinDrop = this.draggedId != null && this.canPin(this.draggedId);
        if (this.pinned.isEmpty() || allowPinDrop) {
            if (this.isVisibleInCanvas(y, 18)) {
                String pinnedPrompt = Component.translatable("glass.menu.editor.drop.pinned").getString();
                if (allowPinDrop) {
                    this.addAndDrawBoxZone(graphics, mouseX, mouseY, rowX, y, rowW, 18, pinnedPrompt, DropType.PINNED, 0, this.pinned.size());
                } else {
                    fillRect(graphics, rowX, y, rowW, 18, 0x331E293B);
                    drawBorder(graphics, rowX, y, rowW, 18, 0x8864748B);
                    this.drawCenteredTrimmed(graphics, pinnedPrompt, rowX + 2, y, rowW - 4, 18, 0xFF94A3B8);
                }
            }
            y += 22;
        }
        return y;
    }

    private boolean isVisibleInCanvas(int y, int h) {
        return y + h > HEADER_HEIGHT && y < this.height - FOOTER_HEIGHT;
    }

    private boolean isPointerInCanvas(int my) {
        return my >= HEADER_HEIGHT && my < this.height - FOOTER_HEIGHT;
    }

    private void drawPlacedButton(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            int x,
            int y,
            int w,
            int h,
            String id,
            Section section,
            int rowIndex,
            int slotCode,
            boolean compact
    ) {
        boolean isMod = this.isModButton(id);
        boolean hovered = this.draggedId == null
                && !this.draggingTrayScrollbar
                && !this.draggingCanvasScrollbar
                && this.isPointerInCanvas(mouseY)
                && isInside(mouseX, mouseY, x, y, w, h);

        int bg = isMod ? (hovered ? 0xFF254E70 : 0xFF1B3650) : (hovered ? 0xFF475569 : 0xFF334155);
        int border = isMod ? 0xFF38BDF8 : (hovered ? 0xFFE2E8F0 : 0xFF64748B);
        fillRect(graphics, x, y, w, h, bg);
        drawBorder(graphics, x, y, w, h, border);

        String label = this.displayLabel(id);
        if (compact && label.length() > 2) {
            label = label.substring(0, 2);
        }
        this.drawCenteredTrimmed(graphics, label, x + 2, y, w - 4, h, 0xFFFFFFFF);
        this.canvasItemHitboxes.add(new ItemHitbox(x, y, w, h, id, section, rowIndex, slotCode));
    }

    private void addAndDrawBoxZone(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            int x,
            int y,
            int w,
            int h,
            String text,
            DropType type,
            int rowIndex,
            int insertIndex
    ) {
        boolean hovered = this.draggedId != null
                && this.isPointerInCanvas(mouseY)
                && isInside(mouseX, mouseY, x, y, w, h);
        fillRect(graphics, x, y, w, h, hovered ? 0x6622C55E : 0x331E293B);
        drawBorder(graphics, x, y, w, h, hovered ? 0xFF4ADE80 : 0x8864748B);
        this.drawCenteredTrimmed(graphics, text, x + 2, y, w - 4, h, hovered ? 0xFFFFFFFF : 0xFF94A3B8);
        if (this.draggedId != null) {
            this.dropZones.add(new DropZone(x, y, w, h, type, rowIndex, insertIndex));
        }
    }

    private void addAndDrawStripZone(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            int x,
            int y,
            int w,
            int h,
            DropType type,
            int rowIndex
    ) {
        boolean hovered = this.isPointerInCanvas(mouseY) && isInside(mouseX, mouseY, x, y, w, h);
        if (hovered) {
            fillRect(graphics, x, y + 2, w, 2, 0xFF4ADE80);
        }
        this.dropZones.add(new DropZone(x, y, w, h, type, rowIndex, 0));
    }

    private @Nullable String findHoveredItemId(int mouseX, int mouseY) {
        if (mouseX < TRAY_WIDTH && mouseY >= HEADER_HEIGHT && mouseY < this.height) {
            for (ItemHitbox box : this.trayHitboxes) {
                if (isInside(mouseX, mouseY, box.x, box.y, box.w, box.h)) {
                    return box.id;
                }
            }
        } else if (mouseX >= TRAY_WIDTH && this.isPointerInCanvas(mouseY)) {
            for (ItemHitbox box : this.canvasItemHitboxes) {
                if (isInside(mouseX, mouseY, box.x, box.y, box.w, box.h)) {
                    return box.id;
                }
            }
        }
        return null;
    }

    private void renderItemTooltip(GuiGraphicsExtractor graphics, String id, int mouseX, int mouseY) {
        MenuLayout.PaletteEntry entry = this.palette.get(id);
        String title = this.displayLabel(id);

        boolean isMod = entry != null && entry.isMod();
        String sourceLine;
        int sourceColor;
        if (isMod) {
            String modName = entry.modName();
            sourceLine = (modName != null && !modName.isBlank())
                    ? Component.translatable("glass.menu.editor.tooltip.mod", modName).getString()
                    : Component.translatable("glass.menu.editor.tooltip.mod_unknown").getString();
            sourceColor = 0xFF38BDF8;
        } else {
            sourceLine = Component.translatable("glass.menu.editor.tooltip.vanilla").getString();
            sourceColor = 0xFF94A3B8;
        }

        int padX = 6;
        int padY = 5;
        int lineGap = 3;
        int maxTextW = Math.max(40, this.width - 24);
        String line1 = this.trimWithEllipsis(title, maxTextW);
        String line2 = this.trimWithEllipsis(sourceLine, maxTextW);

        int boxW = Math.max(this.font.width(line1), this.font.width(line2)) + padX * 2;
        int boxH = padY * 2 + 8 + lineGap + 8;

        int tx = mouseX + 10;
        int ty = mouseY - boxH - 4;
        if (tx + boxW > this.width - 4) {
            tx = Math.max(4, mouseX - boxW - 10);
        }
        if (ty < 4) {
            ty = Math.min(this.height - boxH - 4, mouseY + 14);
        }

        fillRect(graphics, tx, ty, boxW, boxH, 0xEE0F172A);
        drawBorder(graphics, tx, ty, boxW, boxH, isMod ? 0xFF38BDF8 : 0xFF64748B);
        graphics.text(this.font, line1, tx + padX, ty + padY, 0xFFFFFFFF);
        graphics.text(this.font, line2, tx + padX, ty + padY + 8 + lineGap, sourceColor);
    }

    public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }

        int mx = (int) event.x();
        int my = (int) event.y();

        if (mx < TRAY_WIDTH && my >= HEADER_HEIGHT && my < this.height) {
            int maxScroll = this.getMaxTrayScroll();
            if (maxScroll > 0 && mx >= TRAY_WIDTH - 10) {
                int trackTop = HEADER_HEIGHT + 4;
                int trackHeight = Math.max(1, this.height - HEADER_HEIGHT - 8);
                int thumbHeight = this.getTrayThumbHeight(trackHeight);
                int thumbRange = Math.max(1, trackHeight - thumbHeight);
                int thumbY = trackTop + Math.round((float) this.trayScroll / maxScroll * thumbRange);

                this.draggingTrayScrollbar = true;
                if (my >= thumbY && my <= thumbY + thumbHeight) {
                    this.trayScrollbarGrabOffset = my - thumbY;
                } else {
                    this.trayScrollbarGrabOffset = thumbHeight / 2;
                    this.updateTrayScrollFromMouse(my);
                }
                return true;
            }

            for (ItemHitbox box : this.trayHitboxes) {
                if (isInside(mx, my, box.x, box.y, box.w, box.h)) {
                    this.draggedId = box.id;
                    this.dragOrigin = new DragOrigin(Section.TRAY, -1, -1);
                    return true;
                }
            }
            return false;
        }

        if (mx >= TRAY_WIDTH && this.isPointerInCanvas(my)) {
            int maxCanvasScroll = this.getMaxCanvasScroll();
            if (maxCanvasScroll > 0 && mx >= this.width - 10) {
                int trackTop = HEADER_HEIGHT + 4;
                int trackHeight = Math.max(1, this.height - HEADER_HEIGHT - FOOTER_HEIGHT - 8);
                int thumbHeight = this.getCanvasThumbHeight(trackHeight);
                int thumbRange = Math.max(1, trackHeight - thumbHeight);
                int thumbY = trackTop + Math.round((float) this.canvasScroll / maxCanvasScroll * thumbRange);

                this.draggingCanvasScrollbar = true;
                if (my >= thumbY && my <= thumbY + thumbHeight) {
                    this.canvasScrollbarGrabOffset = my - thumbY;
                } else {
                    this.canvasScrollbarGrabOffset = thumbHeight / 2;
                    this.updateCanvasScrollFromMouse(my);
                }
                return true;
            }

            for (ItemHitbox box : this.canvasItemHitboxes) {
                if (isInside(mx, my, box.x, box.y, box.w, box.h)) {
                    this.removeFromSection(box.section, box.rowIndex, box.slotCode);
                    this.draggedId = box.id;
                    this.dragOrigin = new DragOrigin(box.section, box.rowIndex, box.slotCode);
                    return true;
                }
            }
        }

        return false;
    }

    public boolean mouseReleased(final MouseButtonEvent event) {
        if (this.draggingTrayScrollbar) {
            this.draggingTrayScrollbar = false;
            return true;
        }
        if (this.draggingCanvasScrollbar) {
            this.draggingCanvasScrollbar = false;
            return true;
        }

        if (this.draggedId != null) {
            int mx = (int) event.x();
            int my = (int) event.y();

            DropZone target = null;
            boolean inDropArea = mx < TRAY_WIDTH
                    ? (my >= HEADER_HEIGHT && my < this.height)
                    : this.isPointerInCanvas(my);

            if (inDropArea) {
                for (DropZone zone : this.dropZones) {
                    if (isInside(mx, my, zone.x, zone.y, zone.w, zone.h)) {
                        target = zone;
                        break;
                    }
                }
            }

            if (target != null) {
                this.applyDrop(this.draggedId, target);
                this.pruneEmptyRows();
            } else if (this.dragOrigin != null && this.dragOrigin.section != Section.TRAY) {
                this.restoreOrigin(this.draggedId, this.dragOrigin);
            }

            this.draggedId = null;
            this.dragOrigin = null;
            this.clampScrolls();
            return true;
        }
        return super.mouseReleased(event);
    }

    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY) {
        int delta = scrollY > 0 ? -1 : 1;
        if (mouseX < TRAY_WIDTH) {
            this.trayScroll = Mth.clamp(this.trayScroll + delta * SCROLL_STEP_PX, 0, this.getMaxTrayScroll());
        } else {
            this.canvasScroll = Mth.clamp(this.canvasScroll + delta * SCROLL_STEP_PX, 0, this.getMaxCanvasScroll());
        }
        return true;
    }

    private void removeFromSection(Section section, int rowIndex, int slotCode) {
        if (section == Section.ICON_ROW) {
            if (slotCode >= 0 && slotCode < this.iconRow.size()) this.iconRow.remove(slotCode);
            return;
        }
        if (section == Section.PINNED) {
            if (slotCode >= 0 && slotCode < this.pinned.size()) this.pinned.remove(slotCode);
            return;
        }

        List<MenuLayoutConfig.SavedRow> list = (section == Section.MAIN_ROW) ? this.mainRows : this.bottomRows;
        if (rowIndex < 0 || rowIndex >= list.size()) return;
        MenuLayoutConfig.SavedRow row = list.get(rowIndex);

        if (slotCode < 0) {
            int idx = -slotCode - 1;
            if (idx >= 0 && idx < row.left.size()) row.left.remove(idx);
        } else if (slotCode >= 1000) {
            int idx = slotCode - 1000;
            if (idx >= 0 && idx < row.right.size()) row.right.remove(idx);
        } else {
            if (slotCode >= 0 && slotCode < row.center.size()) row.center.remove(slotCode);
        }
    }

    private void restoreOrigin(String id, DragOrigin origin) {
        if (origin.section == Section.ICON_ROW) {
            int idx = Math.max(0, Math.min(origin.slotCode, this.iconRow.size()));
            this.iconRow.add(idx, id);
            return;
        }
        if (origin.section == Section.PINNED) {
            int idx = Math.max(0, Math.min(origin.slotCode, this.pinned.size()));
            this.pinned.add(idx, id);
            return;
        }

        List<MenuLayoutConfig.SavedRow> list = (origin.section == Section.MAIN_ROW) ? this.mainRows : this.bottomRows;
        if (origin.rowIndex < 0 || origin.rowIndex >= list.size()) {
            list.add(new MenuLayoutConfig.SavedRow(List.of(), List.of(id), List.of()));
            return;
        }
        MenuLayoutConfig.SavedRow row = list.get(origin.rowIndex);
        if (origin.slotCode < 0) {
            int idx = Math.max(0, Math.min(-origin.slotCode - 1, row.left.size()));
            row.left.add(idx, id);
        } else if (origin.slotCode >= 1000) {
            int idx = Math.max(0, Math.min(origin.slotCode - 1000, row.right.size()));
            row.right.add(idx, id);
        } else {
            int idx = Math.max(0, Math.min(origin.slotCode, row.center.size()));
            row.center.add(idx, id);
        }
    }

    private void applyDrop(String id, DropZone target) {
        switch (target.type) {
            case TRAY -> {
            }
            case ICON_ROW -> {
                int idx = Math.max(0, Math.min(target.insertIndex, this.iconRow.size()));
                this.iconRow.add(idx, id);
            }
            case PINNED -> {
                if (this.canPin(id) && !this.pinned.contains(id)) {
                    this.pinned.add(id);
                }
            }
            case NEW_MAIN_ROW -> {
                int idx = Math.max(0, Math.min(target.rowIndex, this.mainRows.size()));
                this.mainRows.add(idx, new MenuLayoutConfig.SavedRow(List.of(), List.of(id), List.of()));
            }
            case NEW_BOTTOM_ROW -> {
                int idx = Math.max(0, Math.min(target.rowIndex, this.bottomRows.size()));
                this.bottomRows.add(idx, new MenuLayoutConfig.SavedRow(List.of(), List.of(id), List.of()));
            }
            case MAIN_LEFT -> this.mainRows.get(target.rowIndex).left.add(id);
            case MAIN_RIGHT -> this.mainRows.get(target.rowIndex).right.add(id);
            case MAIN_CENTER -> {
                List<String> center = this.mainRows.get(target.rowIndex).center;
                center.add(Math.max(0, Math.min(target.insertIndex, center.size())), id);
            }
            case BOTTOM_LEFT -> this.bottomRows.get(target.rowIndex).left.add(id);
            case BOTTOM_RIGHT -> this.bottomRows.get(target.rowIndex).right.add(id);
            case BOTTOM_CENTER -> {
                List<String> center = this.bottomRows.get(target.rowIndex).center;
                center.add(Math.max(0, Math.min(target.insertIndex, center.size())), id);
            }
        }
    }

    private String displayLabel(String id) {
        MenuLayout.PaletteEntry entry = this.palette.get(id);
        return entry != null ? entry.displayName() : id;
    }

    private boolean isModButton(String id) {
        MenuLayout.PaletteEntry entry = this.palette.get(id);
        return entry != null && entry.isMod();
    }

    private String trimWithEllipsis(String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (this.font.width(text) <= maxWidth) return text;
        String ellipsis = "...";
        int ellipsisWidth = this.font.width(ellipsis);
        if (maxWidth <= ellipsisWidth) {
            return this.font.plainSubstrByWidth(text, maxWidth);
        }
        return this.font.plainSubstrByWidth(text, maxWidth - ellipsisWidth) + ellipsis;
    }

    private void drawCenteredTrimmed(GuiGraphicsExtractor graphics, String text, int x, int y, int w, int h, int color) {
        String trimmed = this.trimWithEllipsis(text, Math.max(4, w));
        int tw = this.font.width(trimmed);
        graphics.text(this.font, trimmed, x + (w - tw) / 2, y + (h - 8) / 2, color);
    }

    private static void fillRect(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        graphics.fillGradient(x, y, x + w, y + h, color, color);
    }

    private static void drawBorder(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        fillRect(graphics, x, y, w, 1, color);
        fillRect(graphics, x, y + h - 1, w, 1, color);
        fillRect(graphics, x, y, 1, h, color);
        fillRect(graphics, x + w - 1, y, 1, h, color);
    }

    private static boolean isInside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private enum Section { TRAY, MAIN_ROW, ICON_ROW, BOTTOM_ROW, PINNED }

    private enum DropType {
        TRAY,
        NEW_MAIN_ROW, MAIN_LEFT, MAIN_CENTER, MAIN_RIGHT,
        ICON_ROW,
        NEW_BOTTOM_ROW, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT,
        PINNED
    }

    private record ItemHitbox(int x, int y, int w, int h, String id, Section section, int rowIndex, int slotCode) {}
    private record DropZone(int x, int y, int w, int h, DropType type, int rowIndex, int insertIndex) {}
    private record DragOrigin(Section section, int rowIndex, int slotCode) {}
}