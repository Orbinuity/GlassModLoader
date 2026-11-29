package nl.orbinuity.glass.patcher;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class GlassBinPatch {
    private static final byte[] GDIFF_HEADER = {(byte) 0xD1, (byte) 0xFF, (byte) 0xD1, (byte) 0xFF, 0x04};
    private static final int WINDOW = 16;
    private static final int MAX_CANDIDATES = 16;
    private static final DateTimeFormatter MAVEN_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);

    private record PatchRecord(
            String targetClass,
            String baseClass,
            String baseSha256,
            String targetSha256,
            String patchEntry
    ) {}

    private GlassBinPatch() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            throw new IllegalArgumentException("Expected command: export | apply");
        }

        String command = args[0];
        if ("export".equals(command)) {
            Map<String, String> opts = parseFlags(args, 1);
            runExport(opts);
        } else if ("apply".equals(command)) {
            if (args.length != 4) {
                throw new IllegalArgumentException("Usage: apply <cleanJar> <patchJar> <outputJar>");
            }
            applyPatchBundle(Path.of(args[1]), Path.of(args[2]), Path.of(args[3]));
        } else {
            throw new IllegalArgumentException("Unknown command: " + command);
        }
    }

    private static Map<String, String> parseFlags(String[] args, int start) {
        Map<String, String> map = new HashMap<>();
        for (int i = start; i + 1 < args.length; i += 2) {
            String key = args[i].startsWith("--") ? args[i].substring(2) : args[i];
            map.put(key, args[i + 1]);
        }
        return map;
    }

    private static void runExport(Map<String, String> opts) throws IOException {
        String group = opts.getOrDefault("group", "nl.orbinuity.glass");
        String version = opts.get("version");
        String mcVersion = opts.getOrDefault("mc-version", "");
        Path classesDir = Path.of(opts.get("classes-dir"));
        Path loaderJar = Path.of(opts.get("loader-jar"));
        Path wrapperJar = Path.of(opts.get("wrapper-jar"));
        Path exportDir = Path.of(opts.get("export-dir"));
        String cleanClientStr = opts.getOrDefault("clean-client", "");
        String cleanServerStr = opts.getOrDefault("clean-server", "");

        String groupPath = group.replace('.', '/');

        writeChecksums(loaderJar);
        writePom(loaderJar.resolveSibling("glass-loader-" + version + ".pom"), group, "glass-loader", version);
        writeMavenMetadata(exportDir.resolve(groupPath + "/glass-loader/maven-metadata.xml"), group, "glass-loader", version);

        writeChecksums(wrapperJar);
        writePom(wrapperJar.resolveSibling("glass-wrapper-" + version + ".pom"), group, "glass-wrapper", version);
        writeMavenMetadata(exportDir.resolve(groupPath + "/glass-wrapper/maven-metadata.xml"), group, "glass-wrapper", version);

        Path patchesVersionDir = exportDir.resolve(groupPath + "/glass-patches/" + version);
        Files.createDirectories(patchesVersionDir);

        writePom(patchesVersionDir.resolve("glass-patches-" + version + ".pom"), group, "glass-patches", version);
        writeMavenMetadata(exportDir.resolve(groupPath + "/glass-patches/maven-metadata.xml"), group, "glass-patches", version);

        Path clientPatch = patchesVersionDir.resolve("glass-patches-" + version + "-client.jar");
        if (!cleanClientStr.isBlank() && Files.isRegularFile(Path.of(cleanClientStr))) {
            Path cleanClient = Path.of(cleanClientStr);
            createPatchBundle(cleanClient, classesDir, clientPatch);
            verifyPatchRoundTrip(cleanClient, clientPatch);
            writeChecksums(clientPatch);
        } else {
            System.out.println("[GlassBinPatch] WARNING: Clean client JAR not found, skipped client patch.");
        }

        Path serverPatch = patchesVersionDir.resolve("glass-patches-" + version + "-server.jar");
        if (!cleanServerStr.isBlank() && Files.isRegularFile(Path.of(cleanServerStr))) {
            Path cleanServer = Path.of(cleanServerStr);
            createPatchBundle(cleanServer, classesDir, serverPatch);
            verifyPatchRoundTrip(cleanServer, serverPatch);
            writeChecksums(serverPatch);
        } else {
            System.out.println("[GlassBinPatch] WARNING: Clean server JAR not found, skipped server patch.");
        }

        if (Files.isRegularFile(clientPatch) && Files.isRegularFile(serverPatch)) {
            writeVersionsJson(exportDir.resolve("versions.json"), group, version, mcVersion, loaderJar, wrapperJar, clientPatch, serverPatch);
        }

        System.out.println("[GlassBinPatch] Export complete -> " + exportDir.toAbsolutePath());
    }

    private static void writeVersionsJson(
            Path outFile,
            String group,
            String version,
            String mcVersion,
            Path loaderJar,
            Path wrapperJar,
            Path clientPatch,
            Path serverPatch
    ) throws IOException {
        String groupPath = group.replace('.', '/');
        String loaderSha1 = sha1(Files.readAllBytes(loaderJar));
        long loaderSize = Files.size(loaderJar);
        String wrapperSha1 = sha1(Files.readAllBytes(wrapperJar));
        long wrapperSize = Files.size(wrapperJar);
        String clientSha1 = sha1(Files.readAllBytes(clientPatch));
        long clientSize = Files.size(clientPatch);
        String serverSha1 = sha1(Files.readAllBytes(serverPatch));
        long serverSize = Files.size(serverPatch);

        String json = "{\n"
                + "  \"latest\": \"" + version + "\",\n"
                + "  \"versions\": [\n"
                + "    {\n"
                + "      \"glassVersion\": \"" + version + "\",\n"
                + "      \"mcVersion\": \"" + mcVersion + "\",\n"
                + "      \"releaseTag\": \"v" + version + "\",\n"
                + "      \"mainClass\": \"nl.orbinuity.glass.wrapper.Main\",\n"
                + "      \"serverMainClass\": \"nl.orbinuity.glass.wrapper.ServerMain\",\n"
                + "      \"artifacts\": {\n"
                + "        \"loader\": {\n"
                + "          \"maven\": \"" + group + ":glass-loader:" + version + "\",\n"
                + "          \"path\": \"" + groupPath + "/glass-loader/" + version + "/glass-loader-" + version + ".jar\",\n"
                + "          \"sha1\": \"" + loaderSha1 + "\",\n"
                + "          \"size\": " + loaderSize + "\n"
                + "        },\n"
                + "        \"wrapper\": {\n"
                + "          \"maven\": \"" + group + ":glass-wrapper:" + version + "\",\n"
                + "          \"path\": \"" + groupPath + "/glass-wrapper/" + version + "/glass-wrapper-" + version + ".jar\",\n"
                + "          \"sha1\": \"" + wrapperSha1 + "\",\n"
                + "          \"size\": " + wrapperSize + "\n"
                + "        },\n"
                + "        \"clientPatches\": {\n"
                + "          \"maven\": \"" + group + ":glass-patches:" + version + ":client\",\n"
                + "          \"path\": \"" + groupPath + "/glass-patches/" + version + "/glass-patches-" + version + "-client.jar\",\n"
                + "          \"sha1\": \"" + clientSha1 + "\",\n"
                + "          \"size\": " + clientSize + "\n"
                + "        },\n"
                + "        \"serverPatches\": {\n"
                + "          \"maven\": \"" + group + ":glass-patches:" + version + ":server\",\n"
                + "          \"path\": \"" + groupPath + "/glass-patches/" + version + "/glass-patches-" + version + "-server.jar\",\n"
                + "          \"sha1\": \"" + serverSha1 + "\",\n"
                + "          \"size\": " + serverSize + "\n"
                + "        }\n"
                + "      }\n"
                + "    }\n"
                + "  ]\n"
                + "}\n";
        Files.writeString(outFile, json, StandardCharsets.UTF_8);
    }

    private static void verifyPatchRoundTrip(Path cleanJar, Path patchBundle) throws IOException {
        Path tempOut = Files.createTempFile("glass-verify-", ".jar");
        try {
            applyPatchBundle(cleanJar, patchBundle, tempOut);
        } finally {
            Files.deleteIfExists(tempOut);
        }
    }

    public static void createPatchBundle(Path cleanJar, Path compiledClassesDir, Path outputPatchJar) throws IOException {
        Map<String, byte[]> cleanClasses = readClassesFromMinecraftJar(cleanJar, null);
        Map<String, Path> dirtyClasses = collectCompiledVanillaClasses(compiledClassesDir);

        Files.createDirectories(outputPatchJar.toAbsolutePath().getParent());

        List<String> manifestLines = new ArrayList<>();
        int patchedCount = 0;
        int addedInnerCount = 0;

        try (ZipOutputStream zipOut = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(outputPatchJar)))) {
            zipOut.setLevel(Deflater.BEST_COMPRESSION);

            for (Map.Entry<String, Path> entry : dirtyClasses.entrySet()) {
                String targetClass = entry.getKey();
                byte[] dirtyBytes = Files.readAllBytes(entry.getValue());

                String baseClass = null;
                boolean isInnerAddition = false;

                if (cleanClasses.containsKey(targetClass)) {
                    if (Arrays.equals(cleanClasses.get(targetClass), dirtyBytes)) {
                        continue;
                    }
                    baseClass = targetClass;
                } else if (targetClass.contains("$")) {
                    String outerClass = targetClass.substring(0, targetClass.indexOf('$')) + ".class";
                    if (cleanClasses.containsKey(outerClass)) {
                        baseClass = outerClass;
                        isInnerAddition = true;
                    }
                }

                if (baseClass == null) {
                    continue;
                }

                byte[] baseBytes = cleanClasses.get(baseClass);
                byte[] gdiff = createGdiff(baseBytes, dirtyBytes);

                byte[] rebuilt = applyGdiff(baseBytes, gdiff);
                if (!Arrays.equals(rebuilt, dirtyBytes)) {
                    throw new IllegalStateException("Patch self-verification failed for " + targetClass);
                }

                String patchEntry = "glass-patches/patches/" + targetClass + ".gdiff";
                zipOut.putNextEntry(new ZipEntry(patchEntry));
                zipOut.write(gdiff);
                zipOut.closeEntry();

                manifestLines.add(targetClass + "\t" + baseClass + "\t" + sha256(baseBytes) + "\t" + sha256(dirtyBytes) + "\t" + patchEntry);
                if (isInnerAddition) {
                    addedInnerCount++;
                } else {
                    patchedCount++;
                }
            }

            zipOut.putNextEntry(new ZipEntry("glass-patches/manifest.tsv"));
            zipOut.write(String.join("\n", manifestLines).getBytes(StandardCharsets.UTF_8));
            zipOut.closeEntry();
        }

        System.out.println("[GlassBinPatch] Wrote " + outputPatchJar.getFileName()
                + " (" + patchedCount + " patched classes, " + addedInnerCount + " inner classes, "
                + (Files.size(outputPatchJar) / 1024) + " KB)");
    }

    public static void applyPatchBundle(Path cleanJar, Path patchBundleJar, Path outputJar) throws IOException {
        try (InputStream in = Files.newInputStream(patchBundleJar)) {
            applyPatchBundle(cleanJar, in, outputJar);
        }
    }

    public static void applyPatchBundle(Path cleanJar, InputStream patchBundleStream, Path outputJar) throws IOException {
        String manifestText = null;
        Map<String, byte[]> patchEntries = new HashMap<>();

        try (ZipInputStream zis = new ZipInputStream(patchBundleStream)) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if ("glass-patches/manifest.tsv".equals(e.getName())) {
                    manifestText = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                } else if (!e.isDirectory()) {
                    patchEntries.put(e.getName(), zis.readAllBytes());
                }
            }
        }

        if (manifestText == null) {
            throw new IOException("Invalid Glass patch bundle: missing glass-patches/manifest.tsv");
        }

        List<PatchRecord> records = new ArrayList<>();
        Set<String> neededBaseClasses = new HashSet<>();
        for (String line : manifestText.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String[] parts = trimmed.split("\t");
            if (parts.length != 5) {
                throw new IOException("Malformed manifest.tsv line: " + trimmed);
            }
            PatchRecord rec = new PatchRecord(parts[0], parts[1], parts[2], parts[3], parts[4]);
            records.add(rec);
            neededBaseClasses.add(rec.baseClass());
        }

        Map<String, byte[]> baseClasses = readClassesFromMinecraftJar(cleanJar, neededBaseClasses);
        Map<String, byte[]> patchedClasses = new LinkedHashMap<>();

        for (PatchRecord rec : records) {
            byte[] baseBytes = baseClasses.get(rec.baseClass());
            if (baseBytes == null) {
                throw new IOException("Clean Minecraft JAR is missing expected class: " + rec.baseClass());
            }
            if (!sha256(baseBytes).equals(rec.baseSha256())) {
                throw new IOException("SHA-256 mismatch on clean class " + rec.baseClass() + " (wrong Minecraft version?)");
            }
            byte[] gdiff = patchEntries.get(rec.patchEntry());
            if (gdiff == null) {
                throw new IOException("Patch bundle is missing diff entry: " + rec.patchEntry());
            }
            byte[] rebuilt = applyGdiff(baseBytes, gdiff);
            if (!sha256(rebuilt).equals(rec.targetSha256())) {
                throw new IOException("SHA-256 verification failed after patching " + rec.targetClass());
            }
            patchedClasses.put(rec.targetClass(), rebuilt);
        }

        Files.createDirectories(outputJar.toAbsolutePath().getParent());
        Set<String> writtenEntries = new HashSet<>();

        try (JarFile jar = new JarFile(cleanJar.toFile());
             ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(outputJar)))) {

            JarEntry bundledServer = findBundledServerJar(jar);
            if (bundledServer != null) {
                try (ZipInputStream innerZis = new ZipInputStream(jar.getInputStream(bundledServer))) {
                    ZipEntry e;
                    while ((e = innerZis.getNextEntry()) != null) {
                        copyOrPatchEntry(e.getName(), e.isDirectory(), innerZis, patchedClasses, writtenEntries, zos);
                    }
                }
            } else {
                Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry e = entries.nextElement();
                    try (InputStream entryStream = e.isDirectory() ? InputStream.nullInputStream() : jar.getInputStream(e)) {
                        copyOrPatchEntry(e.getName(), e.isDirectory(), entryStream, patchedClasses, writtenEntries, zos);
                    }
                }
            }

            for (Map.Entry<String, byte[]> remaining : patchedClasses.entrySet()) {
                if (writtenEntries.add(remaining.getKey())) {
                    zos.putNextEntry(new ZipEntry(remaining.getKey()));
                    zos.write(remaining.getValue());
                    zos.closeEntry();
                }
            }
        }
    }

    private static void copyOrPatchEntry(
            String name,
            boolean isDirectory,
            InputStream source,
            Map<String, byte[]> patchedClasses,
            Set<String> writtenEntries,
            ZipOutputStream zos
    ) throws IOException {
        if (isSignatureFile(name) || !writtenEntries.add(name)) {
            return;
        }
        if (isDirectory) {
            zos.putNextEntry(new ZipEntry(name));
            zos.closeEntry();
            return;
        }
        if ("META-INF/MANIFEST.MF".equals(name)) {
            byte[] cleaned = stripManifestDigests(source.readAllBytes());
            zos.putNextEntry(new ZipEntry(name));
            zos.write(cleaned);
            zos.closeEntry();
            return;
        }
        byte[] replacement = patchedClasses.remove(name);
        if (replacement != null) {
            zos.putNextEntry(new ZipEntry(name));
            zos.write(replacement);
            zos.closeEntry();
            return;
        }
        zos.putNextEntry(new ZipEntry(name));
        source.transferTo(zos);
        zos.closeEntry();
    }

    private static boolean isSignatureFile(String name) {
        if (!name.startsWith("META-INF/")) return false;
        return name.endsWith(".SF") || name.endsWith(".DSA") || name.endsWith(".RSA");
    }

    private static byte[] stripManifestDigests(byte[] rawManifest) throws IOException {
        Manifest mf = new Manifest(new ByteArrayInputStream(rawManifest));
        mf.getEntries().clear();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        mf.write(out);
        return out.toByteArray();
    }

    public static Map<String, byte[]> readClassesFromMinecraftJar(Path jarPath, Set<String> filter) throws IOException {
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            JarEntry innerServerJar = findBundledServerJar(jar);
            if (innerServerJar != null) {
                Map<String, byte[]> classes = new HashMap<>();
                try (ZipInputStream zis = new ZipInputStream(jar.getInputStream(innerServerJar))) {
                    ZipEntry e;
                    while ((e = zis.getNextEntry()) != null) {
                        if (!e.isDirectory() && e.getName().endsWith(".class")
                                && (filter == null || filter.contains(e.getName()))) {
                            classes.put(e.getName(), zis.readAllBytes());
                        }
                    }
                }
                return classes;
            }

            Map<String, byte[]> classes = new HashMap<>();
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry e = entries.nextElement();
                if (!e.isDirectory() && e.getName().endsWith(".class")
                        && (filter == null || filter.contains(e.getName()))) {
                    try (InputStream in = jar.getInputStream(e)) {
                        classes.put(e.getName(), in.readAllBytes());
                    }
                }
            }
            return classes;
        }
    }

    private static JarEntry findBundledServerJar(JarFile jar) {
        Enumeration<JarEntry> entries = jar.entries();
        while (entries.hasMoreElements()) {
            JarEntry e = entries.nextElement();
            String name = e.getName();
            if (!e.isDirectory() && name.startsWith("META-INF/versions/") && name.endsWith(".jar")) {
                return e;
            }
        }
        return null;
    }

    private static Map<String, Path> collectCompiledVanillaClasses(Path compiledClassesDir) throws IOException {
        Map<String, Path> result = new LinkedHashMap<>();
        if (!Files.isDirectory(compiledClassesDir)) {
            return result;
        }
        try (Stream<Path> walk = Files.walk(compiledClassesDir)) {
            List<Path> files = walk
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".class"))
                    .sorted()
                    .toList();

            for (Path file : files) {
                String rel = compiledClassesDir.relativize(file).toString().replace('\\', '/');
                if (rel.startsWith("net/minecraft/") || rel.startsWith("com/mojang/")) {
                    result.put(rel, file);
                }
            }
        }
        return result;
    }

    public static byte[] createGdiff(byte[] clean, byte[] dirty) throws IOException {
        Map<Integer, List<Integer>> index = new HashMap<>();
        for (int i = 0; i <= clean.length - WINDOW; i++) {
            int h = hash16(clean, i);
            List<Integer> list = index.computeIfAbsent(h, k -> new ArrayList<>(4));
            if (list.size() < MAX_CANDIDATES) {
                list.add(i);
            }
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.write(GDIFF_HEADER);

        ByteArrayOutputStream literals = new ByteArrayOutputStream();
        int pos = 0;
        while (pos < dirty.length) {
            int bestCleanPos = -1;
            int bestLen = 0;

            if (pos <= dirty.length - WINDOW) {
                List<Integer> candidates = index.get(hash16(dirty, pos));
                if (candidates != null) {
                    for (int cPos : candidates) {
                        if (!equals16(clean, cPos, dirty, pos)) {
                            continue;
                        }
                        int len = WINDOW;
                        while (cPos + len < clean.length
                                && pos + len < dirty.length
                                && clean[cPos + len] == dirty[pos + len]) {
                            len++;
                        }
                        if (len > bestLen) {
                            bestLen = len;
                            bestCleanPos = cPos;
                        }
                    }
                }
            }

            if (bestLen >= WINDOW) {
                flushLiterals(literals, out);
                writeCopy(out, bestCleanPos, bestLen);
                pos += bestLen;
            } else {
                literals.write(dirty[pos++]);
            }
        }

        flushLiterals(literals, out);
        out.writeByte(0);
        out.flush();
        return baos.toByteArray();
    }

    public static byte[] applyGdiff(byte[] clean, byte[] patch) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(patch));
        byte[] header = new byte[5];
        in.readFully(header);
        if (!Arrays.equals(header, GDIFF_HEADER)) {
            throw new IOException("Invalid GDIFF patch header");
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (true) {
            int cmd = in.readUnsignedByte();
            if (cmd == 0) {
                break;
            } else if (cmd <= 246) {
                byte[] buf = new byte[cmd];
                in.readFully(buf);
                out.write(buf);
            } else if (cmd == 247) {
                int len = in.readUnsignedShort();
                byte[] buf = new byte[len];
                in.readFully(buf);
                out.write(buf);
            } else if (cmd == 248) {
                int len = in.readInt();
                byte[] buf = new byte[len];
                in.readFully(buf);
                out.write(buf);
            } else if (cmd == 249) {
                int off = in.readUnsignedShort();
                int len = in.readUnsignedByte();
                out.write(clean, off, len);
            } else if (cmd == 250) {
                int off = in.readUnsignedShort();
                int len = in.readUnsignedShort();
                out.write(clean, off, len);
            } else if (cmd == 251) {
                int off = in.readUnsignedShort();
                int len = in.readInt();
                out.write(clean, off, len);
            } else if (cmd == 252) {
                int off = in.readInt();
                int len = in.readUnsignedByte();
                out.write(clean, off, len);
            } else if (cmd == 253) {
                int off = in.readInt();
                int len = in.readUnsignedShort();
                out.write(clean, off, len);
            } else if (cmd == 254) {
                int off = in.readInt();
                int len = in.readInt();
                out.write(clean, off, len);
            } else {
                throw new EOFException("Unsupported GDIFF command: " + cmd);
            }
        }
        return out.toByteArray();
    }

    private static void flushLiterals(ByteArrayOutputStream literals, DataOutputStream out) throws IOException {
        int len = literals.size();
        if (len == 0) return;
        byte[] bytes = literals.toByteArray();
        if (len <= 246) {
            out.writeByte(len);
        } else if (len <= 65535) {
            out.writeByte(247);
            out.writeShort(len);
        } else {
            out.writeByte(248);
            out.writeInt(len);
        }
        out.write(bytes);
        literals.reset();
    }

    private static void writeCopy(DataOutputStream out, int offset, int length) throws IOException {
        if (offset <= 65535 && length <= 255) {
            out.writeByte(249);
            out.writeShort(offset);
            out.writeByte(length);
        } else if (offset <= 65535 && length <= 65535) {
            out.writeByte(250);
            out.writeShort(offset);
            out.writeShort(length);
        } else if (length <= 255) {
            out.writeByte(252);
            out.writeInt(offset);
            out.writeByte(length);
        } else if (length <= 65535) {
            out.writeByte(253);
            out.writeInt(offset);
            out.writeShort(length);
        } else {
            out.writeByte(254);
            out.writeInt(offset);
            out.writeInt(length);
        }
    }

    private static int hash16(byte[] data, int off) {
        int h = 0x811c9dc5;
        for (int i = 0; i < WINDOW; i++) {
            h ^= (data[off + i] & 0xFF);
            h *= 0x01000193;
        }
        return h;
    }

    private static boolean equals16(byte[] a, int aOff, byte[] b, int bOff) {
        for (int i = 0; i < WINDOW; i++) {
            if (a[aOff + i] != b[bOff + i]) return false;
        }
        return true;
    }

    private static void writePom(Path pomPath, String group, String artifact, String version) throws IOException {
        Files.createDirectories(pomPath.getParent());
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<project xmlns=\"http://maven.apache.org/POM/4.0.0\">\n"
                + "  <modelVersion>4.0.0</modelVersion>\n"
                + "  <groupId>" + group + "</groupId>\n"
                + "  <artifactId>" + artifact + "</artifactId>\n"
                + "  <version>" + version + "</version>\n"
                + "</project>\n";
        Files.writeString(pomPath, xml, StandardCharsets.UTF_8);
        writeChecksums(pomPath);
    }

    private static void writeMavenMetadata(Path metadataPath, String group, String artifact, String version) throws IOException {
        Files.createDirectories(metadataPath.getParent());
        String ts = MAVEN_TIMESTAMP.format(Instant.now());
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<metadata>\n"
                + "  <groupId>" + group + "</groupId>\n"
                + "  <artifactId>" + artifact + "</artifactId>\n"
                + "  <versioning>\n"
                + "    <latest>" + version + "</latest>\n"
                + "    <release>" + version + "</release>\n"
                + "    <versions>\n"
                + "      <version>" + version + "</version>\n"
                + "    </versions>\n"
                + "    <lastUpdated>" + ts + "</lastUpdated>\n"
                + "  </versioning>\n"
                + "</metadata>\n";
        Files.writeString(metadataPath, xml, StandardCharsets.UTF_8);
        writeChecksums(metadataPath);
    }

    public static String sha256(byte[] data) {
        return hash("SHA-256", data);
    }

    public static String sha1(byte[] data) {
        return hash("SHA-1", data);
    }

    private static String hash(String algorithm, byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            return HexFormat.of().formatHex(md.digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    public static void writeChecksums(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        Files.writeString(Path.of(file.toString() + ".sha1"), sha1(bytes), StandardCharsets.UTF_8);
        Files.writeString(Path.of(file.toString() + ".sha256"), sha256(bytes), StandardCharsets.UTF_8);
    }
}