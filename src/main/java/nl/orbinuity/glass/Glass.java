package nl.orbinuity.glass;

import java.io.File;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Glass {
    public static final Logger LOGGER = LoggerFactory.getLogger("Glass");
    public static final String VERSION = "104.1.0";

    public static void loadMods() {
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            registry.unfreeze();
        }

        try {
            GlassBootstrap.enabledGlassMods.forEach((modClass, meta) -> {
                try {
                    Object instance = modClass.getDeclaredConstructor().newInstance();
                    if (instance instanceof GlassModInitializer initializer) {
                        initializer.onInitialize();
                        if (GlassEnvironment.isClient()) {
                            initializer.onInitializeClient();
                        } else {
                            initializer.onInitializeServer();
                        }
                    } else if (instance instanceof Runnable runnable) {
                        runnable.run();
                    }
                } catch (Throwable t) {
                    Glass.LOGGER.error("Failed to initialize mod '{}' ({})", meta.modId(), modClass.getName(), t);
                    GlassBootstrap.recordModError(meta.modId(), "Init failed: " + t.getClass().getSimpleName());
                }
            });
        } finally {
            for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
                registry.freeze();
            }
        }
    }

    public static void reloadMinecraft() {
        reloadMinecraft(DataUpload.getModsDir());
    }

    public static void reloadMinecraft(File jarFolder) {
        if (GlassEnvironment.isClient()) {
            GlassClientBridge.reloadMinecraft(jarFolder);
        }
    }

    public static void reloadClientOnly() {
        reloadClientOnly(DataUpload.getModsDir());
    }

    public static void reloadClientOnly(File jarFolder) {
        if (GlassEnvironment.isClient()) {
            GlassClientBridge.reloadClientOnly(jarFolder);
        }
    }

    public static void reloadServer(MinecraftServer server, Runnable onComplete) {
        reloadServer(server, DataUpload.getModsDir(), onComplete);
    }

    public static void reloadServer(MinecraftServer server, File jarFolder, Runnable onComplete) {
        if (server == null) {
            if (onComplete != null) onComplete.run();
            return;
        }

        server.execute(() -> {
            PackRepository repo = server.getPackRepository();
            GlassBootstrap.attachJarSource(repo, PackType.SERVER_DATA, jarFolder);
            repo.reload();
            GlassBootstrap.orderGlassPacksAboveVanilla(repo);
            server.reloadResources(repo.getSelectedIds())
                    .thenRun(() -> {
                        if (onComplete != null) {
                            onComplete.run();
                        }
                    })
                    .exceptionally(throwable -> {
                        Glass.LOGGER.error("Failed to reload server", throwable);
                        return null;
                    });
        });
    }

    public static void loadModClientResources() {
        if (GlassEnvironment.isClient()) {
            GlassBootstrap.loadWithJarPacks(DataUpload.getModsDir(), null);
        }
    }
}