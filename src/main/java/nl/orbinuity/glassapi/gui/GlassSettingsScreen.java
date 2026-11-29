package nl.orbinuity.glassapi.gui;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import nl.orbinuity.glass.GlassBootstrap;
import nl.orbinuity.glass.GlassMod;
import nl.orbinuity.glass.GlassModConfig;
import nl.orbinuity.glass.GlassRegister;
import nl.orbinuity.glass.gui.GlassMenus;
import nl.orbinuity.glassapi.GlassAPI;
import nl.orbinuity.glassapi.GlassAPIConfig;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GlassSettingsScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlassSettingsScreen.class);

    private static final int HEADER_HEIGHT = 36;
    private static final int TOOLBAR_HEIGHT = 28;
    private static final int FOOTER_HEIGHT = 34;
    private static final int TAB_WIDTH = 110;
    private static final int TAB_HEIGHT = 20;
    private static final int TAB_GAP = 6;
    private static final int RELOAD_BTN_WIDTH = 74;
    private static final int LIST_ROW_HEIGHT = 34;
    private static final int LIST_ROW_GAP = 4;
    private static final int LIST_ICON_SIZE = 24;
    private static final int TOGGLE_BTN_WIDTH = 52;
    private static final int TOGGLE_BTN_HEIGHT = 16;
    private static final int DETAIL_ICON_SIZE = 40;
    private static final int SCROLLBAR_WIDTH = 4;
    private static final int SCROLL_STEP_PX = 18;

    private static final Map<String, Optional<Identifier>> ICON_CACHE = new ConcurrentHashMap<>();

    private final @Nullable Screen parent;
    private final List<ModEntry> allMods = new ArrayList<>();
    private final List<ModEntry> filteredMods = new ArrayList<>();

    private Tab activeTab = Tab.MODS;
    private String searchQuery = "";
    private @Nullable String selectedModId = null;
    private boolean hasPendingChanges = false;
    private boolean restartRequired = false;
    private boolean editButtonSettingChanged = false;

    private int listScroll = 0;
    private int detailScroll = 0;
    private boolean draggingListScrollbar = false;
    private int listScrollbarGrabOffset = 0;

    private @Nullable Button modsTabButton;
    private @Nullable Button settingsTabButton;
    private @Nullable EditBox searchBox;
    private @Nullable Button reloadButton;
    private @Nullable Button websiteButton;
    private @Nullable Button editButtonToggle;

    private final List<ListRowHitbox> modRowHitboxes = new ArrayList<>();

    public GlassSettingsScreen(@Nullable Screen parent) {
        super(GlassAPI.translatable("screen.glass_settings.title"));
        this.parent = parent;
        this.loadModList();
    }

    private void loadModList() {
        this.allMods.clear();
        if (GlassBootstrap.glassMods != null) {
            for (Map.Entry<Class<?>, GlassMod> entry : GlassBootstrap.glassMods.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    this.allMods.add(new ModEntry(entry.getKey(), entry.getValue()));
                }
            }
            this.allMods.sort(Comparator.comparing(
                    entry -> entry.displayName().toLowerCase(Locale.ROOT)
            ));
        }
        this.applySearchFilter();
    }

    private void applySearchFilter() {
        this.filteredMods.clear();
        String query = this.searchQuery.trim().toLowerCase(Locale.ROOT);

        if (query.isEmpty()) {
            this.filteredMods.addAll(this.allMods);
        } else {
            for (ModEntry entry : this.allMods) {
                if (entry.matches(query)) {
                    this.filteredMods.add(entry);
                }
            }
        }

        if (this.filteredMods.isEmpty()) {
            this.selectedModId = null;
        } else if (this.getSelectedMod() == null) {
            this.selectedModId = this.filteredMods.get(0).meta.modId();
            this.detailScroll = 0;
        }

        this.clampScrolls();
        this.updateWebsiteButton();
    }

    private void onSearchChanged(String newQuery) {
        this.searchQuery = newQuery;
        this.listScroll = 0;
        this.applySearchFilter();
    }

    private void reloadAllMods() {
        GlassModConfig.load();
        GlassAPIConfig.load();
        try {
            GlassBootstrap.bootstrap();
        } catch (Exception e) {
            LOGGER.error("Failed to reload mods via GlassBootstrap.bootstrap()", e);
        }
        ICON_CACHE.clear();
        this.hasPendingChanges = false;
        this.listScroll = 0;
        this.detailScroll = 0;
        this.loadModList();
        this.updateEditButtonToggle();
    }

    private Component getEditButtonToggleLabel() {
        Component state = GlassAPIConfig.isEditButtonEnabled() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
        return GlassAPI.translatable("screen.glass_settings.settings.enable_edit_button", state);
    }

    private void updateEditButtonToggle() {
        if (this.editButtonToggle != null) {
            this.editButtonToggle.setMessage(this.getEditButtonToggleLabel());
        }
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int tabStartX = centerX - (TAB_WIDTH * 2 + TAB_GAP) / 2;
        int tabY = (HEADER_HEIGHT - TAB_HEIGHT) / 2;

        this.modsTabButton = this.addRenderableWidget(
                Button.builder(GlassAPI.translatable("screen.glass_settings.tab.mods"), b -> this.selectTab(Tab.MODS))
                        .bounds(tabStartX, tabY, TAB_WIDTH, TAB_HEIGHT)
                        .build()
        );
        this.settingsTabButton = this.addRenderableWidget(
                Button.builder(GlassAPI.translatable("screen.glass_settings.tab.settings"), b -> this.selectTab(Tab.SETTINGS))
                        .bounds(tabStartX + TAB_WIDTH + TAB_GAP, tabY, TAB_WIDTH, TAB_HEIGHT)
                        .build()
        );

        int toolbarY = HEADER_HEIGHT + (TOOLBAR_HEIGHT - 20) / 2;
        int reloadX = this.width - RELOAD_BTN_WIDTH - 8;
        int searchW = Math.max(60, reloadX - 14);

        this.searchBox = new EditBox(
                this.font,
                8,
                toolbarY,
                searchW,
                20,
                GlassAPI.translatable("screen.glass_settings.mods.search")
        );
        this.searchBox.setHint(GlassAPI.translatable("screen.glass_settings.mods.search"));
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(this::onSearchChanged);
        this.addRenderableWidget(this.searchBox);

        this.reloadButton = this.addRenderableWidget(
                Button.builder(GlassAPI.translatable("screen.glass_settings.mods.reload"), b -> this.reloadAllMods())
                        .bounds(reloadX, toolbarY, RELOAD_BTN_WIDTH, 20)
                        .build()
        );

        this.websiteButton = this.addRenderableWidget(
                Button.builder(GlassAPI.translatable("screen.glass_settings.mods.website"), b -> this.openSelectedWebsite())
                        .bounds(0, 0, 120, 20)
                        .build()
        );

        int settingsBtnW = Math.min(220, Math.max(140, this.width - 32));
        this.editButtonToggle = this.addRenderableWidget(
                Button.builder(this.getEditButtonToggleLabel(), b -> {
                            GlassAPIConfig.toggleEditButton();
                            this.editButtonSettingChanged = true;
                            this.updateEditButtonToggle();
                        })
                        .bounds(centerX - settingsBtnW / 2, HEADER_HEIGHT + 24, settingsBtnW, 20)
                        .build()
        );

        this.addRenderableWidget(
                Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
                        .bounds(centerX - 75, this.height - 27, 150, 20)
                        .build()
        );

        this.updateTabState();
        this.updateWebsiteButton();
        this.clampScrolls();
    }

    private void selectTab(Tab tab) {
        if (this.activeTab == tab) {
            return;
        }
        this.activeTab = tab;
        this.draggingListScrollbar = false;
        this.updateTabState();
        this.updateWebsiteButton();
    }

    private void updateTabState() {
        boolean isMods = this.activeTab == Tab.MODS;
        if (this.modsTabButton != null) {
            this.modsTabButton.active = !isMods;
        }
        if (this.settingsTabButton != null) {
            this.settingsTabButton.active = isMods;
        }
        if (this.searchBox != null) {
            this.searchBox.visible = isMods;
            this.searchBox.active = isMods;
            if (!isMods) {
                this.searchBox.setFocused(false);
            }
        }
        if (this.reloadButton != null) {
            this.reloadButton.visible = isMods;
            this.reloadButton.active = isMods;
        }
        if (this.editButtonToggle != null) {
            this.editButtonToggle.visible = !isMods;
            this.editButtonToggle.active = !isMods;
        }
    }

    private void updateWebsiteButton() {
        if (this.websiteButton == null) {
            return;
        }
        ModEntry selected = this.getSelectedMod();
        boolean show = this.activeTab == Tab.MODS
                && selected != null
                && !selected.meta.modWebsite().isBlank();
        this.websiteButton.visible = show;
        this.websiteButton.active = show;
        if (show) {
            int detailX = this.getListPaneWidth() + 14;
            int detailW = Math.max(80, this.width - detailX - 14);
            int btnW = Math.min(130, detailW);
            int btnY = this.getModsBodyTop() + 10 + DETAIL_ICON_SIZE + 16;
            if (GlassBootstrap.getModError(selected.meta.modId()) != null) {
                btnY += 12;
            }
            this.websiteButton.setPosition(detailX, btnY);
            this.websiteButton.setWidth(btnW);
        }
    }

    private void openSelectedWebsite() {
        ModEntry selected = this.getSelectedMod();
        if (selected == null) {
            return;
        }
        String raw = selected.meta.modWebsite().trim();
        if (raw.isEmpty()) {
            return;
        }
        String normalized = raw.contains("://") ? raw : ("https://" + raw);
        try {
            ConfirmLinkScreen.confirmLinkNow(this, URI.create(normalized));
        } catch (IllegalArgumentException e) {
            LOGGER.warn("Invalid mod website URI '{}' for mod '{}'", raw, selected.meta.modId(), e);
        }
    }

    private @Nullable ModEntry getSelectedMod() {
        if (this.selectedModId == null) {
            return null;
        }
        for (ModEntry entry : this.filteredMods) {
            if (this.selectedModId.equals(entry.meta.modId())) {
                return entry;
            }
        }
        return null;
    }

    private int getModsBodyTop() {
        return HEADER_HEIGHT + TOOLBAR_HEIGHT;
    }

    private int getListPaneWidth() {
        return Mth.clamp((int) (this.width * 0.42F), 168, 250);
    }

    private int getListContentHeight() {
        int count = this.filteredMods.size();
        if (count == 0) {
            return 0;
        }
        return 8 + count * LIST_ROW_HEIGHT + (count - 1) * LIST_ROW_GAP + 8;
    }

    private int getMaxListScroll() {
        int viewportH = Math.max(1, this.height - this.getModsBodyTop() - FOOTER_HEIGHT);
        return Math.max(0, this.getListContentHeight() - viewportH);
    }

    private int getListThumbHeight(int trackHeight) {
        int viewportH = Math.max(1, this.height - this.getModsBodyTop() - FOOTER_HEIGHT);
        int contentH = Math.max(viewportH, this.getListContentHeight());
        return Mth.clamp((int) ((float) viewportH * trackHeight / contentH), 18, trackHeight);
    }

    private void updateListScrollFromMouse(int mouseY) {
        int maxScroll = this.getMaxListScroll();
        if (maxScroll <= 0) {
            this.listScroll = 0;
            return;
        }
        int bodyTop = this.getModsBodyTop();
        int trackTop = bodyTop + 4;
        int trackH = Math.max(1, this.height - bodyTop - FOOTER_HEIGHT - 8);
        int thumbH = this.getListThumbHeight(trackH);
        int thumbRange = Math.max(1, trackH - thumbH);
        int targetTop = Mth.clamp(mouseY - this.listScrollbarGrabOffset - trackTop, 0, thumbRange);
        this.listScroll = Mth.clamp(Math.round((float) targetTop / thumbRange * maxScroll), 0, maxScroll);
    }

    private int getMaxDetailScroll() {
        ModEntry selected = this.getSelectedMod();
        if (selected == null) {
            return 0;
        }
        int descTop = this.getDescriptionTopY(selected);
        int descViewportH = Math.max(1, (this.height - FOOTER_HEIGHT - 10) - descTop);
        int descWidth = Math.max(60, this.width - (this.getListPaneWidth() + 14) - 18);
        List<FormattedCharSequence> lines = this.getDescriptionLines(selected, descWidth);
        int contentH = lines.size() * 11 + 6;
        return Math.max(0, contentH - descViewportH);
    }

    private int getDescriptionTopY(ModEntry selected) {
        int y = this.getModsBodyTop() + 10 + DETAIL_ICON_SIZE + 16;
        if (GlassBootstrap.getModError(selected.meta.modId()) != null) {
            y += 12;
        }
        if (!selected.meta.modWebsite().isBlank()) {
            y += 26;
        }
        return y + 8;
    }

    private List<FormattedCharSequence> getDescriptionLines(ModEntry selected, int maxWidth) {
        String desc = selected.meta.modDescription();
        if (desc == null || desc.isBlank()) {
            return this.font.split(GlassAPI.translatable("screen.glass_settings.mods.no_description"), maxWidth);
        }
        return this.font.split(Component.literal(desc), maxWidth);
    }

    private void clampScrolls() {
        this.listScroll = Mth.clamp(this.listScroll, 0, this.getMaxListScroll());
        this.detailScroll = Mth.clamp(this.detailScroll, 0, this.getMaxDetailScroll());
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
        this.modRowHitboxes.clear();

        if (this.draggingListScrollbar) {
            this.updateListScrollFromMouse(mouseY);
        }
        this.clampScrolls();

        int contentBottom = this.height - FOOTER_HEIGHT;

        fillRect(graphics, 0, 0, this.width, this.height, 0xCC101218);

        if (this.activeTab == Tab.MODS) {
            this.renderModsTab(graphics, mouseX, mouseY, contentBottom);
        } else {
            this.renderSettingsTab(graphics, contentBottom);
        }

        fillRect(graphics, 0, 0, this.width, HEADER_HEIGHT, 0xFF141720);
        fillRect(graphics, 0, contentBottom, this.width, FOOTER_HEIGHT, 0xFF141720);
        fillRect(graphics, 0, HEADER_HEIGHT - 1, this.width, 1, 0xFF3E4455);
        fillRect(graphics, 0, contentBottom, this.width, 1, 0xFF3E4455);

        Button activeTabBtn = (this.activeTab == Tab.MODS) ? this.modsTabButton : this.settingsTabButton;
        if (activeTabBtn != null) {
            fillRect(graphics, activeTabBtn.getX(), HEADER_HEIGHT - 3, activeTabBtn.getWidth(), 2, 0xFF38BDF8);
        }

        super.extractRenderState(graphics, mouseX, mouseY, a);

        if (this.hasPendingChanges && this.activeTab == Tab.MODS && this.reloadButton != null && this.reloadButton.visible) {
            drawBorder(
                    graphics,
                    this.reloadButton.getX() - 1,
                    this.reloadButton.getY() - 1,
                    this.reloadButton.getWidth() + 2,
                    this.reloadButton.getHeight() + 2,
                    0xFFF59E0B
            );
        }

        if (this.restartRequired && this.activeTab == Tab.MODS) {
            String notice = GlassAPI.translatable("screen.glass_settings.mods.restart_required").getString();
            int maxW = Math.max(20, (this.width / 2 - 75) - 16);
            graphics.text(this.font, this.trimWithEllipsis(notice, maxW), 8, this.height - 21, 0xFFF59E0B);
        }
    }

    private void renderModsTab(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int contentBottom) {
        int bodyTop = this.getModsBodyTop();
        int listPaneW = this.getListPaneWidth();
        int bodyH = Math.max(1, contentBottom - bodyTop);

        fillRect(graphics, 0, HEADER_HEIGHT, this.width, TOOLBAR_HEIGHT, 0xEE181C26);
        fillRect(graphics, 0, bodyTop - 1, this.width, 1, 0xFF3E4455);

        fillRect(graphics, 0, bodyTop, listPaneW, bodyH, 0xDD1A1D26);
        fillRect(graphics, listPaneW, bodyTop, 1, bodyH, 0xFF3E4455);

        int maxListScroll = this.getMaxListScroll();
        int rowX = 8;
        int rowW = maxListScroll > 0 ? (listPaneW - 20) : (listPaneW - 16);

        String enabledLabel = GlassAPI.translatable("screen.glass_settings.mods.enabled").getString();
        String disabledLabel = GlassAPI.translatable("screen.glass_settings.mods.disabled").getString();
        String coreLabel = GlassAPI.translatable("screen.glass_settings.mods.core").getString();

        graphics.enableScissor(0, bodyTop, listPaneW, contentBottom);
        if (this.filteredMods.isEmpty()) {
            String emptyKey = this.allMods.isEmpty()
                    ? "screen.glass_settings.mods.empty"
                    : "screen.glass_settings.mods.no_matches";
            String empty = GlassAPI.translatable(emptyKey).getString();
            this.drawCenteredTrimmed(graphics, empty, 8, bodyTop + 16, listPaneW - 16, 14, 0xFF94A3B8);
        } else {
            int y = bodyTop + 8 - this.listScroll;
            for (int i = 0; i < this.filteredMods.size(); i++) {
                ModEntry entry = this.filteredMods.get(i);
                if (y + LIST_ROW_HEIGHT > bodyTop && y < contentBottom) {
                    boolean locked = GlassModConfig.isAlwaysEnabled(entry.modClass, entry.meta.modId());
                    boolean enabled = locked || GlassModConfig.isEnabled(entry.modClass, entry.meta.modId());
                    boolean selected = entry.meta.modId().equals(this.selectedModId);

                    int toggleX = rowX + rowW - TOGGLE_BTN_WIDTH - 5;
                    int toggleY = y + (LIST_ROW_HEIGHT - TOGGLE_BTN_HEIGHT) / 2;

                    boolean pointerInList = !this.draggingListScrollbar
                            && mouseY >= bodyTop && mouseY < contentBottom;
                    boolean toggleHovered = !locked && pointerInList
                            && isInside(mouseX, mouseY, toggleX, toggleY, TOGGLE_BTN_WIDTH, TOGGLE_BTN_HEIGHT);
                    boolean rowHovered = pointerInList && !toggleHovered
                            && isInside(mouseX, mouseY, rowX, y, rowW, LIST_ROW_HEIGHT);

                    int bg;
                    if (selected) {
                        bg = enabled ? 0xFF1E3A5F : 0xFF2B2430;
                    } else if (rowHovered) {
                        bg = enabled ? 0xFF31394A : 0xFF2B2830;
                    } else {
                        bg = enabled ? 0xFF232834 : 0xFF1B1D24;
                    }
                    int border = selected ? 0xFF38BDF8 : (rowHovered ? 0xFF64748B : 0xFF334155);
                    fillRect(graphics, rowX, y, rowW, LIST_ROW_HEIGHT, bg);
                    drawBorder(graphics, rowX, y, rowW, LIST_ROW_HEIGHT, border);

                    int iconX = rowX + 5;
                    int iconY = y + (LIST_ROW_HEIGHT - LIST_ICON_SIZE) / 2;
                    this.drawModIcon(graphics, entry, iconX, iconY, LIST_ICON_SIZE);
                    if (!enabled) {
                        fillRect(graphics, iconX, iconY, LIST_ICON_SIZE, LIST_ICON_SIZE, 0x77000000);
                    }

                    int textX = iconX + LIST_ICON_SIZE + 6;
                    int textMaxW = Math.max(20, toggleX - textX - 5);
                    String name = this.trimWithEllipsis(entry.displayName(), textMaxW);
                    String version = this.trimWithEllipsis("v" + entry.meta.modVersion(), textMaxW);

                    graphics.text(this.font, name, textX, y + 6, enabled ? 0xFFFFFFFF : 0xFF94A3B8);
                    graphics.text(this.font, version, textX, y + 19, enabled ? 0xFF94A3B8 : 0xFF64748B);

                    int toggleBg;
                    int toggleBorder;
                    int toggleTextColor;
                    String toggleText;

                    if (locked) {
                        toggleBg = 0xFF1E293B;
                        toggleBorder = 0xFF475569;
                        toggleTextColor = 0xFF93C5FD;
                        toggleText = coreLabel;
                    } else if (enabled) {
                        toggleBg = toggleHovered ? 0xFF166534 : 0xFF14532D;
                        toggleBorder = toggleHovered ? 0xFF86EFAC : 0xFF22C55E;
                        toggleTextColor = 0xFFDCFCE7;
                        toggleText = enabledLabel;
                    } else {
                        toggleBg = toggleHovered ? 0xFF991B1B : 0xFF7F1D1D;
                        toggleBorder = toggleHovered ? 0xFFFCA5A5 : 0xFFEF4444;
                        toggleTextColor = 0xFFFEE2E2;
                        toggleText = disabledLabel;
                    }

                    fillRect(graphics, toggleX, toggleY, TOGGLE_BTN_WIDTH, TOGGLE_BTN_HEIGHT, toggleBg);
                    drawBorder(graphics, toggleX, toggleY, TOGGLE_BTN_WIDTH, TOGGLE_BTN_HEIGHT, toggleBorder);
                    this.drawCenteredTrimmed(
                            graphics,
                            toggleText,
                            toggleX + 2,
                            toggleY,
                            TOGGLE_BTN_WIDTH - 4,
                            TOGGLE_BTN_HEIGHT,
                            toggleTextColor
                    );

                    this.modRowHitboxes.add(new ListRowHitbox(
                            rowX, y, rowW, LIST_ROW_HEIGHT,
                            toggleX, toggleY, TOGGLE_BTN_WIDTH, TOGGLE_BTN_HEIGHT,
                            entry.meta.modId(),
                            locked
                    ));
                }
                y += LIST_ROW_HEIGHT + LIST_ROW_GAP;
            }
        }
        graphics.disableScissor();

        if (maxListScroll > 0) {
            int trackX = listPaneW - 8;
            int trackTop = bodyTop + 4;
            int trackH = Math.max(1, bodyH - 8);
            int thumbH = this.getListThumbHeight(trackH);
            int thumbRange = Math.max(1, trackH - thumbH);
            int thumbY = trackTop + Math.round((float) this.listScroll / maxListScroll * thumbRange);

            boolean thumbHovered = this.draggingListScrollbar
                    || isInside(mouseX, mouseY, trackX - 2, thumbY, SCROLLBAR_WIDTH + 4, thumbH);
            fillRect(graphics, trackX, trackTop, SCROLLBAR_WIDTH, trackH, 0xFF11131A);
            fillRect(graphics, trackX, thumbY, SCROLLBAR_WIDTH, thumbH, thumbHovered ? 0xFF94A3B8 : 0xFF475569);
        }

        ModEntry selected = this.getSelectedMod();
        int detailX = listPaneW + 14;
        int detailW = Math.max(60, this.width - detailX - 14);

        if (selected == null) {
            String none = GlassAPI.translatable("screen.glass_settings.mods.none_selected").getString();
            this.drawCenteredTrimmed(graphics, none, detailX, bodyTop + 24, detailW, 14, 0xFF94A3B8);
            return;
        }

        boolean selectedLocked = GlassModConfig.isAlwaysEnabled(selected.modClass, selected.meta.modId());
        boolean selectedEnabled = selectedLocked || GlassModConfig.isEnabled(selected.modClass, selected.meta.modId());
        String modError = GlassBootstrap.getModError(selected.meta.modId());
        int topY = bodyTop + 10;
        this.drawModIcon(graphics, selected, detailX, topY, DETAIL_ICON_SIZE);

        int infoX = detailX + DETAIL_ICON_SIZE + 10;
        int infoW = Math.max(20, this.width - infoX - 14);

        String titleLine = this.trimWithEllipsis(selected.displayName(), infoW);
        String versionLine = this.trimWithEllipsis(
                GlassAPI.translatable("screen.glass_settings.mods.version", selected.meta.modVersion()).getString(),
                infoW
        );
        String idLine = this.trimWithEllipsis(
                GlassAPI.translatable("screen.glass_settings.mods.id", selected.meta.modId()).getString(),
                infoW
        );
        String statusValue = selectedLocked
                ? GlassAPI.translatable("screen.glass_settings.mods.always_enabled").getString()
                : (selectedEnabled ? enabledLabel : disabledLabel);
        String statusLine = this.trimWithEllipsis(
                GlassAPI.translatable("screen.glass_settings.mods.status", statusValue).getString(),
                infoW
        );

        graphics.text(this.font, titleLine, infoX, topY, 0xFFFFFFFF);
        graphics.text(this.font, versionLine, infoX, topY + 12, 0xFFCBD5E1);
        graphics.text(this.font, idLine, infoX, topY + 24, 0xFF94A3B8);
        graphics.text(this.font, statusLine, infoX, topY + 36, selectedEnabled ? 0xFF4ADE80 : 0xFFF87171);

        if (modError != null) {
            graphics.text(this.font, this.trimWithEllipsis(modError, detailW), detailX, topY + DETAIL_ICON_SIZE + 12, 0xFFF87171);
        }

        int descTop = this.getDescriptionTopY(selected);
        fillRect(graphics, detailX, descTop - 6, detailW, 1, 0xFF2D3342);

        int descBottom = contentBottom - 8;
        if (descBottom > descTop) {
            int maxDetailScroll = this.getMaxDetailScroll();
            int descTextW = maxDetailScroll > 0 ? Math.max(40, detailW - 10) : detailW;
            List<FormattedCharSequence> lines = this.getDescriptionLines(selected, descTextW);

            graphics.enableScissor(detailX, descTop, detailX + detailW, descBottom);
            int ly = descTop - this.detailScroll;
            for (FormattedCharSequence line : lines) {
                if (ly + 10 > descTop && ly < descBottom) {
                    graphics.text(this.font, line, detailX, ly, 0xFFE2E8F0);
                }
                ly += 11;
            }
            graphics.disableScissor();

            if (maxDetailScroll > 0) {
                int trackX = this.width - 10;
                int trackH = Math.max(1, descBottom - descTop);
                int totalH = Math.max(trackH, lines.size() * 11 + 6);
                int thumbH = Mth.clamp((int) ((float) trackH * trackH / totalH), 18, trackH);
                int thumbRange = Math.max(1, trackH - thumbH);
                int thumbY = descTop + Math.round((float) this.detailScroll / maxDetailScroll * thumbRange);
                fillRect(graphics, trackX, descTop, SCROLLBAR_WIDTH, trackH, 0xFF11131A);
                fillRect(graphics, trackX, thumbY, SCROLLBAR_WIDTH, thumbH, 0xFF475569);
            }
        }
    }

    private void renderSettingsTab(GuiGraphicsExtractor graphics, int contentBottom) {
        String hint = GlassAPI.translatable("screen.glass_settings.settings.enable_edit_button.desc").getString();
        this.drawCenteredTrimmed(graphics, hint, 16, HEADER_HEIGHT + 50, this.width - 32, 14, 0xFF94A3B8);
    }

    private void drawModIcon(GuiGraphicsExtractor graphics, ModEntry entry, int x, int y, int size) {
        Identifier iconTex = this.getOrLoadModIcon(entry);
        if (iconTex != null) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, iconTex, x, y, 0.0F, 0.0F, size, size, size, size);
            drawBorder(graphics, x, y, size, size, 0x5594A3B8);
        } else {
            fillRect(graphics, x, y, size, size, 0xFF1E293B);
            drawBorder(graphics, x, y, size, size, 0xFF475569);
            String initials = entry.displayName().trim();
            if (initials.length() > 2) {
                initials = initials.substring(0, 2).toUpperCase(Locale.ROOT);
            } else {
                initials = initials.toUpperCase(Locale.ROOT);
            }
            this.drawCenteredTrimmed(graphics, initials, x + 2, y, size - 4, size, 0xFF94A3B8);
        }
    }

    private @Nullable Identifier getOrLoadModIcon(ModEntry entry) {
        String rawPath = entry.meta.modIconPath();
        if (rawPath == null || rawPath.isBlank() || this.minecraft == null) {
            return null;
        }
        String normalized = normalizeJarPath(rawPath);
        if (normalized.isEmpty()) {
            return null;
        }

        String cacheKey = entry.meta.modId() + "|" + normalized;
        Optional<Identifier> cached = ICON_CACHE.get(cacheKey);
        if (cached != null) {
            return cached.orElse(null);
        }

        Identifier loaded = this.loadIconFromModJar(entry.modClass, entry.meta.modId(), normalized);
        ICON_CACHE.put(cacheKey, Optional.ofNullable(loaded));
        return loaded;
    }

    private @Nullable Identifier loadIconFromModJar(Class<?> modClass, String modId, String normalizedPath) {
        try (InputStream in = openModJarResource(modClass, normalizedPath)) {
            if (in == null) {
                return null;
            }
            NativeImage image = NativeImage.read(in);
            String cleaned = modId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "_");
            String safeModId = cleaned.isBlank() ? "mod" : cleaned;
            Identifier textureId = Identifier.fromNamespaceAndPath("glassapi", "mod_icon/" + safeModId);
            DynamicTexture texture = new DynamicTexture(() -> "glass_mod_icon_" + safeModId, image);
            this.minecraft.getTextureManager().register(textureId, texture);
            return textureId;
        } catch (Exception e) {
            LOGGER.warn("Failed to load mod icon '{}' for mod '{}'", normalizedPath, modId, e);
            return null;
        }
    }

    private static @Nullable InputStream openModJarResource(Class<?> modClass, String normalizedPath) {
        try {
            CodeSource codeSource = modClass.getProtectionDomain().getCodeSource();
            URL location = (codeSource != null) ? codeSource.getLocation() : null;
            if (location != null && "file".equalsIgnoreCase(location.getProtocol())) {
                Path codePath = Path.of(location.toURI());
                if (Files.isRegularFile(codePath)) {
                    JarFile jar = new JarFile(codePath.toFile());
                    JarEntry jarEntry = jar.getJarEntry(normalizedPath);
                    if (jarEntry != null && !jarEntry.isDirectory()) {
                        InputStream entryStream = jar.getInputStream(jarEntry);
                        return new JarClosingInputStream(entryStream, jar);
                    }
                    jar.close();
                } else if (Files.isDirectory(codePath)) {
                    Path direct = codePath.resolve(normalizedPath);
                    if (Files.isRegularFile(direct)) {
                        return Files.newInputStream(direct);
                    }
                }
            }
        } catch (Exception ignored) {}

        InputStream stream = modClass.getResourceAsStream("/" + normalizedPath);
        if (stream != null) {
            return stream;
        }
        ClassLoader cl = modClass.getClassLoader();
        return (cl != null) ? cl.getResourceAsStream(normalizedPath) : null;
    }

    private static String normalizeJarPath(String path) {
        String normalized = path.trim().replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    @Override
    public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }

        if (this.activeTab != Tab.MODS) {
            return false;
        }

        int mx = (int) event.x();
        int my = (int) event.y();
        int bodyTop = this.getModsBodyTop();
        int listPaneW = this.getListPaneWidth();
        int contentBottom = this.height - FOOTER_HEIGHT;

        if (this.searchBox != null) {
            this.searchBox.setFocused(false);
        }

        if (mx < listPaneW && my >= bodyTop && my < contentBottom) {
            int maxScroll = this.getMaxListScroll();
            if (maxScroll > 0 && mx >= listPaneW - 10) {
                int trackTop = bodyTop + 4;
                int trackH = Math.max(1, contentBottom - bodyTop - 8);
                int thumbH = this.getListThumbHeight(trackH);
                int thumbRange = Math.max(1, trackH - thumbH);
                int thumbY = trackTop + Math.round((float) this.listScroll / maxScroll * thumbRange);

                this.draggingListScrollbar = true;
                if (my >= thumbY && my <= thumbY + thumbH) {
                    this.listScrollbarGrabOffset = my - thumbY;
                } else {
                    this.listScrollbarGrabOffset = thumbH / 2;
                    this.updateListScrollFromMouse(my);
                }
                return true;
            }

            for (ListRowHitbox box : this.modRowHitboxes) {
                if (!box.locked && isInside(mx, my, box.toggleX, box.toggleY, box.toggleW, box.toggleH)) {
                    GlassModConfig.toggle(box.modId);
                    this.hasPendingChanges = true;
                    if (GlassRegister.hasRegisteredContent(box.modId)) {
                        this.restartRequired = true;
                    }
                    return true;
                }
                if (isInside(mx, my, box.x, box.y, box.w, box.h)) {
                    if (!box.modId.equals(this.selectedModId)) {
                        this.selectedModId = box.modId;
                        this.detailScroll = 0;
                        this.updateWebsiteButton();
                    }
                    return true;
                }
            }
        }

        return false;
    }

    @Override
    public boolean mouseReleased(final MouseButtonEvent event) {
        if (this.draggingListScrollbar) {
            this.draggingListScrollbar = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY) {
        if (this.activeTab != Tab.MODS) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (mouseY < this.getModsBodyTop() || mouseY >= this.height - FOOTER_HEIGHT) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        int delta = scrollY > 0 ? -1 : 1;
        if (mouseX < this.getListPaneWidth()) {
            this.listScroll = Mth.clamp(this.listScroll + delta * SCROLL_STEP_PX, 0, this.getMaxListScroll());
        } else {
            this.detailScroll = Mth.clamp(this.detailScroll + delta * SCROLL_STEP_PX, 0, this.getMaxDetailScroll());
        }
        return true;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
            if (this.editButtonSettingChanged && this.parent != null) {
                GlassMenus.refreshScreen(this.parent);
            }
        }
    }

    private String trimWithEllipsis(String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (this.font.width(text) <= maxWidth) return text;
        String ellipsis = "...";
        int ellipsisW = this.font.width(ellipsis);
        if (maxWidth <= ellipsisW) {
            return this.font.plainSubstrByWidth(text, maxWidth);
        }
        return this.font.plainSubstrByWidth(text, maxWidth - ellipsisW) + ellipsis;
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

    private enum Tab { MODS, SETTINGS }

    private record ModEntry(Class<?> modClass, GlassMod meta) {
        String displayName() {
            return (this.meta.modName() != null && !this.meta.modName().isBlank())
                    ? this.meta.modName()
                    : this.meta.modId();
        }

        boolean matches(String query) {
            return contains(this.meta.modName(), query)
                    || contains(this.meta.modId(), query)
                    || contains(this.meta.modVersion(), query)
                    || contains(this.meta.modDescription(), query);
        }

        private static boolean contains(@Nullable String value, String query) {
            return value != null && value.toLowerCase(Locale.ROOT).contains(query);
        }
    }

    private record ListRowHitbox(
            int x, int y, int w, int h,
            int toggleX, int toggleY, int toggleW, int toggleH,
            String modId,
            boolean locked
    ) {}

    private static final class JarClosingInputStream extends InputStream {
        private final InputStream delegate;
        private final JarFile jar;

        JarClosingInputStream(InputStream delegate, JarFile jar) {
            this.delegate = delegate;
            this.jar = jar;
        }

        @Override
        public int read() throws java.io.IOException {
            return this.delegate.read();
        }

        @Override
        public int read(byte[] b, int off, int len) throws java.io.IOException {
            return this.delegate.read(b, off, len);
        }

        @Override
        public void close() throws java.io.IOException {
            try {
                this.delegate.close();
            } finally {
                this.jar.close();
            }
        }
    }
}