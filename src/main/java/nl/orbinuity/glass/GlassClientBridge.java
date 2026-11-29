package nl.orbinuity.glass;

import java.io.File;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.item.CreativeModeTabs;
import nl.orbinuity.glass.gui.GlassMenus;
import org.jspecify.annotations.Nullable;

final class GlassClientBridge {
    private static final AtomicBoolean CLIENT_RELOAD_IN_PROGRESS = new AtomicBoolean(false);

    private GlassClientBridge() {}

    static @Nullable Path getClientGameDir() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.gameDirectory != null) {
                return mc.gameDirectory.toPath();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    static void clearMenuRegistrations() {
        GlassMenus.clearModRegistrations();
    }

    static void refreshAllScreens() {
        GlassMenus.refreshScreens(Screen.class);
    }

    static void reloadMinecraft(File jarFolder) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }

        MinecraftServer singleplayerServer = mc.getSingleplayerServer();
        if (singleplayerServer != null) {
            Glass.reloadServer(singleplayerServer, jarFolder, () -> reloadClientOnly(mc, jarFolder));
        } else {
            if (mc.getConnection() != null && mc.player != null && mc.player.canUseGameMasterBlocks()) {
                mc.getConnection().sendCommand("reload");
            }
            reloadClientOnly(mc, jarFolder);
        }
    }

    static void reloadClientOnly(File jarFolder) {
        reloadClientOnly(Minecraft.getInstance(), jarFolder);
    }

    static void reloadClientOnly(@Nullable Minecraft mc, File jarFolder) {
        if (mc == null || mc.getResourcePackRepository() == null || mc.getResourceManager() == null) {
            return;
        }
        if (!CLIENT_RELOAD_IN_PROGRESS.compareAndSet(false, true)) {
            return;
        }

        mc.execute(() -> {
            try {
                PackRepository clientRepo = mc.getResourcePackRepository();
                GlassBootstrap.attachJarSource(clientRepo, PackType.CLIENT_RESOURCES, jarFolder);
                clientRepo.reload();
                GlassBootstrap.orderGlassPacksAboveVanilla(clientRepo);

                mc.reloadResourcePacks()
                        .whenComplete((_, throwable) -> {
                            CLIENT_RELOAD_IN_PROGRESS.set(false);
                            if (throwable != null) {
                                Glass.LOGGER.error("Failed to reload client", throwable);
                                return;
                            }
                            mc.execute(() -> {
                                if (mc.level != null && mc.player != null) {
                                    boolean hasPermissions = mc.player.canUseGameMasterBlocks() && mc.options.operatorItemsTab().get();
                                    CreativeModeTabs.forceRebuildTabContents(
                                            mc.level.enabledFeatures(),
                                            hasPermissions,
                                            mc.level.registryAccess()
                                    );
                                }
                                GlassMenus.refreshScreens(Screen.class);
                            });
                        });
            } catch (Throwable t) {
                CLIENT_RELOAD_IN_PROGRESS.set(false);
                Glass.LOGGER.error("Failed to reload client", t);
            }
        });
    }

    static void setMenuRefreshSuppressed(boolean suppress) {
        GlassMenus.setSuppressRefresh(suppress);
    }
}