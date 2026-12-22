package pro.gravit.launchserver.binary.tasks;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pro.gravit.launchserver.LaunchServer;
import pro.gravit.launchserver.auth.updates.LocalUpdatesProvider;
import pro.gravit.launchserver.binary.PipelineContext;
import pro.gravit.utils.Version;
import pro.gravit.utils.helper.IOHelper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Creates a portable Windows app image with a bundled Java runtime, without a Windows installer. */
public final class BuildWindowsAppImageTask implements LauncherBuildTask {
    private static final Logger logger = LogManager.getLogger();
    private static final String JAVAFX_MODULES = "javafx.base,javafx.graphics,javafx.controls,javafx.fxml,javafx.media,javafx.web,jdk.jsobject";
    private final LaunchServer server;

    public BuildWindowsAppImageTask(LaunchServer server) {
        this.server = server;
    }

    @Override
    public String getName() {
        return "BuildWindowsAppImage";
    }

    @Override
    public Path process(PipelineContext context) throws IOException {
        Path launcherJar = context.getLastest();
        if (!isWindows()) {
            logger.info("Skipping Windows app image: LaunchServer is not running on Windows");
            return launcherJar;
        }
        if (launcherJar == null || !Files.isRegularFile(launcherJar)) {
            throw new IOException("Cannot create Windows app image: configured launcher JAR is missing");
        }

        String appName = getAppName();
        Path jpackage = Path.of(System.getProperty("java.home"), "bin", "jpackage.exe");
        if (!Files.isRegularFile(jpackage)) {
            throw new IOException("Cannot create Windows app image: run LaunchServer with a full JDK 27 (jpackage.exe not found at " + jpackage + ")");
        }

        Path inputDir = server.createTempDirectory("jpackage-input");
        Path outputDir = server.dir.resolve("build").resolve("portable");
        Path appImageDir = outputDir.resolve(appName);
        Files.createDirectories(outputDir);
        if (Files.exists(appImageDir)) {
            IOHelper.deleteDir(appImageDir, true);
        }
        Files.copy(launcherJar, inputDir.resolve(appName + ".jar"));
        Path icon = server.createTempFilePath("haswell-icon", "ico");
        try (InputStream iconStream = BuildWindowsAppImageTask.class.getResourceAsStream("/pro/gravit/launchserver/haswell.ico")) {
            if (iconStream == null) {
                throw new IOException("Haswell launcher icon resource is missing");
            }
            Files.copy(iconStream, icon);
        }

        List<String> command = new ArrayList<>();
        command.add(jpackage.toAbsolutePath().toString());
        command.addAll(List.of(
                "--type", "app-image",
                "--name", appName,
                "--app-version", Version.getVersion().getVersionString(),
                "--vendor", server.config.projectName,
                "--input", inputDir.toAbsolutePath().toString(),
                "--main-jar", appName + ".jar",
                "--main-class", "pro.gravit.launcher.runtime.LauncherEngineWrapper",
                "--icon", icon.toAbsolutePath().toString(),
                "--add-modules", "java.base,java.desktop,java.logging,java.management,java.naming,java.net.http,java.sql,java.xml,java.security.jgss,jdk.attach,jdk.crypto.ec,jdk.management,jdk.unsupported," + JAVAFX_MODULES,
                "--java-options", "--add-modules=" + JAVAFX_MODULES,
                "--dest", outputDir.toAbsolutePath().toString()
        ));

        logger.info("Creating portable {} app image with bundled Java 27 and JavaFX runtime", appName);
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = process.inputReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (output.length() > 0) output.append(System.lineSeparator());
                output.append(line);
                logger.info("jpackage: {}", line);
            }
        }
        try {
            int result = process.waitFor();
            if (result != 0) {
                throw new IOException("jpackage failed with exit code " + result + ". Output: " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new IOException("Interrupted while creating Windows app image", e);
        }

        Path launcherExe = appImageDir.resolve(appName + ".exe");
        if (!Files.isRegularFile(launcherExe)) {
            throw new IOException("jpackage completed but did not produce the launcher executable at " + launcherExe);
        }
        logger.info("Portable launcher created at {} (keep the whole app-image folder together)", launcherExe.toAbsolutePath());
        return launcherJar;
    }

    private String getAppName() {
        String name = server.config.projectName;
        if (server.config.updatesProvider instanceof LocalUpdatesProvider local && local.binaryName != null && !local.binaryName.isBlank()) {
            name = local.binaryName;
        }
        String normalized = name.replaceAll("[^A-Za-z0-9._-]", "");
        return normalized.isBlank() ? "HaswellLauncher" : normalized;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }
}
