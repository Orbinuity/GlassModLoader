package nl.orbinuity.glass.wrapper;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import nl.orbinuity.glass.patcher.GlassBinPatch;

public final class Main {
    private Main() {}

    public static void main(String[] args) throws Throwable {
        String forcedSide = System.getProperty("glass.side", "client");
        launch("server".equalsIgnoreCase(forcedSide), args);
    }

    static void launch(boolean serverSide, String[] args) throws Throwable {
        String sideLabel = serverSide ? "server" : "client";
        List<Path> classpathEntries = parseSystemClasspath();

        Path cleanJar = findOverridePath("glass.cleanJar");
        Path patchJar = findOverridePath("glass.patchJar");
        Path loaderJar = findOverridePath("glass.loaderJar");
        Set<Path> wrapperJars = new HashSet<>();

        for (Path entry : classpathEntries) {
            if (!Files.isRegularFile(entry) || !entry.toString().endsWith(".jar")) {
                continue;
            }
            try (JarFile jar = new JarFile(entry.toFile())) {
                if (jar.getJarEntry("nl/orbinuity/glass/wrapper/Main.class") != null || isWrapperLauncherJar(jar)) {
                    wrapperJars.add(entry);
                    continue;
                }
                if (patchJar == null && jar.getJarEntry("glass-patches/manifest.tsv") != null) {
                    patchJar = entry;
                    continue;
                }
                boolean hasGlassBootstrap = jar.getJarEntry("nl/orbinuity/glass/GlassBootstrap.class") != null;
                boolean hasMcShared = jar.getJarEntry("net/minecraft/SharedConstants.class") != null;
                if (loaderJar == null && hasGlassBootstrap && !hasMcShared) {
                    loaderJar = entry;
                    continue;
                }
                if (cleanJar == null && !hasGlassBootstrap) {
                    if (!serverSide && jar.getJarEntry("net/minecraft/client/main/Main.class") != null) {
                        cleanJar = entry;
                    } else if (serverSide && isVanillaServerJar(jar)) {
                        cleanJar = entry;
                    }
                }
            }
        }

        if (cleanJar == null) {
            throw new IllegalStateException("[GlassWrapper] Could not find clean vanilla Minecraft " + sideLabel + " JAR on classpath.");
        }
        if (patchJar == null) {
            throw new IllegalStateException("[GlassWrapper] Could not find glass-patches (" + sideLabel + ") JAR on classpath.");
        }
        if (loaderJar == null) {
            throw new IllegalStateException("[GlassWrapper] Could not find glass-loader JAR on classpath.");
        }

        Path baseDir = resolveBaseDir(serverSide, args);
        Path cacheDir = baseDir.resolve(".glass").resolve("cache");
        Files.createDirectories(cacheDir);

        String manifestHash = readPatchManifestHash(patchJar);
        String cleanHash = sha1File(cleanJar);
        Path cachedJar = cacheDir.resolve(
                "patched-" + sideLabel + "-" + manifestHash.substring(0, 12) + "-" + cleanHash.substring(0, 12) + ".jar"
        );
        Path stampFile = cacheDir.resolve(cachedJar.getFileName().toString() + ".ok");

        if (!isCacheValid(cachedJar, stampFile)) {
            System.out.println("[GlassWrapper] Applying Glass " + sideLabel + " patches to vanilla Minecraft JAR...");
            Path tempJar = cacheDir.resolve(cachedJar.getFileName().toString() + ".tmp");
            Files.deleteIfExists(tempJar);
            GlassBinPatch.applyPatchBundle(cleanJar, patchJar, tempJar);
            Files.move(tempJar, cachedJar, StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(stampFile, Long.toString(Files.size(cachedJar)), StandardCharsets.UTF_8);
            System.out.println("[GlassWrapper] Cached patched JAR -> " + cachedJar);
        }

        Set<Path> excludedFromPassthrough = new HashSet<>(wrapperJars);
        excludedFromPassthrough.add(cleanJar);
        excludedFromPassthrough.add(patchJar);
        excludedFromPassthrough.add(loaderJar);

        Set<URL> gameUrls = new LinkedHashSet<>();
        Set<String> seenJarNames = new HashSet<>();

        gameUrls.add(cachedJar.toUri().toURL());
        gameUrls.add(loaderJar.toUri().toURL());

        for (Path entry : classpathEntries) {
            if (excludedFromPassthrough.contains(entry)) {
                continue;
            }
            gameUrls.add(entry.toUri().toURL());
            if (entry.getFileName() != null) {
                seenJarNames.add(entry.getFileName().toString());
            }
        }

        if (serverSide) {
            for (Path bundledLib : extractBundledServerLibraries(cleanJar, cacheDir)) {
                String fileName = bundledLib.getFileName().toString();
                if (!seenJarNames.contains(fileName)) {
                    gameUrls.add(bundledLib.toUri().toURL());
                }
            }
        }

        URLClassLoader gameLoader = new URLClassLoader(
                "GlassGameLoader",
                gameUrls.toArray(new URL[0]),
                ClassLoader.getPlatformClassLoader()
        );
        Thread.currentThread().setContextClassLoader(gameLoader);

        String targetMain = serverSide ? "net.minecraft.server.Main" : "net.minecraft.client.main.Main";
        Class<?> mainClass = Class.forName(targetMain, true, gameLoader);
        Method mainMethod = mainClass.getMethod("main", String[].class);

        try {
            mainMethod.invoke(null, (Object) args);
        } catch (InvocationTargetException e) {
            throw e.getCause() != null ? e.getCause() : e;
        }
    }

    private static boolean isWrapperLauncherJar(JarFile jar) throws IOException {
        Manifest mf = jar.getManifest();
        if (mf == null) return false;
        String mc = mf.getMainAttributes().getValue(Attributes.Name.MAIN_CLASS);
        return mc != null && mc.startsWith("nl.orbinuity.glass.wrapper.");
    }

    private static boolean isVanillaServerJar(JarFile jar) {
        if (jar.getJarEntry("net/minecraft/client/main/Main.class") != null) {
            return false;
        }
        if (jar.getJarEntry("net/minecraft/server/Main.class") != null) {
            return true;
        }
        Enumeration<JarEntry> entries = jar.entries();
        while (entries.hasMoreElements()) {
            JarEntry e = entries.nextElement();
            if (!e.isDirectory() && e.getName().startsWith("META-INF/versions/") && e.getName().endsWith(".jar")) {
                return true;
            }
        }
        return false;
    }

    private static List<Path> extractBundledServerLibraries(Path cleanJar, Path cacheDir) throws IOException {
        List<Path> libs = new ArrayList<>();
        Path libsRoot = cacheDir.resolve("libraries");
        try (JarFile jar = new JarFile(cleanJar.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry e = entries.nextElement();
                String name = e.getName();
                if (!e.isDirectory() && name.startsWith("META-INF/libraries/") && name.endsWith(".jar")) {
                    String rel = name.substring("META-INF/libraries/".length());
                    Path out = libsRoot.resolve(rel).normalize();
                    if (!out.startsWith(libsRoot)) {
                        continue;
                    }
                    if (!Files.isRegularFile(out) || (e.getSize() >= 0 && Files.size(out) != e.getSize())) {
                        Files.createDirectories(out.getParent());
                        try (InputStream in = jar.getInputStream(e)) {
                            Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                    libs.add(out);
                }
            }
        }
        return libs;
    }

    private static boolean isCacheValid(Path cachedJar, Path stampFile) {
        try {
            if (!Files.isRegularFile(cachedJar) || !Files.isRegularFile(stampFile)) {
                return false;
            }
            String expectedSize = Files.readString(stampFile, StandardCharsets.UTF_8).trim();
            return expectedSize.equals(Long.toString(Files.size(cachedJar)));
        } catch (IOException e) {
            return false;
        }
    }

    private static String readPatchManifestHash(Path patchJar) throws IOException {
        try (JarFile jar = new JarFile(patchJar.toFile())) {
            JarEntry entry = jar.getJarEntry("glass-patches/manifest.tsv");
            if (entry == null) {
                throw new IOException("Missing glass-patches/manifest.tsv in " + patchJar);
            }
            try (InputStream in = jar.getInputStream(entry)) {
                return GlassBinPatch.sha256(in.readAllBytes());
            }
        }
    }

    private static Path resolveBaseDir(boolean serverSide, String[] args) {
        String custom = System.getProperty("glass.cacheDir");
        if (custom != null && !custom.isBlank()) {
            return Path.of(custom).toAbsolutePath().normalize();
        }
        String flag = serverSide ? "--universe" : "--gameDir";
        for (int i = 0; i + 1 < args.length; i++) {
            if (flag.equals(args[i])) {
                return Path.of(args[i + 1]).toAbsolutePath().normalize();
            }
        }
        return Path.of(".").toAbsolutePath().normalize();
    }

    private static Path findOverridePath(String propertyName) {
        String val = System.getProperty(propertyName);
        if (val == null || val.isBlank()) {
            return null;
        }
        return Path.of(val).toAbsolutePath().normalize();
    }

    private static List<Path> parseSystemClasspath() {
        String raw = System.getProperty("java.class.path", "");
        Set<Path> set = new LinkedHashSet<>();
        for (String part : raw.split(File.pathSeparator)) {
            if (part.isBlank()) continue;
            Path p = Path.of(part).toAbsolutePath().normalize();
            set.add(p);
            if (Files.isRegularFile(p) && p.toString().endsWith(".jar")) {
                try (JarFile jar = new JarFile(p.toFile())) {
                    Manifest mf = jar.getManifest();
                    if (mf != null) {
                        String cp = mf.getMainAttributes().getValue(Attributes.Name.CLASS_PATH);
                        if (cp != null && !cp.isBlank() && p.getParent() != null) {
                            for (String token : cp.trim().split("\\s+")) {
                                if (!token.isBlank()) {
                                    set.add(p.getParent().resolve(token).toAbsolutePath().normalize());
                                }
                            }
                        }
                    }
                } catch (IOException ignored) {
                }
            }
        }
        return new ArrayList<>(set);
    }

    private static String sha1File(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) {
                md.update(buf, 0, n);
            }
        }
        return HexFormat.of().formatHex(md.digest());
    }
}