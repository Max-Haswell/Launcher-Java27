package pro.gravit.launchserver.binary;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pro.gravit.launcher.core.api.features.CoreFeatureAPI;
import pro.gravit.launchserver.LaunchServer;
import pro.gravit.launchserver.auth.updates.LocalUpdatesProvider;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Packages the Windows Prestarter executable and server JRE into an all-users MSI. */
public final class WindowsMsiBuilder {
    private static final Logger logger = LogManager.getLogger();
    private static final String JAVA_MANIFEST_RELATIVE_PATH = "java27/windows-amd64.json";
    private static final String JAVA_MANIFEST_INSTALLED_NAME = "prestarter-java27.json";
    private static final String ICON_RESOURCE = "/pro/gravit/launchserver/haswell.ico";
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._-]+");

    private WindowsMsiBuilder() {
    }

    /**
     * Called after the regular JAR/EXE update binaries have been published. On Windows,
     * creates updates/<binaryName>.msi. The JAR is deliberately not part of the MSI: the
     * Prestarter EXE already contains the launcher JAR; the standalone JAR remains an update.
     */
    public static void buildIfReady(LaunchServer server) throws IOException {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            return;
        }
        if (!(server.config.updatesProvider instanceof LocalUpdatesProvider updates)) {
            logger.info("Skipping Windows MSI: the updates provider is not local");
            return;
        }

        Path exe = updates.getUpdate(CoreFeatureAPI.UpdateVariant.EXE_WINDOWS_X86_64).toAbsolutePath();
        Path updatesRoot = Path.of(updates.updatesDir).toAbsolutePath().normalize();
        if (!Files.isRegularFile(exe)) {
            logger.info("Skipping Windows MSI: {} is not available", exe);
            return;
        }

        Path work = server.createTempDirectory("windows-msi");
        try {
            Path manifest = updatesRoot.resolve(JAVA_MANIFEST_RELATIVE_PATH);
            Path javaDir = findJavaDirectory(server, updatesRoot);
            boolean unpackedFromPublishedArchive = false;
            if (javaDir == null) {
                javaDir = extractPublishedJavaArchive(manifest, work.resolve("java-source"));
                unpackedFromPublishedArchive = javaDir != null;
            }
            if (javaDir == null) {
                logger.warn("Skipping Windows MSI: no Java runtime directory was found in {}, and no usable archive/manifest pair exists in {}",
                        updatesRoot, manifest.getParent());
                return;
            }
            if (!Files.isRegularFile(javaDir.resolve("bin").resolve("javaw.exe"))) {
                logger.warn("Skipping Windows MSI: {} does not contain bin/javaw.exe", javaDir);
                return;
            }
            if (unpackedFromPublishedArchive) {
                logger.info("Using Java runtime extracted from published archive {}", manifest);
            } else {
                publishJavaArchiveAndManifest(javaDir, manifest);
            }

            String projectName = safeName(server.config.projectName, "Haswell.Test");
            if (!projectName.equals("Haswell.Test")) {
                logger.warn("Skipping Windows MSI: the current Prestarter fork installs Java under C:\\Games\\Haswell.Test, but projectName is {}", projectName);
                return;
            }
            String binaryName = safeName(updates.binaryName, "HaswellTest");
            Path output = updatesRoot.resolve(binaryName + ".msi");
            Path stagedExe = work.resolve(binaryName + ".exe");
            Path stagedManifest = work.resolve(JAVA_MANIFEST_INSTALLED_NAME);
            Path icon = work.resolve("haswell.ico");
            Path wixSource = work.resolve("HaswellTest.wxs");
            Files.copy(exe, stagedExe);
            Files.copy(manifest, stagedManifest);
            try (InputStream input = WindowsMsiBuilder.class.getResourceAsStream(ICON_RESOURCE)) {
                if (input == null) {
                    throw new IOException("Missing MSI icon resource " + ICON_RESOURCE);
                }
                Files.copy(input, icon);
            }

            String upgradeCode = stableGuid("haswell-launcher-msi:" + projectName.toLowerCase(Locale.ROOT));
            String wixXml = makeWixSource(projectName, binaryName, msiVersion(), upgradeCode, icon,
                    stagedExe, stagedManifest, javaDir);
            Files.writeString(wixSource, wixXml, StandardCharsets.UTF_8);
            Files.deleteIfExists(output);

            List<String> command = List.of("wix", "build", wixSource.toAbsolutePath().toString(),
                    "-arch", "x64", "-ext", "WixToolset.Util.wixext", "-o", output.toAbsolutePath().toString());
            logger.info("Building Windows installer {} with bundled Java from {}", output, javaDir);
            Process process;
            try {
                process = new ProcessBuilder(command).redirectErrorStream(true).start();
            } catch (IOException e) {
                throw new IOException("Cannot start WiX CLI. Install WiX Toolset 4 and the WixToolset.Util.wixext extension, then ensure 'wix' is on PATH", e);
            }
            StringBuilder log = new StringBuilder();
            try (BufferedReader reader = process.inputReader()) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (log.length() > 0) log.append(System.lineSeparator());
                    log.append(line);
                    logger.info("wix: {}", line);
                }
            }
            try {
                int exitCode = process.waitFor();
                if (exitCode != 0) {
                    Files.deleteIfExists(output);
                    throw new IOException("WiX failed with exit code " + exitCode + ": " + log);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
                Files.deleteIfExists(output);
                throw new IOException("Interrupted while creating Windows MSI", e);
            }
            if (!Files.isRegularFile(output) || Files.size(output) == 0) {
                throw new IOException("WiX completed without creating " + output);
            }
            Path validationLog = output.resolveSibling(output.getFileName() + ".validation.log");
            Path validationDir = null;
            try {
                validationDir = createMsiValidationDirectory();
                validateMsiPayload(output, binaryName + ".exe", validationDir, validationLog);
            } catch (IOException e) {
                Files.deleteIfExists(output);
                throw e;
            } finally {
                if (validationDir != null) deleteTree(validationDir);
            }
            logger.info("Windows installer created and validated at {} (EXE + Java 27 + SHA-256 manifest; standalone JAR excluded)", output);
        } finally {
            deleteTree(work);
        }
    }

    static Path createMsiValidationDirectory() throws IOException {
        Path validationDir = Files.createTempDirectory("msi-val-");
        Path representativeRuntimeFile = validationDir.resolve(Path.of("admin-image", "Games", "Haswell.Test", "updates",
                "jre-27.0.1.1-winX64", "bin", "api-ms-win-core-processenvironment-l1-1-0.dll"));
        if (representativeRuntimeFile.toAbsolutePath().toString().length() >= 260) {
            deleteTree(validationDir);
            throw new IOException("Windows MSI validation temp path is too long (" + representativeRuntimeFile.toAbsolutePath().toString().length()
                    + " characters). Set java.io.tmpdir to a shorter writable directory.");
        }
        return validationDir;
    }

    static void validateMsiPayload(Path msi, String expectedLauncher, Path validationDir, Path log) throws IOException {
        Files.createDirectories(validationDir);
        Files.createDirectories(log.toAbsolutePath().getParent());
        Path extracted = validationDir.resolve("admin-image");
        Files.createDirectories(extracted);
        List<String> command = List.of("msiexec.exe", "/a", msi.toAbsolutePath().toString(), "/qn",
                "TARGETDIR=" + extracted.toAbsolutePath(), "/l*v", log.toAbsolutePath().toString());
        Process process;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException e) {
            throw new IOException("Could not validate MSI payload; ensure Windows Installer (msiexec.exe) is available. MSI: " + msi, e);
        }
        try {
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new IOException("MSI administrative extraction failed with exit code " + exitCode
                        + ". See validation log: " + log);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new IOException("Interrupted while validating MSI payload. See validation log: " + log, e);
        }

        boolean hasLauncher = false;
        boolean hasManifest = false;
        boolean hasJavaw = false;
        boolean hasJvm = false;
        try (Stream<Path> files = Files.walk(extracted)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                Path relative = extracted.relativize(file);
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                String path = relative.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                if (name.equals(expectedLauncher.toLowerCase(Locale.ROOT))) hasLauncher = true;
                if (name.equals(JAVA_MANIFEST_INSTALLED_NAME)) hasManifest = true;
                if (path.endsWith("/bin/javaw.exe")) hasJavaw = true;
                if (path.endsWith("/bin/server/jvm.dll")) hasJvm = true;
            }
        }
        if (!hasLauncher || !hasManifest || !hasJavaw || !hasJvm) {
            throw new IOException("MSI payload is incomplete (launcher EXE=" + hasLauncher + ", Java manifest=" + hasManifest
                    + ", Java bin/javaw.exe=" + hasJavaw + ", Java bin/server/jvm.dll=" + hasJvm
                    + "). See validation log: " + log);
        }
        logger.info("Validated MSI payload: launcher EXE, Java runtime and manifest are present; log: {}", log);
    }

    private static Path findJavaDirectory(LaunchServer server, Path updatesRoot) throws IOException {
        if (!Files.isDirectory(updatesRoot)) return null;
        Map<String, String> configuredJava = server.config.launcher.customJavaDownload;
        List<Path> configured = configuredJava == null ? List.of() : configuredJava.keySet().stream()
                .filter(name -> name.matches("jre-.*-winX64"))
                .map(updatesRoot::resolve)
                .filter(Files::isDirectory)
                .sorted(Comparator.comparing(Path::toString))
                .toList();
        if (configured.size() == 1) return configured.getFirst();
        if (configured.size() > 1) {
            List<Path> java27 = configured.stream().filter(path -> path.getFileName().toString().matches("jre-27(?:\\.\\d+)*-winX64")).toList();
            if (java27.size() == 1) return java27.getFirst();
            logger.warn("More than one Windows x64 Java directory is configured; set one Java 27 directory to include in the MSI");
            return null;
        }

        try (Stream<Path> children = Files.list(updatesRoot)) {
            List<Path> candidates = children.filter(Files::isDirectory)
                    .filter(path -> path.getFileName().toString().matches("jre-27(?:\\.\\d+)*-winX64"))
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
            if (candidates.size() == 1) return candidates.getFirst();
            if (candidates.size() > 1) {
                logger.warn("Multiple Java 27 x64 directories found in {}; configure the MSI runtime in launcher.customJavaDownload", updatesRoot);
            }
        }
        return null;
    }

    /**
     * Use the already-published Java archive when LaunchServer has no extracted runtime copy.
     * The manifest and ZIP are the normal Prestarter update payload under updates/java27.
     */
    private static Path extractPublishedJavaArchive(Path manifestPath, Path extractionRoot) throws IOException {
        if (!Files.isRegularFile(manifestPath)) return null;

        String json = Files.readString(manifestPath, StandardCharsets.UTF_8);
        String version = jsonString(json, "version");
        String filename = jsonString(json, "filename");
        String expectedSha256 = jsonString(json, "sha256");
        long expectedSize;
        try {
            expectedSize = Long.parseLong(jsonNumber(json, "size"));
        } catch (NumberFormatException e) {
            throw new IOException("Invalid size in Java manifest " + manifestPath, e);
        }
        if (!version.matches("27(?:\\.\\d+)*(?:\\+\\d+)?")) {
            throw new IOException("Expected Java 27 in manifest " + manifestPath + " but found " + version);
        }
        if (!filename.matches("[A-Za-z0-9._+-]+\\.zip") || !expectedSha256.matches("(?i)[0-9a-f]{64}") || expectedSize <= 0) {
            throw new IOException("Invalid archive metadata in Java manifest " + manifestPath);
        }

        Path archive = manifestPath.getParent().resolve(filename).normalize();
        if (!archive.getParent().equals(manifestPath.getParent().normalize()) || !Files.isRegularFile(archive)) {
            throw new IOException("Java archive named by " + manifestPath + " was not found: " + archive);
        }
        if (Files.size(archive) != expectedSize) {
            throw new IOException("Java archive size does not match manifest: " + archive);
        }
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is not available", e);
        }
        try (InputStream input = Files.newInputStream(archive)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                if (count > 0) digest.update(buffer, 0, count);
            }
        }
        String actualSha256 = HexFormat.of().formatHex(digest.digest());
        if (!actualSha256.equalsIgnoreCase(expectedSha256)) {
            throw new IOException("Java archive SHA-256 does not match manifest: " + archive);
        }

        Files.createDirectories(extractionRoot);
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                Path destination = extractionRoot.resolve(entry.getName().replace('\\', '/')).normalize();
                if (!destination.startsWith(extractionRoot.normalize())) {
                    throw new IOException("Unsafe path in Java archive: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(zip, destination, StandardCopyOption.REPLACE_EXISTING);
                }
                zip.closeEntry();
            }
        } catch (IOException e) {
            deleteTree(extractionRoot);
            throw e;
        }

        Path extractedRuntime = extractionRoot.resolve("jre");
        Path releaseFile = extractedRuntime.resolve("release");
        if (!Files.isRegularFile(releaseFile)) {
            throw new IOException("Published Java archive does not contain jre/release: " + archive);
        }
        Properties release = new Properties();
        try (InputStream input = Files.newInputStream(releaseFile)) {
            release.load(input);
        }
        String actualVersion = unquote(release.getProperty("JAVA_VERSION", "").trim());
        String osName = unquote(release.getProperty("OS_NAME", "").trim());
        String osArch = unquote(release.getProperty("OS_ARCH", "").trim());
        if (!actualVersion.equals(version) || !osName.equalsIgnoreCase("Windows")
                || !(osArch.equalsIgnoreCase("x86_64") || osArch.equalsIgnoreCase("amd64"))) {
            throw new IOException("Java archive metadata mismatch: expected Windows x64 Java " + version
                    + ", found " + actualVersion + " / " + osName + " / " + osArch);
        }
        Path normalizedRuntime = extractionRoot.resolve("jre-" + version.split("\\+", 2)[0] + "-winX64");
        Files.move(extractedRuntime, normalizedRuntime, StandardCopyOption.REPLACE_EXISTING);
        String modules = unquote(release.getProperty("MODULES", ""));
        if (!modules.contains("javafx.controls")) {
            logger.warn("The published Java runtime {} does not list javafx.controls in its release metadata", normalizedRuntime);
        }
        return normalizedRuntime;
    }

    private static String jsonString(String json, String key) throws IOException {
        var matcher = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        if (!matcher.find()) throw new IOException("Java manifest is missing string field '" + key + "'");
        return matcher.group(1);
    }

    private static String jsonNumber(String json, String key) throws IOException {
        var matcher = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)").matcher(json);
        if (!matcher.find()) throw new IOException("Java manifest is missing numeric field '" + key + "'");
        return matcher.group(1);
    }

    /**
     * Publish the local runtime in the format consumed by LauncherPrestarter-Java27.
     * This keeps the manifest/archive in sync with the Java directory included in the MSI,
     * and means operators do not need a separate Python publishing step.
     */
    private static void publishJavaArchiveAndManifest(Path javaDir, Path manifestPath) throws IOException {
        Path releaseFile = javaDir.resolve("release");
        if (!Files.isRegularFile(releaseFile)) {
            throw new IOException("Cannot publish Java runtime: missing " + releaseFile);
        }
        Properties release = new Properties();
        try (InputStream input = Files.newInputStream(releaseFile)) {
            release.load(input);
        }
        String version = unquote(release.getProperty("JAVA_VERSION", "").trim());
        if (!version.matches("27(?:\\.\\d+)*(?:\\+\\d+)?")) {
            throw new IOException("Expected Java 27 in " + releaseFile + " but JAVA_VERSION is '" + version + "'");
        }
        String osName = unquote(release.getProperty("OS_NAME", "").trim());
        String osArch = unquote(release.getProperty("OS_ARCH", "").trim());
        if (!osName.equalsIgnoreCase("Windows") || !(osArch.equalsIgnoreCase("x86_64") || osArch.equalsIgnoreCase("amd64"))) {
            throw new IOException("Expected Windows x64 Java in " + releaseFile + " but found " + osName + " / " + osArch);
        }
        String folderVersion = version.split("\\+", 2)[0];
        String expectedJavaDir = "jre-" + folderVersion + "-winX64";
        if (!javaDir.getFileName().toString().equalsIgnoreCase(expectedJavaDir)) {
            throw new IOException("Java folder must be named " + expectedJavaDir + " to match its release file, found " + javaDir.getFileName());
        }
        String modules = unquote(release.getProperty("MODULES", ""));
        if (!modules.contains("javafx.controls")) {
            logger.warn("The Java runtime at {} does not list javafx.controls in its release metadata", javaDir);
        }

        Path publishDir = manifestPath.getParent();
        Files.createDirectories(publishDir);
        List<Path> javaFiles;
        try (Stream<Path> walk = Files.walk(javaDir)) {
            javaFiles = walk.filter(Files::isRegularFile)
                    .sorted(Comparator.comparing(path -> javaDir.relativize(path).toString()))
                    .toList();
        }
        if (javaFiles.isEmpty()) throw new IOException("Java directory is empty: " + javaDir);

        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is not available", e);
        }
        String archivePrefix = "jre-" + version + "-windows-amd64-";
        Path archiveTemp = publishDir.resolve("windows-amd64.zip.part");
        Files.deleteIfExists(archiveTemp);
        try (ZipOutputStream zip = new ZipOutputStream(new DigestOutputStream(
                Files.newOutputStream(archiveTemp), digest))) {
            for (Path file : javaFiles) {
                String relative = javaDir.relativize(file).toString().replace('\\', '/');
                ZipEntry entry = new ZipEntry("jre/" + relative);
                entry.setTime(0L);
                zip.putNextEntry(entry);
                Files.copy(file, zip);
                zip.closeEntry();
            }
        } catch (IOException e) {
            Files.deleteIfExists(archiveTemp);
            throw e;
        }
        String sha256 = HexFormat.of().formatHex(digest.digest());
        String archiveName = archivePrefix + sha256.substring(0, 8) + ".zip";
        Path archive = publishDir.resolve(archiveName);
        Files.move(archiveTemp, archive, StandardCopyOption.REPLACE_EXISTING);
        long size = Files.size(archive);

        String json = "{\n" +
                "  \"version\": \"" + version + "\",\n" +
                "  \"filename\": \"" + archiveName + "\",\n" +
                "  \"size\": " + size + ",\n" +
                "  \"sha256\": \"" + sha256 + "\"\n" +
                "}\n";
        Path manifestTemp = manifestPath.resolveSibling(manifestPath.getFileName() + ".part");
        Files.writeString(manifestTemp, json, StandardCharsets.UTF_8);
        Files.move(manifestTemp, manifestPath, StandardCopyOption.REPLACE_EXISTING);
        logger.info("Published Java 27 Windows x64 archive {} and manifest {}", archive, manifestPath);
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    static String makeWixSource(String projectName, String binaryName, String version, String upgradeCode,
                                       Path icon, Path exe, Path manifest, Path javaDir) throws IOException {
        List<String> componentRefs = new ArrayList<>();
        StringBuilder components = new StringBuilder();
        addFileComponent("launcherExe", "INSTALLDIR", exe, binaryName + ".exe", componentRefs, components);
        addFileComponent("javaManifest", "INSTALLDIR", manifest, JAVA_MANIFEST_INSTALLED_NAME, componentRefs, components);

        List<Path> javaFiles;
        try (Stream<Path> walk = Files.walk(javaDir)) {
            javaFiles = walk.filter(Files::isRegularFile).sorted().toList();
        }
        if (javaFiles.isEmpty()) throw new IOException("Java directory is empty: " + javaDir);
        DirectoryNode root = new DirectoryNode("", Path.of(""));
        for (Path file : javaFiles) {
            Path relative = javaDir.relativize(file);
            DirectoryNode node = root;
            Path current = Path.of("");
            Path parent = relative.getParent();
            if (parent != null) {
                for (Path part : parent) {
                    current = current.resolve(part);
                    Path currentPath = current;
                    node = node.children.computeIfAbsent(part.toString(), name -> new DirectoryNode(name, currentPath));
                }
            }
            node.files.add(file);
        }
        String javaTree = emitDirectoryChildren(root, "JREDIR", componentRefs, components);

        StringBuilder refs = new StringBuilder();
        for (String ref : componentRefs) refs.append("<ComponentRef Id=\"").append(ref).append("\"/>");
        String shortcutId = "DesktopShortcut";
        String permissionId = "InstallDirectoryPermissions";
        String vendorKey = "Software\\Haswell\\" + projectName.replaceAll("[^A-Za-z0-9]", "");
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <Wix xmlns="http://wixtoolset.org/schemas/v4/wxs" xmlns:util="http://wixtoolset.org/schemas/v4/wxs/util">
                  <Package Name="%s" Manufacturer="Haswell" Version="%s" UpgradeCode="%s" Scope="perMachine">
                    <MajorUpgrade DowngradeErrorMessage="A newer version of %s is already installed." />
                    <MediaTemplate EmbedCab="yes" />
                    <Icon Id="ProductIcon" SourceFile="%s" />
                    <Property Id="ARPPRODUCTICON" Value="ProductIcon" />
                    <Feature Id="MainFeature" Title="%s" Level="1">
                      <ComponentGroupRef Id="PayloadComponents" />
                      <ComponentRef Id="%s" />
                      <ComponentRef Id="%s" />
                    </Feature>
                  </Package>
                  <Fragment>
                    <StandardDirectory Id="TARGETDIR">
                      <Directory Id="GAMESDIR" Name="Games">
                        <Directory Id="INSTALLDIR" Name="%s">
                          <Directory Id="UPDATESDIR" Name="updates">
                            <Directory Id="JREDIR" Name="%s">%s</Directory>
                          </Directory>
                        </Directory>
                      </Directory>
                    </StandardDirectory>
                    <StandardDirectory Id="DesktopFolder" />
                  </Fragment>
                  <Fragment>
                    <DirectoryRef Id="INSTALLDIR">
                      <Component Id="%s" Guid="%s">
                        <CreateFolder><util:PermissionEx User="S-1-5-32-545" GenericAll="yes" /></CreateFolder>
                        <RegistryValue Root="HKLM" Key="%s" Name="Permissions" Type="integer" Value="1" KeyPath="yes" />
                      </Component>
                      <Component Id="%s" Guid="%s">
                        <Shortcut Id="DesktopShortcutItem" Directory="DesktopFolder" Name="%s" Target="[INSTALLDIR]%s.exe" WorkingDirectory="INSTALLDIR" Icon="ProductIcon" />
                        <RegistryValue Root="HKLM" Key="%s" Name="DesktopShortcut" Type="integer" Value="1" KeyPath="yes" />
                      </Component>
                    </DirectoryRef>
                    <ComponentGroup Id="PayloadComponents">
                      %s
                    </ComponentGroup>
                  </Fragment>
                </Wix>
                """.formatted(xml(projectName), xml(version), upgradeCode, xml(projectName), xml(icon.toAbsolutePath().toString()),
                xml(projectName), permissionId, shortcutId, xml(projectName), xml(javaDir.getFileName().toString()), javaTree,
                permissionId, stableGuid("acl:" + projectName), xml(vendorKey), shortcutId,
                stableGuid("shortcut:" + projectName), xml(projectName), xml(binaryName), xml(vendorKey), components);
    }

    private static String emitDirectoryChildren(DirectoryNode node, String parentId, List<String> refs, StringBuilder components) {
        for (Path file : node.files) {
            addFileComponent("java_" + node.relative + ":" + file.getFileName(), parentId, file,
                    file.getFileName().toString(), refs, components);
        }
        StringBuilder output = new StringBuilder();
        for (DirectoryNode child : node.children.values()) {
            String childId = wixId("DIR_", "dir:" + child.relative);
            output.append("<Directory Id=\"").append(childId).append("\" Name=\"").append(xml(child.name)).append("\">")
                    .append(emitDirectoryChildren(child, childId, refs, components)).append("</Directory>");
        }
        return output.toString();
    }

    private static void addFileComponent(String seed, String directoryId, Path source, String installedName,
                                         List<String> refs, StringBuilder components) {
        String componentId = wixId("CMP_", seed);
        String fileId = wixId("FIL_", "file:" + seed);
        refs.add(componentId);
        components.append("<Component Id=\"").append(componentId).append("\" Directory=\"").append(directoryId)
                .append("\" Guid=\"").append(stableGuid("component:" + seed)).append("\"><File Id=\"")
                .append(fileId).append("\" Name=\"").append(xml(installedName)).append("\" Source=\"")
                .append(xml(source.toAbsolutePath().toString())).append("\" KeyPath=\"yes\" /></Component>");
    }

    private static String safeName(String value, String fallback) {
        if (value != null && SAFE_NAME.matcher(value).matches()) return value;
        return fallback;
    }

    private static String msiVersion() {
        String version = pro.gravit.utils.Version.getVersion().getVersionString();
        var matcher = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)").matcher(version);
        if (!matcher.find()) return "1.0.0";
        return matcher.group(1) + "." + matcher.group(2) + "." + matcher.group(3);
    }

    private static String stableGuid(String value) {
        return "{" + UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8)).toString().toUpperCase(Locale.ROOT) + "}";
    }

    private static String wixId(String prefix, String seed) {
        return prefix + UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8))
                .toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT);
    }

    private static String xml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static void deleteTree(Path path) {
        if (path == null || Files.notExists(path)) return;
        try (Stream<Path> walk = Files.walk(path)) {
            walk.sorted(Comparator.reverseOrder()).forEach(item -> {
                try {
                    Files.deleteIfExists(item);
                } catch (IOException e) {
                    logger.warn("Could not remove temporary MSI file {}", item, e);
                }
            });
        } catch (IOException e) {
            logger.warn("Could not clean temporary MSI directory {}", path, e);
        }
    }

    private static final class DirectoryNode {
        private final String name;
        private final Path relative;
        private final Map<String, DirectoryNode> children = new TreeMap<>();
        private final List<Path> files = new ArrayList<>();

        private DirectoryNode(String name, Path relative) {
            this.name = name;
            this.relative = relative;
        }
    }
}
