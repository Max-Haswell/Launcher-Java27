package pro.gravit.launchserver.binary.tasks;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pro.gravit.launcher.core.api.features.CoreFeatureAPI;
import pro.gravit.launchserver.LaunchServer;
import pro.gravit.launchserver.auth.updates.LocalUpdatesProvider;
import pro.gravit.launchserver.binary.PipelineContext;
import pro.gravit.utils.Version;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Packages the configured launcher JAR as a Windows installer with its own Java runtime. */
public final class BuildWindowsInstallerTask implements LauncherBuildTask {
    private static final Logger logger = LogManager.getLogger();
    private final LaunchServer server;

    public BuildWindowsInstallerTask(LaunchServer server) {
        this.server = server;
    }

    @Override
    public String getName() {
        return "BuildWindowsInstaller";
    }

    @Override
    public Path process(PipelineContext context) throws IOException {
        Path launcherJar = context.getLastest();
        if (!isWindows()) {
            logger.info("Skipping Windows installer: LaunchServer is not running on Windows");
            return launcherJar;
        }
        if (launcherJar == null || !Files.isRegularFile(launcherJar)) {
            throw new IOException("Cannot create Windows installer: configured launcher JAR is missing");
        }

        String appName = getAppName();
        Path jpackage = Path.of(System.getProperty("java.home"), "bin", "jpackage.exe");
        if (!Files.isRegularFile(jpackage)) {
            throw new IOException("Cannot create Windows installer: run LaunchServer with a full JDK 27 (jpackage.exe not found at " + jpackage + ")");
        }

        Path inputDir = server.createTempDirectory("jpackage-input");
        Path outputDir = server.createTempDirectory("jpackage-output");
        Files.copy(launcherJar, inputDir.resolve(appName + ".jar"));
        Path icon = server.createTempFilePath("haswell-icon", "ico");
        try (InputStream iconStream = BuildWindowsInstallerTask.class.getResourceAsStream("/pro/gravit/launchserver/haswell.ico")) {
            if (iconStream == null) {
                throw new IOException("Haswell launcher icon resource is missing");
            }
            Files.copy(iconStream, icon);
        }

        List<String> command = new ArrayList<>();
        command.add(jpackage.toAbsolutePath().toString());
        command.addAll(List.of(
                "--type", "exe",
                "--name", appName,
                "--app-version", Version.getVersion().getVersionString(),
                "--vendor", server.config.projectName,
                "--input", inputDir.toAbsolutePath().toString(),
                "--main-jar", appName + ".jar",
                "--main-class", "pro.gravit.launcher.runtime.LauncherEngineWrapper",
                "--icon", icon.toAbsolutePath().toString(),
                "--add-modules", "java.base,java.desktop,java.logging,java.management,java.naming,java.net.http,java.sql,java.xml,java.security.jgss,jdk.attach,jdk.crypto.ec,jdk.management,jdk.unsupported",
                "--dest", outputDir.toAbsolutePath().toString(),
                "--win-per-user-install",
                "--win-dir-chooser",
                "--win-menu",
                "--win-menu-group", server.config.projectName,
                "--win-shortcut"
        ));

        logger.info("Creating {} installer with bundled Java runtime", appName);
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
                throw new IOException("jpackage failed with exit code " + result + ". On Windows, install WiX Toolset 3 and ensure its tools are on PATH. Output: " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new IOException("Interrupted while creating Windows installer", e);
        }

        Path installer;
        try (Stream<Path> files = Files.list(outputDir)) {
            installer = files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".exe"))
                    .max(Comparator.comparing(path -> path.getFileName().toString()))
                    .orElseThrow(() -> new IOException("jpackage completed but did not produce an EXE installer"));
        }
        Path result = server.createTempFilePath(appName, "exe");
        Files.copy(installer, result);
        context.putArtifact(CoreFeatureAPI.UpdateVariant.EXE_WINDOWS_X86_64.name(), result);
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
