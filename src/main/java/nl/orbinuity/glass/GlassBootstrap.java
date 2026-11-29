package nl.orbinuity.glass;

import com.google.gson.Gson;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import nl.orbinuity.glass.event.GlassEvent;
import nl.orbinuity.glass.network.GlassNetworking;
import nl.orbinuity.glass.registry.GlassCreativeTabs;
import org.jspecify.annotations.Nullable;

public class GlassBootstrap {
    private static final Gson GSON = new Gson();
    private static final Map<PackRepository, Set<File>> ATTACHED_JAR_FOLDERS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final String GLASS_PACK_PREFIX = "glass_";
    private static final List<String> SKIPPED_JAR_PREFIXES = List.of(
            "META-INF/",
            "net/minecraft/",
            "com/mojang/",
            "org/apache/",
            "com/google/",
            "io/netty/",
            "it/unimi/",
            "org/slf4j/",
            "org/lwjgl/",
            "org/joml/"
    );

    private static @Nullable URLClassLoader activeModClassLoader = null;
    private static final Map<String, String> MOD_ERRORS = new ConcurrentHashMap<>();

    public static Map<Class<?>, GlassMod> glassMods = Map.of();
    public static Map<Class<?>, GlassMod> enabledGlassMods = Map.of();

    public static @Nullable String getModError(String modId) {
        return MOD_ERRORS.get(modId);
    }

    static void recordModError(String modId, String message) {
        MOD_ERRORS.put(modId, message);
    }

    public static void bootstrap() {
        Glass.LOGGER.info("Starting Glass ({})...", GlassEnvironment.getSide());
        GlassModConfig.load();
        MOD_ERRORS.clear();

        if (GlassEnvironment.isClient()) {
            GlassClientBridge.setMenuRefreshSuppressed(true);
            GlassClientBridge.clearMenuRegistrations();
        }
        GlassEvent.clearAll();
        GlassCreativeTabs.clear();
        GlassNetworking.clearHandlers();

        try {
            Map<Class<?>, GlassMod> discovered = findAnnotationClasses("nl.orbinuity.glassapi", DataUpload.getModsDir(), GlassMod.class);

            Map<String, Class<?>> seenIds = new LinkedHashMap<>();
            Map<Class<?>, GlassMod> deduplicated = new LinkedHashMap<>();
            for (Map.Entry<Class<?>, GlassMod> entry : discovered.entrySet()) {
                Class<?> clazz = entry.getKey();
                GlassMod mod = entry.getValue();
                if (GlassModConfig.isCoreModClass(clazz)) {
                    GlassModConfig.registerAlwaysEnabled(mod.modId());
                }
                if (seenIds.containsKey(mod.modId())) {
                    String msg = "Duplicate modId '" + mod.modId() + "' (skipping " + clazz.getName() + ")";
                    Glass.LOGGER.error(msg);
                    MOD_ERRORS.put(mod.modId(), msg);
                    continue;
                }
                seenIds.put(mod.modId(), clazz);
                deduplicated.put(clazz, mod);
            }
            glassMods = deduplicated;

            Map<String, Class<?>> candidateById = new LinkedHashMap<>();
            for (Map.Entry<Class<?>, GlassMod> entry : glassMods.entrySet()) {
                if (GlassModConfig.isEnabled(entry.getKey(), entry.getValue().modId())) {
                    candidateById.put(entry.getValue().modId(), entry.getKey());
                }
            }

            // Iteratively drop mods with missing or disabled required dependencies
            boolean removedAny;
            do {
                removedAny = false;
                for (String modId : new ArrayList<>(candidateById.keySet())) {
                    GlassMod meta = glassMods.get(candidateById.get(modId));
                    for (String dep : meta.depends()) {
                        if (!dep.isBlank() && !candidateById.containsKey(dep)) {
                            String msg = "Missing required dependency: " + dep;
                            Glass.LOGGER.error("Cannot load mod '{}': {}", modId, msg);
                            MOD_ERRORS.put(modId, msg);
                            candidateById.remove(modId);
                            removedAny = true;
                            break;
                        }
                    }
                }
            } while (removedAny);

            enabledGlassMods = sortByDependencies(candidateById, glassMods);

            Glass.LOGGER.info("Found mods:");
            glassMods.forEach((clazz, meta) -> {
                String status = enabledGlassMods.containsKey(clazz)
                        ? ""
                        : (MOD_ERRORS.containsKey(meta.modId()) ? " (Error: " + MOD_ERRORS.get(meta.modId()) + ")" : " (Disabled)");
                Glass.LOGGER.info("- {}:{}{}", meta.modId(), meta.modVersion(), status);
            });

            Glass.loadMods();
            Glass.LOGGER.info("Loaded {} / {} mods", enabledGlassMods.size(), glassMods.size());
        } finally {
            if (GlassEnvironment.isClient()) {
                GlassClientBridge.setMenuRefreshSuppressed(false);
            }
        }

        if (GlassEnvironment.isClient()) {
            Glass.loadModClientResources();
            Glass.LOGGER.info("Loaded Mod Assets & Data");
            GlassClientBridge.refreshAllScreens();
        }
    }

    private static Map<Class<?>, GlassMod> sortByDependencies(Map<String, Class<?>> candidates, Map<Class<?>, GlassMod> allMods) {
        Map<String, Set<String>> dependents = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new LinkedHashMap<>();

        for (String id : candidates.keySet()) {
            dependents.put(id, new LinkedHashSet<>());
            inDegree.put(id, 0);
        }

        for (Map.Entry<String, Class<?>> entry : candidates.entrySet()) {
            String id = entry.getKey();
            GlassMod meta = allMods.get(entry.getValue());

            Set<String> predecessors = new LinkedHashSet<>();
            Collections.addAll(predecessors, meta.depends());
            Collections.addAll(predecessors, meta.loadAfter());

            for (String pred : predecessors) {
                if (!pred.isBlank() && !pred.equals(id) && candidates.containsKey(pred)) {
                    if (dependents.get(pred).add(id)) {
                        inDegree.merge(id, 1, Integer::sum);
                    }
                }
            }
        }

        Deque<String> queue = new ArrayDeque<>();
        for (Map.Entry<String, Integer> e : inDegree.entrySet()) {
            if (e.getValue() == 0) {
                queue.add(e.getKey());
            }
        }

        Map<Class<?>, GlassMod> ordered = new LinkedHashMap<>();
        while (!queue.isEmpty()) {
            String id = queue.poll();
            Class<?> clazz = candidates.get(id);
            ordered.put(clazz, allMods.get(clazz));

            for (String next : dependents.get(id)) {
                int remaining = inDegree.merge(next, -1, Integer::sum);
                if (remaining == 0) {
                    queue.add(next);
                }
            }
        }

        if (ordered.size() < candidates.size()) {
            for (Map.Entry<String, Class<?>> entry : candidates.entrySet()) {
                if (!ordered.containsKey(entry.getValue())) {
                    Glass.LOGGER.warn("Circular dependency involving mod '{}'; loading in fallback order", entry.getKey());
                    ordered.put(entry.getValue(), allMods.get(entry.getValue()));
                }
            }
        }

        return ordered;
    }

    private static synchronized void closeActiveModClassLoader() {
        if (activeModClassLoader != null) {
            try {
                activeModClassLoader.close();
            } catch (IOException e) {
                Glass.LOGGER.warn("Failed to close previous mod URLClassLoader", e);
            }
            activeModClassLoader = null;
        }
    }

    public static <A extends Annotation> Map<Class<?>, A> findAnnotationClasses(String packageName, File jarFolder, Class<A> annotationClass) {
        Map<Class<?>, A> result = new LinkedHashMap<>();
        ClassLoader baseLoader = Thread.currentThread().getContextClassLoader();

        if (packageName != null && !packageName.isEmpty()) {
            String path = packageName.replace('.', '/');
            try {
                Enumeration<URL> resources = baseLoader.getResources(path);
                while (resources.hasMoreElements()) {
                    URL resource = resources.nextElement();

                    if ("file".equals(resource.getProtocol())) {
                        Path root = Paths.get(resource.toURI());
                        try (Stream<Path> walk = Files.walk(root)) {
                            for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                                String rel = root.relativize(p).toString();
                                if (rel.endsWith(".class") && !rel.contains("$") && !rel.equals("module-info.class")) {
                                    String className = packageName + "." + rel.replace(File.separatorChar, '.').substring(0, rel.length() - 6);
                                    tryLoadAnnotated(className, baseLoader, annotationClass, result);
                                }
                            }
                        }
                    } else if ("jar".equals(resource.getProtocol())) {
                        JarURLConnection conn = (JarURLConnection) resource.openConnection();
                        try (JarFile jar = conn.getJarFile()) {
                            Enumeration<JarEntry> entries = jar.entries();
                            while (entries.hasMoreElements()) {
                                String name = entries.nextElement().getName();
                                if (name.startsWith(path) && name.endsWith(".class") && !name.contains("$") && !name.equals("module-info.class")) {
                                    String className = name.replace('/', '.').substring(0, name.length() - 6);
                                    tryLoadAnnotated(className, baseLoader, annotationClass, result);
                                }
                            }
                        }
                    }
                }
            } catch (Exception e) {
                Glass.LOGGER.error("Failed to scan package path {}", packageName, e);
            }
        }

        closeActiveModClassLoader();

        if (jarFolder != null) {
            if (!jarFolder.exists()) {
                if (!jarFolder.mkdirs()) Glass.LOGGER.error("Failed to make mods dir!");
                return result;
            }

            if (jarFolder.isDirectory()) {
                File[] jars = jarFolder.listFiles((_, name) -> name.endsWith(".jar"));
                if (jars != null && jars.length > 0) {
                    try {
                        URL[] urls = new URL[jars.length];
                        for (int i = 0; i < jars.length; i++) {
                            urls[i] = jars[i].toURI().toURL();
                        }
                        URLClassLoader jarLoader = new URLClassLoader(urls, baseLoader);
                        activeModClassLoader = jarLoader;

                        for (File jarFile : jars) {
                            try (JarFile jar = new JarFile(jarFile)) {
                                List<String> manifestEntrypoints = readManifestEntrypoints(jar);
                                if (manifestEntrypoints != null) {
                                    for (String className : manifestEntrypoints) {
                                        tryLoadAnnotated(className, jarLoader, annotationClass, result);
                                    }
                                    continue;
                                }

                                Enumeration<JarEntry> entries = jar.entries();
                                while (entries.hasMoreElements()) {
                                    String name = entries.nextElement().getName();
                                    if (isScannableClassEntry(name)) {
                                        String className = name.replace('/', '.').substring(0, name.length() - 6);
                                        tryLoadAnnotated(className, jarLoader, annotationClass, result);
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        Glass.LOGGER.error("Failed to scan jar folder {}", jarFolder.getPath(), e);
                    }
                }
            }
        }

        return result;
    }

    private static boolean isScannableClassEntry(String name) {
        if (!name.endsWith(".class") || name.contains("$") || name.equals("module-info.class")) {
            return false;
        }
        for (String prefix : SKIPPED_JAR_PREFIXES) {
            if (name.startsWith(prefix)) {
                return false;
            }
        }
        return true;
    }

    private static @Nullable List<String> readManifestEntrypoints(JarFile jar) {
        JarEntry manifestEntry = jar.getJarEntry("glass.mod.json");
        if (manifestEntry == null) {
            return null;
        }
        try (InputStreamReader reader = new InputStreamReader(jar.getInputStream(manifestEntry), StandardCharsets.UTF_8)) {
            ModManifest manifest = GSON.fromJson(reader, ModManifest.class);
            if (manifest == null) return null;
            List<String> classes = new ArrayList<>();
            if (manifest.entrypoint != null && !manifest.entrypoint.isBlank()) {
                classes.add(manifest.entrypoint.trim());
            }
            if (manifest.entrypoints != null) {
                for (String ep : manifest.entrypoints) {
                    if (ep != null && !ep.isBlank()) {
                        classes.add(ep.trim());
                    }
                }
            }
            return classes.isEmpty() ? null : classes;
        } catch (Exception e) {
            Glass.LOGGER.warn("Failed to read glass.mod.json in {}", jar.getName(), e);
            return null;
        }
    }

    private static <A extends Annotation> void tryLoadAnnotated(
            String className,
            ClassLoader loader,
            Class<A> annotationClass,
            Map<Class<?>, A> result
    ) {
        try {
            Class<?> c = Class.forName(className, false, loader);
            A ann = c.getAnnotation(annotationClass);
            if (ann != null) {
                result.put(c, ann);
            }
        } catch (NoClassDefFoundError | UnsupportedClassVersionError e) {
            Glass.LOGGER.debug("Skipping class {} during scan: {}", className, e.toString());
        } catch (Throwable ignored) {}
    }

    private static boolean isModJarDisabled(Path jarPath) {
        boolean containsGlassMod = false;
        boolean hasEnabledMod = false;

        for (Map.Entry<Class<?>, GlassMod> entry : glassMods.entrySet()) {
            try {
                CodeSource cs = entry.getKey().getProtectionDomain().getCodeSource();
                URL loc = (cs != null) ? cs.getLocation() : null;
                if (loc != null && "file".equalsIgnoreCase(loc.getProtocol())) {
                    Path modPath = Paths.get(loc.toURI()).toAbsolutePath().normalize();
                    if (modPath.equals(jarPath)) {
                        containsGlassMod = true;
                        if (enabledGlassMods.containsKey(entry.getKey())) {
                            hasEnabledMod = true;
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        return containsGlassMod && !hasEnabledMod;
    }

    public static void attachJarSource(PackRepository repo, PackType packType, File jarFolder) {
        if (repo == null) return;

        File normalizedFolder = (jarFolder != null) ? jarFolder.getAbsoluteFile() : new File(".").getAbsoluteFile();
        Set<File> attached = ATTACHED_JAR_FOLDERS.computeIfAbsent(repo, _ -> Collections.synchronizedSet(new HashSet<>()));
        if (!attached.add(normalizedFolder)) return;

        RepositorySource jarSource = consumer -> {
            Set<Path> packPaths = new LinkedHashSet<>();
            Path selfPath = null;

            try {
                selfPath = Paths.get(Glass.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                        .toAbsolutePath()
                        .normalize();
                if (Files.isRegularFile(selfPath) && selfPath.toString().endsWith(".jar")) {
                    packPaths.add(selfPath);
                } else if (Files.isDirectory(selfPath) && Files.exists(selfPath.resolve("pack.mcmeta"))) {
                    packPaths.add(selfPath);
                } else {
                    Enumeration<URL> metaUrls = Glass.class.getClassLoader().getResources("pack.mcmeta");
                    while (metaUrls.hasMoreElements()) {
                        URL url = metaUrls.nextElement();
                        if ("file".equals(url.getProtocol())) {
                            packPaths.add(Paths.get(url.toURI()).getParent().toAbsolutePath().normalize());
                        } else if ("jar".equals(url.getProtocol())) {
                            JarURLConnection conn = (JarURLConnection) url.openConnection();
                            packPaths.add(Paths.get(conn.getJarFileURL().toURI()).toAbsolutePath().normalize());
                        }
                    }
                }
            } catch (Exception e) {
                Glass.LOGGER.error("Failed to locate current pack resources", e);
            }

            if (jarFolder != null && jarFolder.isDirectory()) {
                File[] jars = jarFolder.listFiles((_, name) -> name.endsWith(".jar"));
                if (jars != null) {
                    for (File jar : jars) {
                        Path jarPath = jar.toPath().toAbsolutePath().normalize();
                        if (!isModJarDisabled(jarPath)) {
                            packPaths.add(jarPath);
                        }
                    }
                }
            }

            Set<String> usedPackIds = new HashSet<>();
            for (Path path : packPaths) {
                boolean isDir = Files.isDirectory(path);
                Pack.ResourcesSupplier supplier = isDir
                        ? new PathPackResources.PathResourcesSupplier(path)
                        : new FilePackResources.FileResourcesSupplier(path);

                String fileName = path.getFileName().toString();
                boolean isSelfPack = isDir || (selfPath != null && path.equals(selfPath));

                Component displayName = isSelfPack
                        ? Component.literal("Glass API")
                        : Component.literal(fileName.endsWith(".jar") ? fileName.substring(0, fileName.length() - 4) : fileName);

                String basePackId = GLASS_PACK_PREFIX + packType.name().toLowerCase() + "_" + (isSelfPack ? "glassapi" : fileName);
                String packId = basePackId;
                int suffix = 2;
                while (!usedPackIds.add(packId)) {
                    packId = basePackId + "_" + (suffix++);
                }

                PackLocationInfo info = new PackLocationInfo(
                        packId,
                        displayName,
                        PackSource.BUILT_IN,
                        Optional.empty()
                );

                PackSelectionConfig config = new PackSelectionConfig(true, Pack.Position.BOTTOM, true);

                Pack pack = Pack.readMetaAndCreate(info, supplier, packType, config);
                if (pack != null) {
                    Glass.LOGGER.info("Mounted Glass {} pack '{}' ({})", packType, pack.getId(), pack.getCompatibility());
                    consumer.accept(pack);
                } else {
                    Glass.LOGGER.warn("Skipped Glass {} pack at '{}' (missing or invalid pack.mcmeta)", packType, path);
                }
            }
        };

        try {
            Field sourcesField = PackRepository.class.getDeclaredField("sources");
            sourcesField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Set<RepositorySource> current = (Set<RepositorySource>) sourcesField.get(repo);
            Set<RepositorySource> updated = new LinkedHashSet<>(current);
            updated.add(jarSource);
            sourcesField.set(repo, updated);
        } catch (Exception e) {
            throw new RuntimeException("Failed to attach JAR RepositorySource to PackRepository", e);
        }
    }

    public static List<Pack> reorderSelectedPacks(List<Pack> selected) {
        if (selected.isEmpty()) {
            return selected;
        }

        List<Pack> vanilla = new ArrayList<>();
        List<Pack> glass = new ArrayList<>();
        List<Pack> others = new ArrayList<>();

        for (Pack pack : selected) {
            String id = pack.getId();
            if ("vanilla".equals(id)) {
                vanilla.add(pack);
            } else if (id.startsWith(GLASS_PACK_PREFIX)) {
                glass.add(pack);
            } else {
                others.add(pack);
            }
        }

        List<Pack> ordered = new ArrayList<>(selected.size());
        ordered.addAll(vanilla);
        ordered.addAll(glass);
        ordered.addAll(others);
        return List.copyOf(ordered);
    }

    public static void orderGlassPacksAboveVanilla(PackRepository repo) {
        if (repo == null) return;

        List<String> vanillaIds = new ArrayList<>();
        List<String> glassIds = new ArrayList<>();
        List<String> otherIds = new ArrayList<>();

        for (String id : repo.getSelectedIds()) {
            if ("vanilla".equals(id)) {
                vanillaIds.add(id);
            } else if (id.startsWith(GLASS_PACK_PREFIX)) {
                glassIds.add(id);
            } else {
                otherIds.add(id);
            }
        }

        for (String id : repo.getAvailableIds()) {
            if (id.startsWith(GLASS_PACK_PREFIX) && !glassIds.contains(id)) {
                glassIds.add(id);
            }
        }

        List<String> ordered = new ArrayList<>(vanillaIds.size() + glassIds.size() + otherIds.size());
        ordered.addAll(vanillaIds);
        ordered.addAll(glassIds);
        ordered.addAll(otherIds);

        repo.setSelected(ordered);
    }

    public static void loadWithJarPacks(File jarFolder, @Nullable MinecraftServer dedicatedServer) {
        if (dedicatedServer != null) {
            Glass.reloadServer(dedicatedServer, jarFolder, null);
            return;
        }
        Glass.reloadMinecraft(jarFolder);
    }

    private static final class ModManifest {
        @Nullable String entrypoint;
        @Nullable List<String> entrypoints;
    }
}