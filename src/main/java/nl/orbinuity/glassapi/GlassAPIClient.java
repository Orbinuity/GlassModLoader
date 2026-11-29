package nl.orbinuity.glassapi;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;
import nl.orbinuity.glass.Glass;
import nl.orbinuity.glass.GlassBootstrap;
import nl.orbinuity.glass.gui.GlassMenus;
import nl.orbinuity.glassapi.gui.GlassSettingsScreen;

final class GlassAPIClient {
    private GlassAPIClient() {}

    static void init() {
        GlassAPIConfig.load();
        registerVanillaButtonIcons();

        GlassMenus.setEditable(GlassSettingsScreen.class, false);

        GlassMenus.registerLayoutHook(TitleScreen.class, layout -> {
            Button modButton = Button.builder(
                            GlassAPI.translatable("menu.glass_settings_button_text"),
                            btn -> layout.minecraft.gui.setScreen(new GlassSettingsScreen(layout.screen))
                    )
                    .bounds(0, 0, 200, 20)
                    .build();
            layout.addMainRow(modButton);
            layout.registerModPaletteWidget("button", modButton);
            layout.setWidgetIcon("button", Identifier.fromNamespaceAndPath(GlassAPI.MODID, "icon/glass_settings"));

            int enabledCount = GlassBootstrap.enabledGlassMods.size();
            int totalCount = GlassBootstrap.glassMods.size();
            String countText = (enabledCount == totalCount)
                    ? String.valueOf(enabledCount)
                    : (enabledCount + "/" + totalCount);

            StringWidget cornerText = new StringWidget(
                    GlassAPI.translatable("menu.version_text", Glass.VERSION, countText, enabledCount == 1 ? "Mod" : "Mods"),
                    layout.minecraft.font
            );
            cornerText.setPosition(2, layout.screen.height - 22);
            layout.addPinnedWidget("version_text", cornerText);
        });

        GlassMenus.registerLayoutHook(PauseScreen.class, layout -> {
            Button modButton = Button.builder(
                            GlassAPI.translatable("menu.glass_settings_button_text"),
                            btn -> layout.minecraft.gui.setScreen(new GlassSettingsScreen(layout.screen))
                    )
                    .bounds(0, 0, 200, 20)
                    .build();
            layout.addMainRow(modButton);
            layout.registerModPaletteWidget("button", modButton);
            layout.setWidgetIcon("button", Identifier.fromNamespaceAndPath(GlassAPI.MODID, "icon/glass_settings"));
        });
    }

    private static void registerVanillaButtonIcons() {
        Identifier noIcon = Identifier.fromNamespaceAndPath("glassapi", "icon/no_icon");

        GlassMenus.setWidgetIcon("menu.singleplayer", noIcon);
        GlassMenus.setWidgetIcon("menu.multiplayer", Identifier.withDefaultNamespace("icon/ping_5"), 10, 8);
        GlassMenus.setWidgetIcon("menu.online", Identifier.withDefaultNamespace("icon/invite"), 14, 14);
        GlassMenus.setWidgetIcon("menu.options", noIcon);
        GlassMenus.setWidgetIcon("menu.quit", noIcon);
        GlassMenus.setWidgetIcon("menu.playdemo", noIcon);
        GlassMenus.setWidgetIcon("menu.resetdemo", noIcon);
        GlassMenus.setWidgetIcon("title.credits", Identifier.withDefaultNamespace("icon/info"), 15, 15);
        GlassMenus.setWidgetIcon("menu.returnToGame", noIcon);
        GlassMenus.setWidgetIcon("gui.advancements", noIcon);
        GlassMenus.setWidgetIcon("gui.stats", Identifier.withDefaultNamespace("statistics/item_used"), 16, 16);
        GlassMenus.setWidgetIcon("menu.feedback", Identifier.withDefaultNamespace("icon/news"), 14, 14);
        GlassMenus.setWidgetIcon("menu.shareToLan", noIcon);
        GlassMenus.setWidgetIcon("menu.returnToMenu", noIcon);
        GlassMenus.setWidgetIcon("menu.disconnect", noIcon);
        GlassMenus.setWidgetIcon("menu.server_links", Identifier.withDefaultNamespace("icon/link"), 15, 15);
        GlassMenus.setWidgetIcon("options.online", Identifier.withDefaultNamespace("icon/ping_5"), 10, 8);
        GlassMenus.setWidgetIcon("options.skinCustomisation", noIcon);
        GlassMenus.setWidgetIcon("options.sounds", Identifier.withDefaultNamespace("icon/music_notes"), 16, 16);
        GlassMenus.setWidgetIcon("options.video", Identifier.withDefaultNamespace("icon/video_link"), 15, 15);
        GlassMenus.setWidgetIcon("options.controls", noIcon);
        GlassMenus.setWidgetIcon("options.chat", Identifier.withDefaultNamespace("icon/chat_modified"), 9, 9);
        GlassMenus.setWidgetIcon("options.resourcepack", noIcon);
        GlassMenus.setWidgetIcon("options.telemetry", Identifier.withDefaultNamespace("icon/info"), 15, 15);
        GlassMenus.setWidgetIcon("options.credits_and_attribution", Identifier.withDefaultNamespace("icon/info"), 15, 15);
        GlassMenus.setWidgetIcon("options.language", Identifier.withDefaultNamespace("icon/language"), 15, 15);
        GlassMenus.setWidgetIcon("options.accessibility", Identifier.withDefaultNamespace("icon/accessibility"), 15, 15);
        GlassMenus.setWidgetIcon("selectWorld.select", noIcon);
        GlassMenus.setWidgetIcon("selectWorld.create", Identifier.withDefaultNamespace("pending_invite/accept"), 15, 15);
        GlassMenus.setWidgetIcon("selectWorld.edit", noIcon);
        GlassMenus.setWidgetIcon("selectWorld.delete", Identifier.withDefaultNamespace("pending_invite/reject"), 15, 15);
        GlassMenus.setWidgetIcon("selectWorld.recreate", noIcon);
        GlassMenus.setWidgetIcon("selectServer.select", Identifier.withDefaultNamespace("icon/ping_5"), 10, 8);
        GlassMenus.setWidgetIcon("selectServer.direct", Identifier.withDefaultNamespace("icon/link"), 15, 15);
        GlassMenus.setWidgetIcon("selectServer.add", Identifier.withDefaultNamespace("pending_invite/accept"), 15, 15);
        GlassMenus.setWidgetIcon("selectServer.edit", noIcon);
        GlassMenus.setWidgetIcon("selectServer.delete", Identifier.withDefaultNamespace("pending_invite/reject"), 15, 15);
        GlassMenus.setWidgetIcon("selectServer.refresh", noIcon);
        GlassMenus.setWidgetIcon("gui.done", Identifier.withDefaultNamespace("container/beacon/confirm"), 16, 16);
        GlassMenus.setWidgetIcon("gui.back", noIcon);
        GlassMenus.setWidgetIcon("gui.cancel", Identifier.withDefaultNamespace("container/beacon/cancel"), 16, 16);
        GlassMenus.setWidgetIcon("gui.yes", Identifier.withDefaultNamespace("container/beacon/confirm"), 16, 16);
        GlassMenus.setWidgetIcon("gui.no", Identifier.withDefaultNamespace("container/beacon/cancel"), 16, 16);
        GlassMenus.setWidgetIcon("gui.toTitle", noIcon);
    }
}